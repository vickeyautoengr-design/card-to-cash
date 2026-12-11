import * as admin from "firebase-admin";
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import {
  assertNoSensitiveCardData,
  formatCustomerId,
  generateReferralCode,
  maskMobileNumber,
  normalizeMobileNumber,
  normalizeReferralCode,
  validateCommissionRate,
} from "../domain/finance";
import {
  AdminDoc,
  CustomerDoc,
  DEFAULT_COMMISSION_RATE_PERCENT,
  STARTING_CUSTOMER_SEQ,
} from "../types";
import { AuthCaller, writeAdminAuditLog } from "./authService";

async function allocateUniqueReferralCode(
  tx: admin.firestore.Transaction,
  db: admin.firestore.Firestore
): Promise<string> {
  for (let attempt = 0; attempt < 10; attempt++) {
    const candidate = generateReferralCode();
    const ref = db.collection("referralCodes").doc(candidate);
    const snap = await tx.get(ref);
    if (!snap.exists) {
      return candidate;
    }
  }
  throw new HttpsError("internal", "Unable to allocate unique referral code. Please retry.");
}

async function createCustomerCore(
  db: admin.firestore.Firestore,
  params: {
    uid: string;
    name: string;
    mobileNumber: string;
    address: string | null;
    referralCodeInput: string | null;
    commissionRatePercent: number;
    registeredByAdmin: AdminDoc | null;
  }
): Promise<CustomerDoc> {
  const cleanName = (params.name ?? "").trim();
  if (cleanName.length < 2 || cleanName.length > 80) {
    throw new HttpsError("invalid-argument", "Customer name must be 2 to 80 characters.");
  }
  assertNoSensitiveCardData(cleanName, "Customer name");

  const cleanAddress = params.address?.trim() ? params.address.trim() : null;
  if (cleanAddress) {
    if (cleanAddress.length > 250) {
      throw new HttpsError("invalid-argument", "Address cannot exceed 250 characters.");
    }
    assertNoSensitiveCardData(cleanAddress, "Address");
  }

  const normalizedPhone = normalizeMobileNumber(params.mobileNumber);
  const cleanRate = validateCommissionRate(params.commissionRatePercent);
  const normalizedInputCode = params.referralCodeInput?.trim()
    ? normalizeReferralCode(params.referralCodeInput)
    : null;

  return db.runTransaction(async (tx) => {
    const customerRef = db.collection("customers").doc(params.uid);
    const mobileRef = db.collection("mobileNumbers").doc(normalizedPhone);
    const countersRef = db.collection("system").doc("counters");

    const [existingCustomerSnap, existingMobileSnap, countersSnap] = await Promise.all([
      tx.get(customerRef),
      tx.get(mobileRef),
      tx.get(countersRef),
    ]);

    if (existingCustomerSnap.exists) {
      throw new HttpsError("already-exists", "Customer profile is already registered.");
    }
    if (existingMobileSnap.exists) {
      throw new HttpsError("already-exists", "This mobile number is already registered to another customer.");
    }

    let referrerUid: string | null = null;
    let referrerCustomerId: string | null = null;
    let referrerName: string | null = null;
    let referrerCode: string | null = null;
    let referrerRef: admin.firestore.DocumentReference | null = null;

    if (normalizedInputCode) {
      const codeDocRef = db.collection("referralCodes").doc(normalizedInputCode);
      const codeSnap = await tx.get(codeDocRef);
      if (!codeSnap.exists) {
        throw new HttpsError("not-found", "Invalid referral code.");
      }
      const codeData = codeSnap.data() as {
        ownerUid: string;
        ownerCustomerId: string;
        ownerName: string;
      };
      if (codeData.ownerUid === params.uid) {
        throw new HttpsError("invalid-argument", "Self-referral is not allowed.");
      }
      referrerRef = db.collection("customers").doc(codeData.ownerUid);
      const referrerSnap = await tx.get(referrerRef);
      if (!referrerSnap.exists) {
        throw new HttpsError("failed-precondition", "Referrer account was not found.");
      }
      const referrerDoc = referrerSnap.data() as CustomerDoc;
      if (referrerDoc.status !== "ACTIVE") {
        throw new HttpsError("failed-precondition", "Referrer account is not active.");
      }
      referrerUid = referrerDoc.uid;
      referrerCustomerId = referrerDoc.customerId;
      referrerName = referrerDoc.name;
      referrerCode = normalizedInputCode;
    }

    const ownReferralCode = await allocateUniqueReferralCode(tx, db);
    const prevSeq = countersSnap.exists
      ? ((countersSnap.data()?.lastCustomerSeq as number | undefined) ?? STARTING_CUSTOMER_SEQ)
      : STARTING_CUSTOMER_SEQ;
    const nextSeq = prevSeq + 1;
    const customerId = formatCustomerId(nextSeq);
    const now = Timestamp.now();

    const newCustomer: CustomerDoc = {
      uid: params.uid,
      customerId,
      name: cleanName,
      mobileNumber: normalizedPhone,
      address: cleanAddress,
      referralCode: ownReferralCode,
      referredByUid: referrerUid,
      referredByCustomerId: referrerCustomerId,
      referredByName: referrerName,
      referredByCode: referrerCode,
      commissionRatePercent: cleanRate,
      walletAvailablePaise: 0,
      walletReservedPaise: 0,
      totalCommissionEarnedPaise: 0,
      totalWithdrawnPaise: 0,
      referredCount: 0,
      status: "ACTIVE",
      registeredByAdminUid: params.registeredByAdmin ? params.registeredByAdmin.uid : null,
      createdAt: now,
      updatedAt: now,
      lastLoginAt: now,
    };

    tx.set(
      countersRef,
      { lastCustomerSeq: nextSeq },
      { merge: true }
    );
    tx.set(customerRef, newCustomer);
    tx.set(mobileRef, {
      mobileNumber: normalizedPhone,
      uid: params.uid,
      customerId,
      createdAt: now,
    });
    tx.set(db.collection("referralCodes").doc(ownReferralCode), {
      code: ownReferralCode,
      ownerUid: params.uid,
      ownerCustomerId: customerId,
      ownerName: cleanName,
      createdAt: now,
    });

    if (referrerRef) {
      tx.update(referrerRef, {
        referredCount: FieldValue.increment(1),
        updatedAt: now,
      });
    }

    if (params.registeredByAdmin) {
      await writeAdminAuditLog(tx, db, {
        actorUid: params.registeredByAdmin.uid,
        actorName: params.registeredByAdmin.name,
        actorRole: params.registeredByAdmin.role,
        action: "REGISTER_CUSTOMER",
        targetType: "CUSTOMER",
        targetId: params.uid,
        details: {
          customerId,
          mobileNumber: normalizedPhone,
          commissionRatePercent: cleanRate,
          referredByCustomerId: referrerCustomerId,
        },
      });
    }

    return newCustomer;
  });
}

