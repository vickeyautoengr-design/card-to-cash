import * as admin from "firebase-admin";
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { normalizeMobileNumber } from "../domain/finance";
import { AdminDoc, AdminRole } from "../types";

export interface AuthCaller {
  uid: string;
  phoneNumber: string | null;
}

export function requireAuth(auth: { uid: string; token?: Record<string, unknown> } | undefined): AuthCaller {
  if (!auth?.uid) {
    throw new HttpsError("unauthenticated", "Authentication is required.");
  }
  const phone = typeof auth.token?.phone_number === "string" ? auth.token.phone_number : null;
  return { uid: auth.uid, phoneNumber: phone };
}

export async function requireActiveAdmin(
  db: admin.firestore.Firestore,
  auth: { uid: string; token?: Record<string, unknown> } | undefined
): Promise<AdminDoc> {
  const caller = requireAuth(auth);
  const snap = await db.collection("admins").doc(caller.uid).get();
  if (!snap.exists) {
    throw new HttpsError("permission-denied", "Administrator access required.");
  }
  const data = snap.data() as AdminDoc;
  if (!data.active) {
    throw new HttpsError("permission-denied", "Administrator account is inactive.");
  }
  if (data.role !== "MAIN_ADMIN" && data.role !== "STAFF_ADMIN") {
    throw new HttpsError("permission-denied", "Invalid administrator role.");
  }
  return data;
}

export async function requireMainAdmin(
  db: admin.firestore.Firestore,
  auth: { uid: string; token?: Record<string, unknown> } | undefined
): Promise<AdminDoc> {
  const adminDoc = await requireActiveAdmin(db, auth);
  if (adminDoc.role !== "MAIN_ADMIN") {
    throw new HttpsError("permission-denied", "Only Main Admin can perform this operation.");
  }
  return adminDoc;
}

export async function writeAdminAuditLog(
  tx: admin.firestore.Transaction | null,
  db: admin.firestore.Firestore,
  params: {
    actorUid: string;
    actorName: string;
    actorRole: AdminRole;
    action: string;
    targetType: "CUSTOMER" | "TRANSACTION" | "WITHDRAWAL" | "ADMIN";
    targetId: string;
    details?: Record<string, unknown>;
  }
): Promise<void> {
  const ref = db.collection("adminAuditLogs").doc();
  const payload = {
    logId: ref.id,
    actorUid: params.actorUid,
    actorName: params.actorName,
    actorRole: params.actorRole,
    action: params.action,
    targetType: params.targetType,
    targetId: params.targetId,
    details: params.details ?? {},
    createdAt: FieldValue.serverTimestamp(),
  };
  if (tx) {
    tx.set(ref, payload);
  } else {
    await ref.set(payload);
  }
}

/**
 * Allows the very first authenticated user to initialize themselves as MAIN_ADMIN
 * ONLY when no admins exist in the database yet. Once at least one admin exists,
 * this function permanently locks itself out.
 */
export async function bootstrapFirstMainAdmin(
  db: admin.firestore.Firestore,
  authApp: admin.auth.Auth,
  caller: AuthCaller,
  name: string
): Promise<AdminDoc> {
  const cleanName = (name ?? "").trim();
  if (cleanName.length < 2 || cleanName.length > 80) {
    throw new HttpsError("invalid-argument", "Admin name must be 2 to 80 characters.");
  }
  const phone = caller.phoneNumber ? normalizeMobileNumber(caller.phoneNumber) : "";
  if (!phone) {
    throw new HttpsError("failed-precondition", "Phone-authenticated user is required.");
  }

  const created = await db.runTransaction(async (tx) => {
    const existingAdmins = await tx.get(db.collection("admins").limit(1));
    if (!existingAdmins.empty) {
      throw new HttpsError(
        "already-exists",
        "Main Admin is already initialized. Ask Main Admin to add new staff."
      );
    }

    const adminRef = db.collection("admins").doc(caller.uid);
    const now = Timestamp.now();
    const docData: AdminDoc = {
      uid: caller.uid,
      name: cleanName,
      mobileNumber: phone,
      role: "MAIN_ADMIN",
      active: true,
      createdByUid: caller.uid,
      createdAt: now,
      updatedAt: now,
      lastLoginAt: now,
    };
    tx.set(adminRef, docData);
    await writeAdminAuditLog(tx, db, {
      actorUid: caller.uid,
      actorName: cleanName,
      actorRole: "MAIN_ADMIN",
      action: "BOOTSTRAP_MAIN_ADMIN",
      targetType: "ADMIN",
      targetId: caller.uid,
      details: { mobileNumber: phone },
    });
    return docData;
  });

  await authApp.setCustomUserClaims(caller.uid, {
    isAdmin: true,
    role: "MAIN_ADMIN",
  });

  return created;
}

export async function createOrUpdateAdminAccount(
  db: admin.firestore.Firestore,
  authApp: admin.auth.Auth,
  actor: AdminDoc,
  input: {
    name: string;
    mobileNumber: string;
    role: AdminRole;
    active: boolean;
  }
): Promise<AdminDoc> {
  if (actor.role !== "MAIN_ADMIN") {
    throw new HttpsError("permission-denied", "Only Main Admin can create or update admin accounts.");
  }
  const cleanName = (input.name ?? "").trim();
  if (cleanName.length < 2 || cleanName.length > 80) {
    throw new HttpsError("invalid-argument", "Name must be 2 to 80 characters.");
  }
  if (input.role !== "MAIN_ADMIN" && input.role !== "STAFF_ADMIN") {
    throw new HttpsError("invalid-argument", "Role must be MAIN_ADMIN or STAFF_ADMIN.");
  }
  const phone = normalizeMobileNumber(input.mobileNumber);

  let targetUser: admin.auth.UserRecord;
  try {
    targetUser = await authApp.getUserByPhoneNumber(phone);
  } catch {
    targetUser = await authApp.createUser({
      phoneNumber: phone,
      displayName: cleanName,
    });
  }

  if (targetUser.uid === actor.uid && (!input.active || input.role !== "MAIN_ADMIN")) {
    throw new HttpsError("failed-precondition", "Main Admin cannot deactivate or demote themselves.");
  }

  const now = Timestamp.now();
  const saved = await db.runTransaction(async (tx) => {
    const adminRef = db.collection("admins").doc(targetUser.uid);
    const snap = await tx.get(adminRef);
    const existing = snap.exists ? (snap.data() as AdminDoc) : null;

    const docData: AdminDoc = {
      uid: targetUser.uid,
      name: cleanName,
      mobileNumber: phone,
      role: input.role,
      active: Boolean(input.active),
      createdByUid: existing?.createdByUid ?? actor.uid,
      createdAt: existing?.createdAt ?? now,
      updatedAt: now,
      lastLoginAt: existing?.lastLoginAt ?? null,
    };

    tx.set(adminRef, docData);
    await writeAdminAuditLog(tx, db, {
      actorUid: actor.uid,
      actorName: actor.name,
      actorRole: actor.role,
      action: existing ? "UPDATE_ADMIN_ACCOUNT" : "CREATE_ADMIN_ACCOUNT",
      targetType: "ADMIN",
      targetId: targetUser.uid,
      details: {
        name: cleanName,
        mobileNumber: phone,
        role: input.role,
        active: Boolean(input.active),
      },
    });
    return docData;
  });

  await authApp.setCustomUserClaims(targetUser.uid, {
    isAdmin: saved.active,
    role: saved.active ? saved.role : null,
  });

  return saved;
}
