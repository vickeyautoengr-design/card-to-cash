import * as admin from "firebase-admin";
import { onCall } from "firebase-functions/v2/https";
import { FUNCTION_REGION } from "./types";
import { toHttpsError } from "./utils/errors";
import {
  bootstrapFirstMainAdmin,
  createOrUpdateAdminAccount,
  requireActiveAdmin,
  requireAuth,
  requireMainAdmin,
} from "./services/authService";
import {
  adminRegisterCustomer,
  getReferredCustomersForCaller,
  recordCustomerOrAdminLogin,
  registerSelfCustomer,
  updateCustomerCommissionRate,
  updateCustomerProfile,
  updateCustomerReferralByAdmin,
} from "./services/customerService";
import {
  approveSwipeTransaction,
  createSwipeTransaction,
  rejectSwipeTransaction,
} from "./services/transactionService";
import {
  cancelCashWithdrawal,
  confirmCashPayout,
  requestCashWithdrawal,
  reviewCashWithdrawal,
} from "./services/withdrawalService";
import { generateAdminReport, getAdminDashboardSummary, ReportType } from "./services/reportService";

if (!admin.apps.length) {
  admin.initializeApp();
}

const db = admin.firestore();
const authApp = admin.auth();

export const registerCustomer = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const caller = requireAuth(req.auth);
    const data = (req.data ?? {}) as {
      name: string;
      address?: string | null;
      referralCode?: string | null;
    };
    return await registerSelfCustomer(db, caller, data);
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const updateMyProfile = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const caller = requireAuth(req.auth);
    const data = (req.data ?? {}) as { name: string; address?: string | null };
    return await updateCustomerProfile(db, caller, data);
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const recordLogin = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const caller = requireAuth(req.auth);
    const data = (req.data ?? {}) as { appType?: "CUSTOMER" | "ADMIN" };
    return await recordCustomerOrAdminLogin(
      db,
      caller,
      data.appType === "ADMIN" ? "ADMIN" : "CUSTOMER"
    );
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const getReferredCustomers = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const caller = requireAuth(req.auth);
    const items = await getReferredCustomersForCaller(db, caller);
    return { items };
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const requestWithdrawal = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const caller = requireAuth(req.auth);
    const data = (req.data ?? {}) as { amountPaise: number; note?: string | null };
    return await requestCashWithdrawal(db, caller, data);
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const cancelWithdrawal = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const caller = requireAuth(req.auth);
    const data = (req.data ?? {}) as { withdrawalId: string };
    return await cancelCashWithdrawal(db, caller, data);
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const bootstrapMainAdmin = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const caller = requireAuth(req.auth);
    const data = (req.data ?? {}) as { name: string };
    return await bootstrapFirstMainAdmin(db, authApp, caller, data.name);
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const adminUpsertStaff = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const actor = await requireMainAdmin(db, req.auth);
    const data = (req.data ?? {}) as {
      name: string;
      mobileNumber: string;
      role: "MAIN_ADMIN" | "STAFF_ADMIN";
      active: boolean;
    };
    return await createOrUpdateAdminAccount(db, authApp, actor, data);
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const adminCreateCustomer = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const actor = await requireActiveAdmin(db, req.auth);
    const data = (req.data ?? {}) as {
      name: string;
      mobileNumber: string;
      address?: string | null;
      referralCode?: string | null;
      commissionRatePercent?: number | null;
    };
    return await adminRegisterCustomer(db, authApp, actor, data);
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const adminUpdateCommissionRate = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const actor = await requireMainAdmin(db, req.auth);
    const data = (req.data ?? {}) as {
      customerUid: string;
      newRatePercent: number;
      reason?: string | null;
    };
    return await updateCustomerCommissionRate(db, actor, data);
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const adminUpdateCustomerReferral = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const actor = await requireMainAdmin(db, req.auth);
    const data = (req.data ?? {}) as {
      customerUid: string;
      newReferralCode: string;
      reason?: string | null;
    };
    return await updateCustomerReferralByAdmin(db, actor, data);
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const adminCreateTransaction = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const actor = await requireActiveAdmin(db, req.auth);
    const data = (req.data ?? {}) as {
      customerUid?: string;
      customerId?: string;
      referenceNumber: string;
      transactionDateMillis: number;
      amountPaise: number;
      notes?: string | null;
    };
    return await createSwipeTransaction(db, actor, data);
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const adminApproveTransaction = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const actor = await requireMainAdmin(db, req.auth);
    const data = (req.data ?? {}) as { transactionId: string };
    return await approveSwipeTransaction(db, actor, data);
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const adminRejectTransaction = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const actor = await requireMainAdmin(db, req.auth);
    const data = (req.data ?? {}) as { transactionId: string; reason?: string | null };
    return await rejectSwipeTransaction(db, actor, data);
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const adminReviewWithdrawal = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const actor = await requireMainAdmin(db, req.auth);
    const data = (req.data ?? {}) as {
      withdrawalId: string;
      decision: "APPROVE" | "REJECT";
      adminNote?: string | null;
    };
    return await reviewCashWithdrawal(db, actor, data);
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const adminConfirmPayout = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const actor = await requireMainAdmin(db, req.auth);
    const data = (req.data ?? {}) as {
      withdrawalId: string;
      actualPaidAmountPaise: number;
      adminNote?: string | null;
    };
    return await confirmCashPayout(db, actor, data);
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const adminGetDashboardSummary = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    await requireActiveAdmin(db, req.auth);
    return await getAdminDashboardSummary(db);
  } catch (err) {
    throw toHttpsError(err);
  }
});

export const adminGenerateReport = onCall({ region: FUNCTION_REGION }, async (req) => {
  try {
    const actor = await requireActiveAdmin(db, req.auth);
    const data = (req.data ?? {}) as {
      reportType: ReportType;
      customerId?: string | null;
      fromDateMillis?: number | null;
      toDateMillis?: number | null;
    };
    return await generateAdminReport(db, actor, data);
  } catch (err) {
    throw toHttpsError(err);
  }
});