export async function registerSelfCustomer(
  db: admin.firestore.Firestore,
  caller: AuthCaller,
  input: {
    name: string;
    address?: string | null;
    referralCode?: string | null;
  }
): Promise<CustomerDoc> {
  if (!caller.phoneNumber) {
    throw new HttpsError("failed-precondition", "Verified mobile number is required for registration.");
  }
  return createCustomerCore(db, {
    uid: caller.uid,
    name: input.name,
    mobileNumber: caller.phoneNumber,
    address: input.address ?? null,
    referralCodeInput: input.referralCode ?? null,
    commissionRatePercent: DEFAULT_COMMISSION_RATE_PERCENT,
    registeredByAdmin: null,
  });
}

export async function adminRegisterCustomer(
  db: admin.firestore.Firestore,
  authApp: admin.auth.Auth,
  actor: AdminDoc,
  input: {
    name: string;
    mobileNumber: string;
    address?: string | null;
    referralCode?: string | null;
    commissionRatePercent?: number | null;
  }
): Promise<CustomerDoc> {
  let targetRate = DEFAULT_COMMISSION_RATE_PERCENT;
  if (input.commissionRatePercent !== undefined && input.commissionRatePercent !== null) {
    if (actor.role !== "MAIN_ADMIN") {
      throw new HttpsError(
        "permission-denied",
        "Staff Admin cannot set custom commission rates. Only Main Admin can configure rates."
      );
    }
    targetRate = validateCommissionRate(input.commissionRatePercent);
  }

  const normalizedPhone = normalizeMobileNumber(input.mobileNumber);
  const cleanName = (input.name ?? "").trim();

  let userRecord: admin.auth.UserRecord;
  try {
    userRecord = await authApp.getUserByPhoneNumber(normalizedPhone);
  } catch {
    userRecord = await authApp.createUser({
      phoneNumber: normalizedPhone,
      displayName: cleanName || undefined,
    });
  }

  return createCustomerCore(db, {
    uid: userRecord.uid,
    name: cleanName,
    mobileNumber: normalizedPhone,
    address: input.address ?? null,
    referralCodeInput: input.referralCode ?? null,
    commissionRatePercent: targetRate,
    registeredByAdmin: actor,
  });
}

