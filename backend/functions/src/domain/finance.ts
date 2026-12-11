import * as crypto from "crypto";
import { MAX_COMMISSION_RATE_PERCENT, MIN_WITHDRAWAL_PAISE } from "../types";

const REFERRAL_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

export class DomainValidationError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "DomainValidationError";
  }
}

/**
 * Normalizes mobile numbers into E.164 format.
 * Accepts +91XXXXXXXXXX, 91XXXXXXXXXX, or 10-digit Indian numbers starting with 6-9,
 * as well as valid E.164 international numbers (+ followed by 8-15 digits).
 */
export function normalizeMobileNumber(raw: string): string {
  const trimmed = (raw ?? "").trim().replace(/[\s\-()]/g, "");
  if (!trimmed) {
    throw new DomainValidationError("Mobile number is required.");
  }
  if (/^[6-9]\d{9}$/.test(trimmed)) {
    return `+91${trimmed}`;
  }
  if (/^91[6-9]\d{9}$/.test(trimmed)) {
    return `+${trimmed}`;
  }
  if (/^\+[1-9]\d{7,14}$/.test(trimmed)) {
    return trimmed;
  }
  throw new DomainValidationError("Invalid mobile number format. Use 10-digit Indian mobile or E.164 (+91...).");
}

export function normalizeReferralCode(raw: string): string {
  const code = (raw ?? "").trim().toUpperCase();
  if (!/^[A-Z0-9]{5,16}$/.test(code)) {
    throw new DomainValidationError("Invalid referral code format.");
  }
  return code;
}

/**
 * Rejects strings that resemble full payment card numbers (13-19 consecutive digits or spaced/dashed 16 digits)
 * or explicit CVV/PIN data so sensitive card credentials are never stored.
 */
export function assertNoSensitiveCardData(value: string | null | undefined, fieldName: string): void {
  if (!value) return;
  const compactDigits = value.replace(/[\s-]/g, "");
  if (/\d{13,19}/.test(compactDigits)) {
    throw new DomainValidationError(
      `${fieldName} appears to contain a full card number. Full card numbers must never be stored.`
    );
  }
  if (/\b(cvv|cvc|pin)\s*[:=]?\s*\d{3,6}\b/i.test(value)) {
    throw new DomainValidationError(
      `${fieldName} appears to contain CVV or PIN data. Sensitive card credentials must never be stored.`
    );
  }
}

export function normalizeReferenceNumber(raw: string): string {
  const trimmed = (raw ?? "").trim().replace(/\s+/g, " ");
  if (trimmed.length < 3 || trimmed.length > 64) {
    throw new DomainValidationError("Transaction reference number must be 3 to 64 characters.");
  }
  assertNoSensitiveCardData(trimmed, "Transaction reference number");
  return trimmed.toUpperCase();
}

export function validatePositivePaise(paise: unknown, fieldName: string): number {
  if (typeof paise !== "number" || !Number.isFinite(paise) || !Number.isInteger(paise) || paise <= 0) {
    throw new DomainValidationError(`${fieldName} must be a positive integer amount in paise.`);
  }
  return paise;
}

export function rupeesToPaise(rupees: number): number {
  if (typeof rupees !== "number" || !Number.isFinite(rupees) || rupees <= 0) {
    throw new DomainValidationError("Amount in rupees must be a positive number.");
  }
  const paise = Math.round(rupees * 100);
  if (paise <= 0) {
    throw new DomainValidationError("Amount must be at least ₹0.01.");
  }
  return paise;
}

export function paiseToRupees(paise: number): number {
  return Math.round(paise) / 100;
}

export function validateCommissionRate(ratePercent: unknown): number {
  if (typeof ratePercent !== "number" || !Number.isFinite(ratePercent)) {
    throw new DomainValidationError("Commission rate must be a valid number.");
  }
  if (ratePercent < 0 || ratePercent > MAX_COMMISSION_RATE_PERCENT) {
    throw new DomainValidationError(
      `Commission rate must be between 0% and ${MAX_COMMISSION_RATE_PERCENT}%.`
    );
  }
  // Round to 3 decimal places to prevent IEEE-754 noise.
  return Math.round(ratePercent * 1000) / 1000;
}

/**
 * Computes referral commission in integer paise:
 * Commission = Eligible Transaction Amount × Commission Rate / 100
 * Example: ₹1,00,000 (10,000,000 paise) × 0.1% = 10,000 paise (₹100.00).
 */
export function calculateCommissionPaise(amountPaise: number, commissionRatePercent: number): number {
  validatePositivePaise(amountPaise, "Transaction amount");
  const cleanRate = validateCommissionRate(commissionRatePercent);
  return Math.round((amountPaise * cleanRate) / 100);
}

export function validateWithdrawalRequestAmount(
  requestedAmountPaise: unknown,
  availableBalancePaise: number
): number {
  const cleanAmount = validatePositivePaise(requestedAmountPaise, "Withdrawal amount");
  if (cleanAmount < MIN_WITHDRAWAL_PAISE) {
    throw new DomainValidationError("Minimum withdrawal amount is ₹100.");
  }
  if (cleanAmount > availableBalancePaise) {
    throw new DomainValidationError("Requested withdrawal exceeds available commission wallet balance.");
  }
  return cleanAmount;
}

export function computePayoutSettlement(
  reservedAmountPaise: number,
  actualPaidAmountPaise: number
): { paidPaise: number; releasedUnusedPaise: number } {
  validatePositivePaise(reservedAmountPaise, "Reserved amount");
  const paidPaise = validatePositivePaise(actualPaidAmountPaise, "Actual paid amount");
  if (paidPaise > reservedAmountPaise) {
    throw new DomainValidationError("Actual paid amount cannot exceed reserved withdrawal amount.");
  }
  return {
    paidPaise,
    releasedUnusedPaise: reservedAmountPaise - paidPaise,
  };
}

export function generateReferralCode(): string {
  const bytes = crypto.randomBytes(6);
  let suffix = "";
  for (let i = 0; i < 6; i++) {
    suffix += REFERRAL_ALPHABET[bytes[i] % REFERRAL_ALPHABET.length];
  }
  return `CTC${suffix}`;
}

export function formatCustomerId(seq: number): string {
  return `CTC${seq}`;
}

export function formatReceiptNumber(date: Date, seq: number): string {
  const yyyy = date.getUTCFullYear();
  const mm = String(date.getUTCMonth() + 1).padStart(2, "0");
  const dd = String(date.getUTCDate()).padStart(2, "0");
  const paddedSeq = String(seq).padStart(4, "0");
  return `PAY-${yyyy}${mm}${dd}-${paddedSeq}`;
}

export function maskMobileNumber(e164: string): string {
  if (e164.length <= 4) return e164;
  const tail = e164.slice(-4);
  const prefix = e164.startsWith("+91") ? "+91 " : "";
  return `${prefix}••••••${tail}`;
}
