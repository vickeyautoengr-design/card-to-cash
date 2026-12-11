import * as admin from "firebase-admin";
import { Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import {
  assertNoSensitiveCardData,
  calculateCommissionPaise,
  normalizeReferenceNumber,
  validatePositivePaise,
} from "../domain/finance";
import { AdminDoc, CustomerDoc, SwipeTransactionDoc, WalletLedgerDoc } from "../types";
import { writeAdminAuditLog } from "./authService";

export async function createSwipeTransaction(
  db: admin.firestore.Firestore,
  actor: AdminDoc,
  input: {
    customerUid?: string;
    customerId?: string;
    referenceNumber: string;
    transactionDateMillis: number;
    amountPaise: number;
    notes?: string | null;
  }
): Promise<SwipeTransactionDoc> {
  const cleanAmountPaise = validatePositivePaise(input.amountPaise, "Transaction amount");
  const normalizedRef = normalizeReferenceNumber(input.referenceNumber);
  const cleanNotes = input.notes?.trim() ? input.notes.trim().slice(0, 250) : null;
  if (cleanNotes) {
    assertNoSensitiveCardData(cleanNotes, "Transaction notes");
  }

  if (
    typeof input.transactionDateMillis !== "number" ||
    !Number.isFinite(input.transactionDateMillis) ||
    input.transactionDateMillis <= 0
  ) {
    throw new HttpsError("invalid-argument", "Valid transaction date is required.");
  }
  const txDate = Timestamp.fromMillis(input.transactionDateMillis);

  let targetCustomerUid = input.customerUid?.trim() || "";
  if (!targetCustomerUid && input.customerId?.trim()) {
    const q = await db
      .collection("customers")
      .where("customerId", "==", input.customerId.trim().toUpperCase())
      .limit(1)
      .get();
    if (q.empty) {
      throw new HttpsError("not-found", "Customer ID not found.");
    }
    targetCustomerUid = q.docs[0].id;
  }
  if (!targetCustomerUid) {
    throw new HttpsError("invalid-argument", "Customer UID or Customer ID is required.");
  }

  return db.runTransaction(async (tx) => {
    const custRef = db.collection("customers").doc(targetCustomerUid);
    const refLockDoc = db.collection("transactionRefs").doc(normalizedRef);

    const [custSnap, refLockSnap] = await Promise.all([tx.get(custRef), tx.get(refLockDoc)]);
    if (!custSnap.exists) {
      throw new HttpsError("not-found", "Customer not found.");
    }
    if (refLockSnap.exists) {
      throw new HttpsError(
        "already-exists",
        `Duplicate transaction reference number: ${normalizedRef}`
      );
    }

    const customer = custSnap.data() as CustomerDoc;
    if (customer.status !== "ACTIVE") {
      throw new HttpsError("failed-precondition", "Customer account is not active.");
    }

    // Single-level direct referral only: look up customer's direct referrer ONLY.
    let referrerUid: string | null = null;
    let referrerCustomerId: string | null = null;
    let referrerName: string | null = null;
    let applicableRate = 0;
    let estimatedCommissionPaise = 0;

    if (customer.referredByUid) {
      const refSnap = await tx.get(db.collection("customers").doc(customer.referredByUid));
      if (refSnap.exists) {
        const referrer = refSnap.data() as CustomerDoc;
        if (referrer.status === "ACTIVE") {
          referrerUid = referrer.uid;
          referrerCustomerId = referrer.customerId;
          referrerName = referrer.name;
          applicableRate = referrer.commissionRatePercent;
          estimatedCommissionPaise = calculateCommissionPaise(cleanAmountPaise, applicableRate);
        }
      }
    }

    const newTxRef = db.collection("transactions").doc();
    const now = Timestamp.now();

    const docData: SwipeTransactionDoc = {
      transactionId: newTxRef.id,
      referenceNumber: input.referenceNumber.trim(),
      normalizedReferenceNumber: normalizedRef,
      customerUid: customer.uid,
      customerId: customer.customerId,
      customerName: customer.name,
      transactionDate: txDate,
      amountPaise: cleanAmountPaise,
      referrerUid,
      referrerCustomerId,
      referrerName,
      applicableCommissionRatePercent: applicableRate,
      calculatedCommissionPaise: estimatedCommissionPaise,
      status: "PENDING",
      commissionCredited: false,
      notes: cleanNotes,
      createdByUid: actor.uid,
      createdByName: actor.name,
      createdByRole: actor.role,
      reviewedByUid: null,
      reviewedByName: null,
      reviewedAt: null,
      rejectionReason: null,
      createdAt: now,
      updatedAt: now,
    };

    tx.set(newTxRef, docData);
    tx.set(refLockDoc, {
      referenceNumber: docData.referenceNumber,
      normalizedReferenceNumber: normalizedRef,
      transactionId: newTxRef.id,
      createdAt: now,
    });

    await writeAdminAuditLog(tx, db, {
      actorUid: actor.uid,
      actorName: actor.name,
      actorRole: actor.role,
      action: "CREATE_TRANSACTION",
      targetType: "TRANSACTION",
      targetId: newTxRef.id,
      details: {
        referenceNumber: normalizedRef,
        customerId: customer.customerId,
        amountPaise: cleanAmountPaise,
        referrerCustomerId,
        applicableCommissionRatePercent: applicableRate,
        estimatedCommissionPaise,
      },
    });

    return docData;
  });
}

export async function approveSwipeTransaction(
  db: admin.firestore.Firestore,
  actor: AdminDoc,
  input: { transactionId: string }
): Promise<SwipeTransactionDoc> {
  if (actor.role !== "MAIN_ADMIN") {
    throw new HttpsError("permission-denied", "Only Main Admin can approve transactions.");
  }
  const txId = (input.transactionId ?? "").trim();
  if (!txId) {
    throw new HttpsError("invalid-argument", "Transaction ID is required.");
  }

  return db.runTransaction(async (tx) => {
    const txRef = db.collection("transactions").doc(txId);
    const txSnap = await tx.get(txRef);
    if (!txSnap.exists) {
      throw new HttpsError("not-found", "Transaction not found.");
    }
    const existing = txSnap.data() as SwipeTransactionDoc;
    if (existing.status !== "PENDING" || existing.commissionCredited) {
      throw new HttpsError(
        "failed-precondition",
        `Transaction cannot be approved from status ${existing.status}.`
      );
    }

    // Re-read transacting customer and direct referrer inside atomic transaction
    const custSnap = await tx.get(db.collection("customers").doc(existing.customerUid));
    if (!custSnap.exists) {
      throw new HttpsError("not-found", "Transacting customer no longer exists.");
    }
    const customer = custSnap.data() as CustomerDoc;

    let referrerUid: string | null = null;
    let referrerCustomerId: string | null = null;
    let referrerName: string | null = null;
    let appliedRate = 0;
    let finalCommissionPaise = 0;
    let referrerSnap: admin.firestore.DocumentSnapshot | null = null;
    let referrerRef: admin.firestore.DocumentReference | null = null;

    if (customer.referredByUid) {
      referrerRef = db.collection("customers").doc(customer.referredByUid);
      referrerSnap = await tx.get(referrerRef);
      if (referrerSnap.exists) {
        const referrer = referrerSnap.data() as CustomerDoc;
        if (referrer.status === "ACTIVE") {
          referrerUid = referrer.uid;
          referrerCustomerId = referrer.customerId;
          referrerName = referrer.name;
          appliedRate = referrer.commissionRatePercent;
          finalCommissionPaise = calculateCommissionPaise(existing.amountPaise, appliedRate);
        }
      }
    }

    const now = Timestamp.now();
    const updatedTx: SwipeTransactionDoc = {
      ...existing,
      referrerUid,
      referrerCustomerId,
      referrerName,
      applicableCommissionRatePercent: appliedRate,
      calculatedCommissionPaise: finalCommissionPaise,
      status: "APPROVED",
      commissionCredited: finalCommissionPaise > 0,
      reviewedByUid: actor.uid,
      reviewedByName: actor.name,
      reviewedAt: now,
      updatedAt: now,
    };

    tx.set(txRef, updatedTx);

    if (referrerRef && referrerSnap?.exists && finalCommissionPaise > 0) {
      const referrer = referrerSnap.data() as CustomerDoc;
      const newAvailable = referrer.walletAvailablePaise + finalCommissionPaise;
      const newEarned = referrer.totalCommissionEarnedPaise + finalCommissionPaise;

      tx.update(referrerRef, {
        walletAvailablePaise: newAvailable,
        totalCommissionEarnedPaise: newEarned,
        updatedAt: now,
      });

      const ledgerRef = db.collection("walletLedger").doc();
      const ledgerEntry: WalletLedgerDoc = {
        entryId: ledgerRef.id,
        customerUid: referrer.uid,
        customerId: referrer.customerId,
        type: "COMMISSION_CREDIT",
        deltaAvailablePaise: finalCommissionPaise,
        deltaReservedPaise: 0,
        balanceAfterAvailablePaise: newAvailable,
        balanceAfterReservedPaise: referrer.walletReservedPaise,
        referenceType: "TRANSACTION",
        referenceId: existing.transactionId,
        payoutReceiptNumber: null,
        description: `Referral commission (${appliedRate}%) for ${customer.customerId} (${existing.referenceNumber})`,
        performedByUid: actor.uid,
        performedByRole: actor.role,
        createdAt: now,
      };
      tx.set(ledgerRef, ledgerEntry);
    }

    await writeAdminAuditLog(tx, db, {
      actorUid: actor.uid,
      actorName: actor.name,
      actorRole: actor.role,
      action: "APPROVE_TRANSACTION",
      targetType: "TRANSACTION",
      targetId: existing.transactionId,
      details: {
        referenceNumber: existing.normalizedReferenceNumber,
        amountPaise: existing.amountPaise,
        referrerCustomerId,
        appliedRate,
        finalCommissionPaise,
      },
    });

    return updatedTx;
  });
}

export async function rejectSwipeTransaction(
  db: admin.firestore.Firestore,
  actor: AdminDoc,
  input: { transactionId: string; reason?: string | null }
): Promise<SwipeTransactionDoc> {
  if (actor.role !== "MAIN_ADMIN") {
    throw new HttpsError("permission-denied", "Only Main Admin can reject transactions.");
  }
  const txId = (input.transactionId ?? "").trim();
  if (!txId) {
    throw new HttpsError("invalid-argument", "Transaction ID is required.");
  }
  const reason = input.reason?.trim() ? input.reason.trim().slice(0, 200) : "Rejected by Main Admin";

  return db.runTransaction(async (tx) => {
    const txRef = db.collection("transactions").doc(txId);
    const txSnap = await tx.get(txRef);
    if (!txSnap.exists) {
      throw new HttpsError("not-found", "Transaction not found.");
    }
    const existing = txSnap.data() as SwipeTransactionDoc;
    if (existing.status !== "PENDING" || existing.commissionCredited) {
      throw new HttpsError(
        "failed-precondition",
        `Transaction cannot be rejected from status ${existing.status}.`
      );
    }

    const now = Timestamp.now();
    const updatedTx: SwipeTransactionDoc = {
      ...existing,
      calculatedCommissionPaise: 0,
      status: "REJECTED",
      commissionCredited: false,
      reviewedByUid: actor.uid,
      reviewedByName: actor.name,
      reviewedAt: now,
      rejectionReason: reason,
      updatedAt: now,
    };

    tx.set(txRef, updatedTx);

    await writeAdminAuditLog(tx, db, {
      actorUid: actor.uid,
      actorName: actor.name,
      actorRole: actor.role,
      action: "REJECT_TRANSACTION",
      targetType: "TRANSACTION",
      targetId: existing.transactionId,
      details: {
        referenceNumber: existing.normalizedReferenceNumber,
        reason,
      },
    });

    return updatedTx;
  });
}
