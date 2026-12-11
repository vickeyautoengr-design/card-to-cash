import * as admin from "firebase-admin";
import { Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import {
  assertNoSensitiveCardData,
  computePayoutSettlement,
  formatReceiptNumber,
  validateWithdrawalRequestAmount,
} from "../domain/finance";
import { AdminDoc, CustomerDoc, WalletLedgerDoc, WithdrawalDoc } from "../types";
import { AuthCaller, writeAdminAuditLog } from "./authService";

export async function requestCashWithdrawal(
  db: admin.firestore.Firestore,
  caller: AuthCaller,
  input: { amountPaise: number; note?: string | null }
): Promise<WithdrawalDoc> {
  const cleanNote = input.note?.trim() ? input.note.trim().slice(0, 200) : null;
  if (cleanNote) {
    assertNoSensitiveCardData(cleanNote, "Withdrawal note");
  }

  return db.runTransaction(async (tx) => {
    const custRef = db.collection("customers").doc(caller.uid);
    const custSnap = await tx.get(custRef);
    if (!custSnap.exists) {
      throw new HttpsError("not-found", "Customer profile not found.");
    }
    const customer = custSnap.data() as CustomerDoc;
    if (customer.status !== "ACTIVE") {
      throw new HttpsError("failed-precondition", "Customer account is not active.");
    }

    const requestedPaise = validateWithdrawalRequestAmount(
      input.amountPaise,
      customer.walletAvailablePaise
    );

    const newAvailable = customer.walletAvailablePaise - requestedPaise;
    const newReserved = customer.walletReservedPaise + requestedPaise;
    const now = Timestamp.now();
    const wRef = db.collection("withdrawals").doc();

    const withdrawal: WithdrawalDoc = {
      withdrawalId: wRef.id,
      customerUid: customer.uid,
      customerId: customer.customerId,
      customerName: customer.name,
      customerMobile: customer.mobileNumber,
      requestedAmountPaise: requestedPaise,
      reservedAmountPaise: requestedPaise,
      paidAmountPaise: 0,
      releasedAmountPaise: 0,
      status: "PENDING",
      payoutReceiptNumber: null,
      customerNote: cleanNote,
      adminNote: null,
      reviewedByUid: null,
      reviewedByName: null,
      reviewedAt: null,
      paidByUid: null,
      paidByName: null,
      paidAt: null,
      createdAt: now,
      updatedAt: now,
    };

    tx.update(custRef, {
      walletAvailablePaise: newAvailable,
      walletReservedPaise: newReserved,
      updatedAt: now,
    });
    tx.set(wRef, withdrawal);

    const ledgerRef = db.collection("walletLedger").doc();
    const ledger: WalletLedgerDoc = {
      entryId: ledgerRef.id,
      customerUid: customer.uid,
      customerId: customer.customerId,
      type: "WITHDRAWAL_RESERVE",
      deltaAvailablePaise: -requestedPaise,
      deltaReservedPaise: requestedPaise,
      balanceAfterAvailablePaise: newAvailable,
      balanceAfterReservedPaise: newReserved,
      referenceType: "WITHDRAWAL",
      referenceId: wRef.id,
      payoutReceiptNumber: null,
      description: `Reserved for cash withdrawal request (${wRef.id})`,
      performedByUid: caller.uid,
      performedByRole: "CUSTOMER",
      createdAt: now,
    };
    tx.set(ledgerRef, ledger);

    return withdrawal;
  });
}

export async function cancelCashWithdrawal(
  db: admin.firestore.Firestore,
  caller: AuthCaller,
  input: { withdrawalId: string }
): Promise<WithdrawalDoc> {
  const wId = (input.withdrawalId ?? "").trim();
  if (!wId) {
    throw new HttpsError("invalid-argument", "Withdrawal ID is required.");
  }

  return db.runTransaction(async (tx) => {
    const wRef = db.collection("withdrawals").doc(wId);
    const wSnap = await tx.get(wRef);
    if (!wSnap.exists) {
      throw new HttpsError("not-found", "Withdrawal request not found.");
    }
    const existing = wSnap.data() as WithdrawalDoc;
    if (existing.customerUid !== caller.uid) {
      throw new HttpsError("permission-denied", "You can only cancel your own withdrawal requests.");
    }
    if (existing.status !== "PENDING") {
      throw new HttpsError(
        "failed-precondition",
        "Only pending withdrawal requests can be cancelled by the customer."
      );
    }

    const custRef = db.collection("customers").doc(existing.customerUid);
    const custSnap = await tx.get(custRef);
    if (!custSnap.exists) {
      throw new HttpsError("not-found", "Customer profile not found.");
    }
    const customer = custSnap.data() as CustomerDoc;
    const releasePaise = existing.reservedAmountPaise;
    const newAvailable = customer.walletAvailablePaise + releasePaise;
    const newReserved = Math.max(0, customer.walletReservedPaise - releasePaise);
    const now = Timestamp.now();

    const updated: WithdrawalDoc = {
      ...existing,
      status: "CANCELLED",
      reservedAmountPaise: 0,
      releasedAmountPaise: releasePaise,
      updatedAt: now,
    };

    tx.update(custRef, {
      walletAvailablePaise: newAvailable,
      walletReservedPaise: newReserved,
      updatedAt: now,
    });
    tx.set(wRef, updated);

    const ledgerRef = db.collection("walletLedger").doc();
    const ledger: WalletLedgerDoc = {
      entryId: ledgerRef.id,
      customerUid: customer.uid,
      customerId: customer.customerId,
      type: "WITHDRAWAL_RELEASE",
      deltaAvailablePaise: releasePaise,
      deltaReservedPaise: -releasePaise,
      balanceAfterAvailablePaise: newAvailable,
      balanceAfterReservedPaise: newReserved,
      referenceType: "WITHDRAWAL",
      referenceId: existing.withdrawalId,
      payoutReceiptNumber: null,
      description: `Released reserved funds after customer cancelled request (${existing.withdrawalId})`,
      performedByUid: caller.uid,
      performedByRole: "CUSTOMER",
      createdAt: now,
    };
    tx.set(ledgerRef, ledger);

    return updated;
  });
}

export async function reviewCashWithdrawal(
  db: admin.firestore.Firestore,
  actor: AdminDoc,
  input: { withdrawalId: string; decision: "APPROVE" | "REJECT"; adminNote?: string | null }
): Promise<WithdrawalDoc> {
  if (actor.role !== "MAIN_ADMIN") {
    throw new HttpsError(
      "permission-denied",
      "Only Main Admin can approve or reject withdrawal requests."
    );
  }
  const wId = (input.withdrawalId ?? "").trim();
  if (!wId) {
    throw new HttpsError("invalid-argument", "Withdrawal ID is required.");
  }
  if (input.decision !== "APPROVE" && input.decision !== "REJECT") {
    throw new HttpsError("invalid-argument", "Decision must be APPROVE or REJECT.");
  }
  const adminNote = input.adminNote?.trim() ? input.adminNote.trim().slice(0, 200) : null;

  return db.runTransaction(async (tx) => {
    const wRef = db.collection("withdrawals").doc(wId);
    const wSnap = await tx.get(wRef);
    if (!wSnap.exists) {
      throw new HttpsError("not-found", "Withdrawal request not found.");
    }
    const existing = wSnap.data() as WithdrawalDoc;
    const now = Timestamp.now();

    if (input.decision === "APPROVE") {
      if (existing.status !== "PENDING") {
        throw new HttpsError(
          "failed-precondition",
          `Cannot approve withdrawal from status ${existing.status}.`
        );
      }
      const updated: WithdrawalDoc = {
        ...existing,
        status: "APPROVED",
        adminNote,
        reviewedByUid: actor.uid,
        reviewedByName: actor.name,
        reviewedAt: now,
        updatedAt: now,
      };
      tx.set(wRef, updated);

      await writeAdminAuditLog(tx, db, {
        actorUid: actor.uid,
        actorName: actor.name,
        actorRole: actor.role,
        action: "APPROVE_WITHDRAWAL",
        targetType: "WITHDRAWAL",
        targetId: existing.withdrawalId,
        details: {
          customerId: existing.customerId,
          requestedAmountPaise: existing.requestedAmountPaise,
          adminNote,
        },
      });
      return updated;
    }

    // REJECT (allowed from PENDING or APPROVED before physical payout)
    if (existing.status !== "PENDING" && existing.status !== "APPROVED") {
      throw new HttpsError(
        "failed-precondition",
        `Cannot reject withdrawal from status ${existing.status}.`
      );
    }

    const custRef = db.collection("customers").doc(existing.customerUid);
    const custSnap = await tx.get(custRef);
    if (!custSnap.exists) {
      throw new HttpsError("not-found", "Customer profile not found.");
    }
    const customer = custSnap.data() as CustomerDoc;
    const releasePaise = existing.reservedAmountPaise;
    const newAvailable = customer.walletAvailablePaise + releasePaise;
    const newReserved = Math.max(0, customer.walletReservedPaise - releasePaise);

    const updated: WithdrawalDoc = {
      ...existing,
      status: "REJECTED",
      reservedAmountPaise: 0,
      releasedAmountPaise: releasePaise,
      adminNote,
      reviewedByUid: actor.uid,
      reviewedByName: actor.name,
      reviewedAt: now,
      updatedAt: now,
    };

    tx.update(custRef, {
      walletAvailablePaise: newAvailable,
      walletReservedPaise: newReserved,
      updatedAt: now,
    });
    tx.set(wRef, updated);

    const ledgerRef = db.collection("walletLedger").doc();
    const ledger: WalletLedgerDoc = {
      entryId: ledgerRef.id,
      customerUid: customer.uid,
      customerId: customer.customerId,
      type: "WITHDRAWAL_RELEASE",
      deltaAvailablePaise: releasePaise,
      deltaReservedPaise: -releasePaise,
      balanceAfterAvailablePaise: newAvailable,
      balanceAfterReservedPaise: newReserved,
      referenceType: "WITHDRAWAL",
      referenceId: existing.withdrawalId,
      payoutReceiptNumber: null,
      description: `Released reserved funds after admin rejected withdrawal (${existing.withdrawalId})`,
      performedByUid: actor.uid,
      performedByRole: actor.role,
      createdAt: now,
    };
    tx.set(ledgerRef, ledger);

    await writeAdminAuditLog(tx, db, {
      actorUid: actor.uid,
      actorName: actor.name,
      actorRole: actor.role,
      action: "REJECT_WITHDRAWAL",
      targetType: "WITHDRAWAL",
      targetId: existing.withdrawalId,
      details: {
        customerId: existing.customerId,
        releasedAmountPaise: releasePaise,
        adminNote,
      },
    });

    return updated;
  });
}

export async function confirmCashPayout(
  db: admin.firestore.Firestore,
  actor: AdminDoc,
  input: { withdrawalId: string; actualPaidAmountPaise: number; adminNote?: string | null }
): Promise<WithdrawalDoc> {
  if (actor.role !== "MAIN_ADMIN") {
    throw new HttpsError("permission-denied", "Only Main Admin can confirm physical cash payouts.");
  }
  const wId = (input.withdrawalId ?? "").trim();
  if (!wId) {
    throw new HttpsError("invalid-argument", "Withdrawal ID is required.");
  }
  const adminNote = input.adminNote?.trim() ? input.adminNote.trim().slice(0, 200) : null;

  return db.runTransaction(async (tx) => {
    const wRef = db.collection("withdrawals").doc(wId);
    const countersRef = db.collection("system").doc("counters");

    const [wSnap, countersSnap] = await Promise.all([tx.get(wRef), tx.get(countersRef)]);
    if (!wSnap.exists) {
      throw new HttpsError("not-found", "Withdrawal request not found.");
    }
    const existing = wSnap.data() as WithdrawalDoc;
    if (existing.status !== "APPROVED" || existing.payoutReceiptNumber !== null) {
      throw new HttpsError(
        "failed-precondition",
        `Payout can only be confirmed once for an APPROVED withdrawal (current status: ${existing.status}).`
      );
    }

    const { paidPaise, releasedUnusedPaise } = computePayoutSettlement(
      existing.reservedAmountPaise,
      input.actualPaidAmountPaise
    );

    const custRef = db.collection("customers").doc(existing.customerUid);
    const custSnap = await tx.get(custRef);
    if (!custSnap.exists) {
      throw new HttpsError("not-found", "Customer profile not found.");
    }
    const customer = custSnap.data() as CustomerDoc;

    const prevReceiptSeq = countersSnap.exists
      ? ((countersSnap.data()?.lastReceiptSeq as number | undefined) ?? 0)
      : 0;
    const nextReceiptSeq = prevReceiptSeq + 1;
    const now = Timestamp.now();
    const receiptNumber = formatReceiptNumber(now.toDate(), nextReceiptSeq);

    const reservedAfterPayout = Math.max(0, customer.walletReservedPaise - existing.reservedAmountPaise);
    const availableAfterPayout = customer.walletAvailablePaise + releasedUnusedPaise;
    const totalWithdrawnAfter = customer.totalWithdrawnPaise + paidPaise;

    const updated: WithdrawalDoc = {
      ...existing,
      status: "PAID",
      reservedAmountPaise: 0,
      paidAmountPaise: paidPaise,
      releasedAmountPaise: releasedUnusedPaise,
      payoutReceiptNumber: receiptNumber,
      adminNote: adminNote ?? existing.adminNote,
      paidByUid: actor.uid,
      paidByName: actor.name,
      paidAt: now,
      updatedAt: now,
    };

    tx.set(countersRef, { lastReceiptSeq: nextReceiptSeq }, { merge: true });
    tx.update(custRef, {
      walletAvailablePaise: availableAfterPayout,
      walletReservedPaise: reservedAfterPayout,
      totalWithdrawnPaise: totalWithdrawnAfter,
      updatedAt: now,
    });
    tx.set(wRef, updated);

    const payoutLedgerRef = db.collection("walletLedger").doc();
    const payoutLedger: WalletLedgerDoc = {
      entryId: payoutLedgerRef.id,
      customerUid: customer.uid,
      customerId: customer.customerId,
      type: "WITHDRAWAL_PAYOUT",
      deltaAvailablePaise: 0,
      deltaReservedPaise: -paidPaise,
      balanceAfterAvailablePaise: customer.walletAvailablePaise,
      balanceAfterReservedPaise: customer.walletReservedPaise - paidPaise,
      referenceType: "WITHDRAWAL",
      referenceId: existing.withdrawalId,
      payoutReceiptNumber: receiptNumber,
      description: `Physical cash payout confirmed (${receiptNumber})`,
      performedByUid: actor.uid,
      performedByRole: actor.role,
      createdAt: now,
    };
    tx.set(payoutLedgerRef, payoutLedger);

    if (releasedUnusedPaise > 0) {
      const releaseLedgerRef = db.collection("walletLedger").doc();
      const releaseLedger: WalletLedgerDoc = {
        entryId: releaseLedgerRef.id,
        customerUid: customer.uid,
        customerId: customer.customerId,
        type: "WITHDRAWAL_RELEASE",
        deltaAvailablePaise: releasedUnusedPaise,
        deltaReservedPaise: -releasedUnusedPaise,
        balanceAfterAvailablePaise: availableAfterPayout,
        balanceAfterReservedPaise: reservedAfterPayout,
        referenceType: "WITHDRAWAL",
        referenceId: existing.withdrawalId,
        payoutReceiptNumber: receiptNumber,
        description: `Released unused reserved withdrawal amount (${receiptNumber})`,
        performedByUid: actor.uid,
        performedByRole: actor.role,
        createdAt: now,
      };
      tx.set(releaseLedgerRef, releaseLedger);
    }

    await writeAdminAuditLog(tx, db, {
      actorUid: actor.uid,
      actorName: actor.name,
      actorRole: actor.role,
      action: "CONFIRM_PAYOUT",
      targetType: "WITHDRAWAL",
      targetId: existing.withdrawalId,
      details: {
        customerId: existing.customerId,
        requestedAmountPaise: existing.requestedAmountPaise,
        paidAmountPaise: paidPaise,
        releasedUnusedPaise,
        payoutReceiptNumber: receiptNumber,
      },
    });

    return updated;
  });
}
