import { Timestamp } from "firebase-admin/firestore";

export const FUNCTION_REGION = "asia-south1";

export const MIN_WITHDRAWAL_PAISE = 10_000; // ₹100.00
export const DEFAULT_COMMISSION_RATE_PERCENT = 0.1;
export const MAX_COMMISSION_RATE_PERCENT = 10.0;
export const STARTING_CUSTOMER_SEQ = 100_000;

export type AdminRole = "MAIN_ADMIN" | "STAFF_ADMIN";
export type CustomerStatus = "ACTIVE" | "INACTIVE" | "SUSPENDED";
export type TransactionStatus = "PENDING" | "APPROVED" | "REJECTED";
export type WithdrawalStatus = "PENDING" | "APPROVED" | "PAID" | "REJECTED" | "CANCELLED";
export type LedgerEntryType =
  | "COMMISSION_CREDIT"
  | "WITHDRAWAL_RESERVE"
  | "WITHDRAWAL_RELEASE"
  | "WITHDRAWAL_PAYOUT";

export interface CustomerDoc {
  uid: string;
  customerId: string;
  name: string;
  mobileNumber: string;
  address: string | null;
  referralCode: string;
  referredByUid: string | null;
  referredByCustomerId: string | null;
  referredByName: string | null;
  referredByCode: string | null;
  commissionRatePercent: number;
  walletAvailablePaise: number;
  walletReservedPaise: number;
  totalCommissionEarnedPaise: number;
  totalWithdrawnPaise: number;
  referredCount: number;
  status: CustomerStatus;
  registeredByAdminUid: string | null;
  createdAt: Timestamp;
  updatedAt: Timestamp;
  lastLoginAt: Timestamp;
}

export interface AdminDoc {
  uid: string;
  name: string;
  mobileNumber: string;
  role: AdminRole;
  active: boolean;
  createdByUid: string;
  createdAt: Timestamp;
  updatedAt: Timestamp;
  lastLoginAt: Timestamp | null;
}

export interface SwipeTransactionDoc {
  transactionId: string;
  referenceNumber: string;
  normalizedReferenceNumber: string;
  customerUid: string;
  customerId: string;
  customerName: string;
  transactionDate: Timestamp;
  amountPaise: number;
  referrerUid: string | null;
  referrerCustomerId: string | null;
  referrerName: string | null;
  applicableCommissionRatePercent: number;
  calculatedCommissionPaise: number;
  status: TransactionStatus;
  commissionCredited: boolean;
  notes: string | null;
  createdByUid: string;
  createdByName: string;
  createdByRole: AdminRole;
  reviewedByUid: string | null;
  reviewedByName: string | null;
  reviewedAt: Timestamp | null;
  rejectionReason: string | null;
  createdAt: Timestamp;
  updatedAt: Timestamp;
}

export interface WithdrawalDoc {
  withdrawalId: string;
  customerUid: string;
  customerId: string;
  customerName: string;
  customerMobile: string;
  requestedAmountPaise: number;
  reservedAmountPaise: number;
  paidAmountPaise: number;
  releasedAmountPaise: number;
  status: WithdrawalStatus;
  payoutReceiptNumber: string | null;
  customerNote: string | null;
  adminNote: string | null;
  reviewedByUid: string | null;
  reviewedByName: string | null;
  reviewedAt: Timestamp | null;
  paidByUid: string | null;
  paidByName: string | null;
  paidAt: Timestamp | null;
  createdAt: Timestamp;
  updatedAt: Timestamp;
}

export interface WalletLedgerDoc {
  entryId: string;
  customerUid: string;
  customerId: string;
  type: LedgerEntryType;
  deltaAvailablePaise: number;
  deltaReservedPaise: number;
  balanceAfterAvailablePaise: number;
  balanceAfterReservedPaise: number;
  referenceType: "TRANSACTION" | "WITHDRAWAL";
  referenceId: string;
  payoutReceiptNumber: string | null;
  description: string;
  performedByUid: string;
  performedByRole: AdminRole | "CUSTOMER" | "SYSTEM";
  createdAt: Timestamp;
}