export async function updateCustomerProfile(
  db: admin.firestore.Firestore,
  caller: AuthCaller,
  input: { name: string; address?: string | null }
): Promise<{ name: string; address: string | null }> {
  const cleanName = (input.name ?? "").trim();
  if (cleanName.length < 2 || cleanName.length > 80) {
    throw new HttpsError("invalid-argument", "Name must be 2 to 80 characters.");
  }
  assertNoSensitiveCardData(cleanName, "Name");
  const cleanAddress = input.address?.trim() ? input.address.trim() : null;
  if (cleanAddress) {
    if (cleanAddress.length > 250) {
      throw new HttpsError("invalid-argument", "Address cannot exceed 250 characters.");
    }
    assertNoSensitiveCardData(cleanAddress, "Address");
  }

  const ref = db.collection("customers").doc(caller.uid);
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists) {
      throw new HttpsError("not-found", "Customer profile not found.");
    }
    const customer = snap.data() as CustomerDoc;
    tx.update(ref, {
      name: cleanName,
      address: cleanAddress,
      updatedAt: Timestamp.now(),
    });
    tx.update(db.collection("referralCodes").doc(customer.referralCode), {
      ownerName: cleanName,
    });
  });

  return { name: cleanName, address: cleanAddress };
}

export async function updateCustomerCommissionRate(
  db: admin.firestore.Firestore,
  actor: AdminDoc,
  input: {
    customerUid: string;
    newRatePercent: number;
    reason?: string | null;
  }
): Promise<{ oldRatePercent: number; newRatePercent: number }> {
  if (actor.role !== "MAIN_ADMIN") {
    throw new HttpsError("permission-denied", "Only Main Admin can change commission rates.");
  }
  const cleanRate = validateCommissionRate(input.newRatePercent);
  const reason = input.reason?.trim() ? input.reason.trim().slice(0, 200) : null;

  return db.runTransaction(async (tx) => {
    const custRef = db.collection("customers").doc(input.customerUid);
    const snap = await tx.get(custRef);
    if (!snap.exists) {
      throw new HttpsError("not-found", "Customer not found.");
    }
    const customer = snap.data() as CustomerDoc;
    const oldRate = customer.commissionRatePercent;
    if (oldRate === cleanRate) {
      throw new HttpsError("invalid-argument", "New commission rate is identical to the current rate.");
    }

    const now = Timestamp.now();
    // Rate change applies only to future transactions; existing approved transactions remain untouched.
    tx.update(custRef, {
      commissionRatePercent: cleanRate,
      updatedAt: now,
    });

    const rateLogRef = db.collection("commissionRateAuditLogs").doc();
    tx.set(rateLogRef, {
      logId: rateLogRef.id,
      customerUid: customer.uid,
      customerId: customer.customerId,
      customerName: customer.name,
      oldRatePercent: oldRate,
      newRatePercent: cleanRate,
      reason,
      changedByUid: actor.uid,
      changedByName: actor.name,
      changedByRole: actor.role,
      createdAt: now,
    });

    await writeAdminAuditLog(tx, db, {
      actorUid: actor.uid,
      actorName: actor.name,
      actorRole: actor.role,
      action: "UPDATE_COMMISSION_RATE",
      targetType: "CUSTOMER",
      targetId: customer.uid,
      details: {
        customerId: customer.customerId,
        oldRatePercent: oldRate,
        newRatePercent: cleanRate,
        reason,
      },
    });

    return { oldRatePercent: oldRate, newRatePercent: cleanRate };
  });
}

