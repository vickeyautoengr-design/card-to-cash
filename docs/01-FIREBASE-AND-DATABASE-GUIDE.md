# Firebase Setup & Database Architecture Guide

## 1. Prerequisites & Owner Actions Required

1. Create a Google/Firebase account and open the [Firebase Console](https://console.firebase.google.com/).
2. Create a new Firebase project (for example, `card-to-cash-prod`).
3. Upgrade the Firebase project to the **Blaze (Pay-as-you-go)** plan — Firebase Cloud Functions and Phone OTP SMS require Blaze.
4. Enable **Firebase Authentication**:
   - Go to **Build → Authentication → Sign-in method**.
   - Enable **Phone**.
   - *(Optional for QA)* Add test phone numbers under **Phone numbers for testing** (e.g., `+919876543210` with OTP `123456`).
5. Enable **Cloud Firestore**:
   - Go to **Build → Firestore Database → Create database**.
   - Choose region **`asia-south1` (Mumbai)** (matches the Cloud Functions region in `backend/functions/src/types.ts`).
   - Start in **Production mode**.
6. Register **two Android apps** in the same Firebase project:
   - App 1: Package name **`com.cardtocash.customer`**
     - Download `google-services.json` and place it at `android/customer-app/google-services.json` (replacing the template file).
   - App 2: Package name **`com.cardtocash.admin`**
     - Download `google-services.json` and place it at `android/admin-app/google-services.json` (replacing the template file).
   - **Important for Phone OTP**: Add your debug and release **SHA-1** and **SHA-256** signing fingerprints to **both** Android apps in Firebase Project Settings!

---

## 2. Cloud Firestore Database Structure

All monetary fields are stored as **integer paise** (`100 paise = ₹1.00`) to avoid floating-point rounding drift.

### `customers/{uid}`
- `uid` (string): Firebase Auth UID
- `customerId` (string): Auto-generated sequential ID (`CTC100001`, `CTC100002`, ...)
- `name` (string)
- `mobileNumber` (string): E.164 (`+919876543210`)
- `address` (string | null)
- `referralCode` (string): Auto-generated unique code (`CTCXXXXXX`)
- `referredByUid` (string | null): Direct referrer UID (single-level only)
- `referredByCustomerId` (string | null)
- `referredByName` (string | null)
- `referredByCode` (string | null)
- `commissionRatePercent` (number): Individual rate (e.g. `0.1`, `0.2`, `0.5`)
- `walletAvailablePaise` (number): Available balance for withdrawal
- `walletReservedPaise` (number): Reserved for `PENDING` / `APPROVED` withdrawal requests
- `totalCommissionEarnedPaise` (number): Lifetime earned commission
- `totalWithdrawnPaise` (number): Lifetime physically paid withdrawals
- `referredCount` (number): Count of direct referrals
- `status` (`ACTIVE` | `INACTIVE` | `SUSPENDED`)
- `createdAt`, `updatedAt`, `lastLoginAt` (Timestamp)

### `admins/{uid}`
- `uid` (string)
- `name` (string)
- `mobileNumber` (string)
- `role` (`MAIN_ADMIN` | `STAFF_ADMIN`)
- `active` (boolean)
- `createdByUid` (string)
- `createdAt`, `updatedAt`, `lastLoginAt` (Timestamp)

### `transactions/{transactionId}`
- `transactionId` (string)
- `referenceNumber` / `normalizedReferenceNumber` (string, unique via `transactionRefs/{ref}`)
- `customerUid`, `customerId`, `customerName`
- `transactionDate` (Timestamp)
- `amountPaise` (number)
- `referrerUid`, `referrerCustomerId`, `referrerName` (single-level direct referrer only)
- `applicableCommissionRatePercent` (number): Snapshot locked at approval
- `calculatedCommissionPaise` (number): `Math.round(amountPaise * rate / 100)`
- `status` (`PENDING` | `APPROVED` | `REJECTED`)
- `commissionCredited` (boolean)
- `createdByUid`, `createdByName`, `createdByRole`
- `reviewedByUid`, `reviewedByName`, `reviewedAt`, `rejectionReason`

*Security note: Full card numbers, CVV, and PIN are rejected by both client validation and Cloud Functions (`assertNoSensitiveCardData`) and are never stored.*

### `walletLedger/{entryId}` (Immutable)
- `entryId`, `customerUid`, `customerId`
- `type`: `COMMISSION_CREDIT` | `WITHDRAWAL_RESERVE` | `WITHDRAWAL_RELEASE` | `WITHDRAWAL_PAYOUT`
- `deltaAvailablePaise`, `deltaReservedPaise`
- `balanceAfterAvailablePaise`, `balanceAfterReservedPaise`
- `referenceType` (`TRANSACTION` | `WITHDRAWAL`), `referenceId`, `payoutReceiptNumber`
- `description`, `performedByUid`, `performedByRole`, `createdAt`

### `withdrawals/{withdrawalId}`
- `withdrawalId`, `customerUid`, `customerId`, `customerName`, `customerMobile`
- `requestedAmountPaise` (minimum `10000` = ₹100)
- `reservedAmountPaise`, `paidAmountPaise`, `releasedAmountPaise`
- `status`: `PENDING` | `APPROVED` | `PAID` | `REJECTED` | `CANCELLED`
- `payoutReceiptNumber`: Unique (`PAY-YYYYMMDD-0001`)
- `reviewedByUid`, `reviewedByName`, `reviewedAt`
- `paidByUid`, `paidByName`, `paidAt`

### Audit & Lookup Collections
- `commissionRateAuditLogs/{logId}`: Immutable old rate, new rate, reason, timestamp, admin details
- `adminAuditLogs/{logId}`: Immutable audit trail of all Main Admin & Staff Admin actions
- `referralCodes/{code}`: Fast O(1) referral code lookup & uniqueness lock
- `mobileNumbers/{e164}`: Unique mobile number lock
- `transactionRefs/{normalizedRef}`: Unique swipe reference lock
- `loginEvents/{eventId}`: Customer login history
- `system/counters`: Atomic counters (`lastCustomerSeq`, `lastReceiptSeq`)

---

## 3. Security Rules & Backend Enforcement

- `backend/firestore.rules` blocks **100% of direct client writes** (`allow write: if false;` on every collection).
- Customers can read **only** their own profile, their own ledger, their own withdrawals, and transactions where they are `customerUid` or `referrerUid`.
- Cross-customer wallet/address/rate data is never readable by another customer; direct referral summaries are served through `getReferredCustomers` with masked mobile numbers.
- All financial math, role checks (`MAIN_ADMIN` vs `STAFF_ADMIN`), atomic wallet reservations/payouts, and duplicate checks run inside Firestore Transactions in `backend/functions/src/`.
