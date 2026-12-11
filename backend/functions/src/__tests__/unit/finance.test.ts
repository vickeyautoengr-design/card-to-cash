import {
  assertNoSensitiveCardData,
  calculateCommissionPaise,
  computePayoutSettlement,
  DomainValidationError,
  formatCustomerId,
  formatReceiptNumber,
  generateReferralCode,
  maskMobileNumber,
  normalizeMobileNumber,
  normalizeReferenceNumber,
  normalizeReferralCode,
  rupeesToPaise,
  validateCommissionRate,
  validateWithdrawalRequestAmount,
} from "../../domain/finance";

describe("Card-to-Cash Finance Domain Logic", () => {
  test("computes exact commission for ₹1,00,000 at 0.1% = ₹100", () => {
    const amountPaise = rupeesToPaise(100_000);
    expect(amountPaise).toBe(10_000_000);
    const commPaise = calculateCommissionPaise(amountPaise, 0.1);
    expect(commPaise).toBe(10_000); // ₹100.00
  });

  test("computes individual rates accurately (0.2%, 0.3%, 0.5%)", () => {
    const amountPaise = rupeesToPaise(50_000); // ₹50,000
    expect(calculateCommissionPaise(amountPaise, 0.2)).toBe(10_000); // ₹100
    expect(calculateCommissionPaise(amountPaise, 0.3)).toBe(15_000); // ₹150
    expect(calculateCommissionPaise(amountPaise, 0.5)).toBe(25_000); // ₹250
  });

  test("rejects negative or out-of-range commission rates", () => {
    expect(() => validateCommissionRate(-0.1)).toThrow(DomainValidationError);
    expect(() => validateCommissionRate(10.5)).toThrow(DomainValidationError);
    expect(() => validateCommissionRate(Number.NaN)).toThrow(DomainValidationError);
  });

  test("enforces minimum ₹100 withdrawal and balance limit", () => {
    expect(() => validateWithdrawalRequestAmount(9900, 50_000)).toThrow(DomainValidationError);
    expect(() => validateWithdrawalRequestAmount(60_000, 50_000)).toThrow(DomainValidationError);
    expect(validateWithdrawalRequestAmount(10_000, 50_000)).toBe(10_000);
    expect(validateWithdrawalRequestAmount(50_000, 50_000)).toBe(50_000);
  });

  test("computes partial and full payout settlement with unused reservation release", () => {
    // Full payout of ₹1,000 reserved
    expect(computePayoutSettlement(100_000, 100_000)).toEqual({
      paidPaise: 100_000,
      releasedUnusedPaise: 0,
    });
    // Partial payout of ₹750 out of ₹1,000 reserved
    expect(computePayoutSettlement(100_000, 75_000)).toEqual({
      paidPaise: 75_000,
      releasedUnusedPaise: 25_000,
    });
    // Rejects paying more than reserved
    expect(() => computePayoutSettlement(100_000, 120_000)).toThrow(DomainValidationError);
  });

  test("normalizes mobile numbers and masks properly", () => {
    expect(normalizeMobileNumber("9876543210")).toBe("+919876543210");
    expect(normalizeMobileNumber("+91 98765-43210")).toBe("+919876543210");
    expect(maskMobileNumber("+919876543210")).toBe("+91 ••••••3210");
    expect(() => normalizeMobileNumber("12345")).toThrow(DomainValidationError);
  });

  test("blocks full card numbers, CVV, and PIN from being stored", () => {
    expect(() => assertNoSensitiveCardData("4111222233334444", "Reference")).toThrow(
      DomainValidationError
    );
    expect(() => assertNoSensitiveCardData("4111-2222-3333-4444", "Notes")).toThrow(
      DomainValidationError
    );
    expect(() => assertNoSensitiveCardData("CVV 123", "Notes")).toThrow(DomainValidationError);
    expect(() => assertNoSensitiveCardData("PIN: 4455", "Notes")).toThrow(DomainValidationError);
    expect(normalizeReferenceNumber("swp-2026-001")).toBe("SWP-2026-001");
  });

  test("formats Customer ID, Receipt Number, and Referral Code", () => {
    expect(formatCustomerId(100001)).toBe("CTC100001");
    expect(formatReceiptNumber(new Date("2026-12-11T10:00:00Z"), 7)).toBe("PAY-20261211-0007");
    const code = generateReferralCode();
    expect(code).toMatch(/^CTC[A-Z0-9]{6}$/);
    expect(normalizeReferralCode(" ctc2ab3cd ")).toBe("CTC2AB3CD");
  });
});