export async function updateCustomerReferralByAdmin(
  db: admin.firestore.Firestore,
  actor: AdminDoc,
  input: {
    customerUid: string;
    newReferralCode: string;
    reason?: string | null;
  }
): Promise<{ referredByCustomerId: string; referredByName: string }> {
  if (actor.role !== "MAIN_ADMIN") {
    throw new HttpsError(
      "permission-denied",
      "Only Main Admin can assign or modify a customer's referral."
    );
  }
  const cleanCode = normalizeReferralCode(input.newReferralCode);
  const reason = input.reason?.trim() ? input.reason.trim().slice(0, 200) : null;

  return db.runTransaction(async (tx) => {
    const custRef = db.collection("customers").doc(input.customerUid);
    const codeRef = db.collection("referralCodes").doc(cleanCode);

    const [custSnap, codeSnap] = await Promise.all([tx.get(custRef), tx.get(codeRef)]);
    if (!custSnap.exists) {
      throw new HttpsError("not-found", "Customer not found.");
    }
    if (!codeSnap.exists) {
      throw new HttpsError("not-found", "Referral code not found.");
    }

    const customer = custSnap.data() as CustomerDoc;
    const codeData = codeSnap.data() as { ownerUid: string; ownerCustomerId: string; ownerName: string };

    if (codeData.ownerUid === customer.uid) {
      throw new HttpsError("invalid-argument", "Self-referral is not allowed.");
    }
    if (customer.referredByUid === codeData.ownerUid) {
      throw new HttpsError("already-exists", "Duplicate referral: customer is already referred by this user.");
    }

    const newReferrerRef = db.collection("customers").doc(codeData.ownerUid);
    const newReferrerSnap = await tx.get(newReferrerRef);
    if (!newReferrerSnap.exists) {
      throw new HttpsError("not-found", "Referrer profile not found.");
    }
    const newReferrer = newReferrerSnap.data() as CustomerDoc;

    // Prevent direct 2-node cycle (A -> B and B -> A).
    if (newReferrer.referredByUid === customer.uid) {
      throw new HttpsError("invalid-argument", "Circular referral is not allowed.");
    }

    const now = Timestamp.now();
    if (customer.referredByUid) {
      const oldReferrerRef = db.collection("customers").doc(customer.referredByUid);
      tx.update(oldReferrerRef, {
        referredCount: FieldValue.increment(-1),
        updatedAt: now,
      });
    }

    tx.update(newReferrerRef, {
      referredCount: FieldValue.increment(1),
      updatedAt: now,
    });
    tx.update(custRef, {
      referredByUid: newReferrer.uid,
      referredByCustomerId: newReferrer.customerId,
      referredByName: newReferrer.name,
      referredByCode: cleanCode,
      updatedAt: now,
    });

    await writeAdminAuditLog(tx, db, {
      actorUid: actor.uid,
      actorName: actor.name,
      actorRole: actor.role,
      action: "UPDATE_CUSTOMER_REFERRAL",
      targetType: "CUSTOMER",
      targetId: customer.uid,
      details: {
        customerId: customer.customerId,
        previousReferrerCustomerId: customer.referredByCustomerId,
        newReferrerCustomerId: newReferrer.customerId,
        reason,
      },
    });

    return {
      referredByCustomerId: newReferrer.customerId,
      referredByName: newReferrer.name,
    };
  });
}

export async function recordCustomerOrAdminLogin(
  db: admin.firestore.Firestore,
  caller: AuthCaller,
  appType: "CUSTOMER" | "ADMIN"
): Promise<{ recorded: boolean }> {
  const now = Timestamp.now();
  if (appType === "CUSTOMER") {
    const custRef = db.collection("customers").doc(caller.uid);
    const snap = await custRef.get();
    if (!snap.exists) {
      return { recorded: false };
    }
    const cust = snap.data() as CustomerDoc;
    const batch = db.batch();
    batch.update(custRef, { lastLoginAt: now });
    const logRef = db.collection("loginEvents").doc();
    batch.set(logRef, {
      eventId: logRef.id,
      uid: cust.uid,
      customerId: cust.customerId,
      name: cust.name,
      mobileNumber: cust.mobileNumber,
      appType: "CUSTOMER",
      createdAt: now,
    });
    await batch.commit();
    return { recorded: true };
  } else {
    const adminRef = db.collection("admins").doc(caller.uid);
    const snap = await adminRef.get();
    if (!snap.exists) {
      return { recorded: false };
    }
    await adminRef.update({ lastLoginAt: now });
    return { recorded: true };
  }
}

export async function getReferredCustomersForCaller(
  db: admin.firestore.Firestore,
  caller: AuthCaller
): Promise<Array<{
  uid: string;
  customerId: string;
  name: string;
  maskedMobile: string;
  status: string;
  createdAtMillis: number;
}>> {
  const snap = await db
    .collection("customers")
    .where("referredByUid", "==", caller.uid)
    .orderBy("createdAt", "desc")
    .get();

  return snap.docs.map((doc) => {
    const d = doc.data() as CustomerDoc;
    return {
      uid: d.uid,
      customerId: d.customerId,
      name: d.name,
      maskedMobile: maskMobileNumber(d.mobileNumber),
      status: d.status,
      createdAtMillis: d.createdAt.toMillis(),
    };
  });
}
