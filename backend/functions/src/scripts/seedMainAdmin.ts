/**
 * CLI helper to create or promote the Main Admin account in Firebase Auth + Firestore.
 * Usage (after `npm run build`):
 *   node lib/scripts/seedMainAdmin.js "+919876543210" "Business Owner"
 */
import * as admin from "firebase-admin";
import { Timestamp } from "firebase-admin/firestore";
import { normalizeMobileNumber } from "../domain/finance";
import { AdminDoc } from "../types";

async function main(): Promise<void> {
  const [, , rawPhone, rawName] = process.argv;
  if (!rawPhone || !rawName) {
    console.error("Usage: node lib/scripts/seedMainAdmin.js <mobileNumber> <adminName>");
    process.exit(1);
  }
  const phone = normalizeMobileNumber(rawPhone);
  const name = rawName.trim();

  if (!admin.apps.length) {
    admin.initializeApp();
  }
  const auth = admin.auth();
  const db = admin.firestore();

  let user: admin.auth.UserRecord;
  try {
    user = await auth.getUserByPhoneNumber(phone);
  } catch {
    user = await auth.createUser({ phoneNumber: phone, displayName: name });
  }

  const now = Timestamp.now();
  const docData: AdminDoc = {
    uid: user.uid,
    name,
    mobileNumber: phone,
    role: "MAIN_ADMIN",
    active: true,
    createdByUid: user.uid,
    createdAt: now,
    updatedAt: now,
    lastLoginAt: null,
  };

  await db.collection("admins").doc(user.uid).set(docData, { merge: true });
  await auth.setCustomUserClaims(user.uid, { isAdmin: true, role: "MAIN_ADMIN" });
  console.log(`Main Admin ready: uid=${user.uid}, phone=${phone}, name=${name}`);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
