import * as admin from "firebase-admin";
import { Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { paiseToRupees } from "../domain/finance";
import { AdminDoc, CustomerDoc, SwipeTransactionDoc, WithdrawalDoc } from "../types";

export type ReportType =
  | "DAILY_TRANSACTIONS"
  | "WEEKLY_TRANSACTIONS"
  | "MONTHLY_TRANSACTIONS"
  | "CUSTOMER_TRANSACTIONS"
  | "CUSTOMER_COMMISSION"
  | "REFERRAL_PERFORMANCE"
  | "PENDING_COMMISSIONS"
  | "COMPLETED_COMMISSIONS"
  | "WITHDRAWAL_REQUESTS"
  | "COMPLETED_PAYOUTS"
  | "STAFF_ACTIVITY"
  | "COMMISSION_RATE_CHANGES";

const STAFF_PERMITTED_REPORTS = new Set<ReportType>([
  "DAILY_TRANSACTIONS",
  "WEEKLY_TRANSACTIONS",
  "MONTHLY_TRANSACTIONS",
  "CUSTOMER_TRANSACTIONS",
  "CUSTOMER_COMMISSION",
  "REFERRAL_PERFORMANCE",
  "PENDING_COMMISSIONS",
  "COMPLETED_COMMISSIONS",
]);

function escapeCsvCell(value: string | number | null | undefined): string {
  const str = value === null || value === undefined ? "" : String(value);
  if (/[",\n\r]/.test(str)) {
    return `"${str.replace(/"/g, '""')}"`;
  }
  return str;
}

function toCsv(columns: string[], rows: string[][]): string {
  const header = columns.map(escapeCsvCell).join(",");
  const body = rows.map((r) => r.map(escapeCsvCell).join(",")).join("\n");
  return body ? `${header}\n${body}` : header;
}

function formatIsoDate(ts: Timestamp | null | undefined): string {
  if (!ts) return "";
  return ts.toDate().toISOString().replace("T", " ").slice(0, 19);
}

export async function getAdminDashboardSummary(
  db: admin.firestore.Firestore
): Promise<{
  totalRegisteredCustomers: number;
  totalActiveCustomers: number;
  recentLogins: Array<{
    uid: string;
    customerId: string;
    name: string;
    mobileNumber: string;
    lastLoginAtMillis: number;
  }>;
  totalTransactions: number;
  pendingTransactions: number;
  approvedTransactions: number;
  totalCommissionEarnedPaise: number;
  pendingWithdrawalRequests: number;
  completedCashPayoutsCount: number;
  completedCashPayoutsPaise: number;
}> {
  const [customersSnap, txSnap, withdrawalsSnap] = await Promise.all([
    db.collection("customers").get(),
    db.collection("transactions").get(),
    db.collection("withdrawals").get(),
  ]);

  let totalActiveCustomers = 0;
  let totalCommissionEarnedPaise = 0;
  const customers: CustomerDoc[] = [];

  for (const doc of customersSnap.docs) {
    const c = doc.data() as CustomerDoc;
    customers.push(c);
    if (c.status === "ACTIVE") totalActiveCustomers++;
    totalCommissionEarnedPaise += c.totalCommissionEarnedPaise ?? 0;
  }

  const recentLogins = customers
    .slice()
    .sort((a, b) => b.lastLoginAt.toMillis() - a.lastLoginAt.toMillis())
    .slice(0, 10)
    .map((c) => ({
      uid: c.uid,
      customerId: c.customerId,
      name: c.name,
      mobileNumber: c.mobileNumber,
      lastLoginAtMillis: c.lastLoginAt.toMillis(),
    }));

  let pendingTransactions = 0;
  let approvedTransactions = 0;
  for (const doc of txSnap.docs) {
    const t = doc.data() as SwipeTransactionDoc;
    if (t.status === "PENDING") pendingTransactions++;
    else if (t.status === "APPROVED") approvedTransactions++;
  }

  let pendingWithdrawalRequests = 0;
  let completedCashPayoutsCount = 0;
  let completedCashPayoutsPaise = 0;
  for (const doc of withdrawalsSnap.docs) {
    const w = doc.data() as WithdrawalDoc;
    if (w.status === "PENDING" || w.status === "APPROVED") {
      pendingWithdrawalRequests++;
    } else if (w.status === "PAID") {
      completedCashPayoutsCount++;
      completedCashPayoutsPaise += w.paidAmountPaise ?? 0;
    }
  }

  return {
    totalRegisteredCustomers: customers.length,
    totalActiveCustomers,
    recentLogins,
    totalTransactions: txSnap.size,
    pendingTransactions,
    approvedTransactions,
    totalCommissionEarnedPaise,
    pendingWithdrawalRequests,
    completedCashPayoutsCount,
    completedCashPayoutsPaise,
  };
}

export async function generateAdminReport(
  db: admin.firestore.Firestore,
  actor: AdminDoc,
  input: {
    reportType: ReportType;
    customerId?: string | null;
    fromDateMillis?: number | null;
    toDateMillis?: number | null;
  }
): Promise<{
  reportType: ReportType;
  generatedAtMillis: number;
  columns: string[];
  rows: string[][];
  csvContent: string;
}> {
  const reportType = input.reportType;
  if (actor.role !== "MAIN_ADMIN" && !STAFF_PERMITTED_REPORTS.has(reportType)) {
    throw new HttpsError(
      "permission-denied",
      "Staff Admin does not have permission to access this report."
    );
  }

  const now = Date.now();
  const fromMillis =
    input.fromDateMillis ??
    (reportType === "DAILY_TRANSACTIONS"
      ? now - 24 * 60 * 60 * 1000
      : reportType === "WEEKLY_TRANSACTIONS"
      ? now - 7 * 24 * 60 * 60 * 1000
      : reportType === "MONTHLY_TRANSACTIONS"
      ? now - 30 * 24 * 60 * 60 * 1000
      : 0);
  const toMillis = input.toDateMillis ?? now + 24 * 60 * 60 * 1000;
  const filterCustomerId = input.customerId?.trim().toUpperCase() || null;

  let columns: string[] = [];
  let rows: string[][] = [];

  switch (reportType) {
    case "DAILY_TRANSACTIONS":
    case "WEEKLY_TRANSACTIONS":
    case "MONTHLY_TRANSACTIONS":
    case "CUSTOMER_TRANSACTIONS": {
      const snap = await db.collection("transactions").orderBy("transactionDate", "desc").get();
      columns = [
        "Reference No",
        "Date",
        "Customer ID",
        "Customer Name",
        "Amount (INR)",
        "Direct Referrer",
        "Rate (%)",
        "Commission (INR)",
        "Status",
      ];
      rows = snap.docs
        .map((d) => d.data() as SwipeTransactionDoc)
        .filter((t) => {
          const ms = t.transactionDate.toMillis();
          if (ms < fromMillis || ms > toMillis) return false;
          if (filterCustomerId && t.customerId !== filterCustomerId) return false;
          return true;
        })
        .map((t) => [
          t.referenceNumber,
          formatIsoDate(t.transactionDate),
          t.customerId,
          t.customerName,
          paiseToRupees(t.amountPaise).toFixed(2),
          t.referrerCustomerId ? `${t.referrerName} (${t.referrerCustomerId})` : "None",
          String(t.applicableCommissionRatePercent),
          paiseToRupees(t.calculatedCommissionPaise).toFixed(2),
          t.status,
        ]);
      break;
    }

    case "CUSTOMER_COMMISSION": {
      const snap = await db.collection("customers").orderBy("createdAt", "desc").get();
      columns = [
        "Customer ID",
        "Name",
        "Mobile",
        "Rate (%)",
        "Total Earned (INR)",
        "Available Wallet (INR)",
        "Reserved (INR)",
        "Withdrawn (INR)",
      ];
      rows = snap.docs
        .map((d) => d.data() as CustomerDoc)
        .filter((c) => !filterCustomerId || c.customerId === filterCustomerId)
        .map((c) => [
          c.customerId,
          c.name,
          c.mobileNumber,
          String(c.commissionRatePercent),
          paiseToRupees(c.totalCommissionEarnedPaise).toFixed(2),
          paiseToRupees(c.walletAvailablePaise).toFixed(2),
          paiseToRupees(c.walletReservedPaise).toFixed(2),
          paiseToRupees(c.totalWithdrawnPaise).toFixed(2),
        ]);
      break;
    }

    case "REFERRAL_PERFORMANCE": {
      const [custSnap, txSnap] = await Promise.all([
        db.collection("customers").get(),
        db.collection("transactions").where("status", "==", "APPROVED").get(),
      ]);
      const volumeByReferrer = new Map<string, { volumePaise: number; count: number; commPaise: number }>();
      for (const d of txSnap.docs) {
        const t = d.data() as SwipeTransactionDoc;
        if (!t.referrerUid) continue;
        const curr = volumeByReferrer.get(t.referrerUid) ?? { volumePaise: 0, count: 0, commPaise: 0 };
        curr.volumePaise += t.amountPaise;
        curr.count += 1;
        curr.commPaise += t.calculatedCommissionPaise;
        volumeByReferrer.set(t.referrerUid, curr);
      }
      columns = [
        "Customer ID",
        "Name",
        "Referral Code",
        "Direct Referrals",
        "Approved Referral Swipes",
        "Referral Volume (INR)",
        "Commission Earned (INR)",
      ];
      rows = custSnap.docs
        .map((d) => d.data() as CustomerDoc)
        .sort((a, b) => b.referredCount - a.referredCount)
        .map((c) => {
          const stats = volumeByReferrer.get(c.uid) ?? { volumePaise: 0, count: 0, commPaise: 0 };
          return [
            c.customerId,
            c.name,
            c.referralCode,
            String(c.referredCount),
            String(stats.count),
            paiseToRupees(stats.volumePaise).toFixed(2),
            paiseToRupees(stats.commPaise).toFixed(2),
          ];
        });
      break;
    }

    case "PENDING_COMMISSIONS":
    case "COMPLETED_COMMISSIONS": {
      const targetStatus = reportType === "PENDING_COMMISSIONS" ? "PENDING" : "APPROVED";
      const snap = await db
        .collection("transactions")
        .where("status", "==", targetStatus)
        .orderBy("createdAt", "desc")
        .get();
      columns = [
        "Reference No",
        "Date",
        "Customer",
        "Referrer",
        "Amount (INR)",
        "Rate (%)",
        "Commission (INR)",
        "Status",
      ];
      rows = snap.docs
        .map((d) => d.data() as SwipeTransactionDoc)
        .filter((t) => t.referrerUid !== null)
        .map((t) => [
          t.referenceNumber,
          formatIsoDate(t.transactionDate),
          `${t.customerName} (${t.customerId})`,
          `${t.referrerName ?? ""} (${t.referrerCustomerId ?? ""})`,
          paiseToRupees(t.amountPaise).toFixed(2),
          String(t.applicableCommissionRatePercent),
          paiseToRupees(t.calculatedCommissionPaise).toFixed(2),
          t.status,
        ]);
      break;
    }

    case "WITHDRAWAL_REQUESTS": {
      const snap = await db.collection("withdrawals").orderBy("createdAt", "desc").get();
      columns = [
        "Withdrawal ID",
        "Date",
        "Customer ID",
        "Customer Name",
        "Requested (INR)",
        "Paid (INR)",
        "Status",
        "Receipt No",
      ];
      rows = snap.docs
        .map((d) => d.data() as WithdrawalDoc)
        .map((w) => [
          w.withdrawalId,
          formatIsoDate(w.createdAt),
          w.customerId,
          w.customerName,
          paiseToRupees(w.requestedAmountPaise).toFixed(2),
          paiseToRupees(w.paidAmountPaise).toFixed(2),
          w.status,
          w.payoutReceiptNumber ?? "-",
        ]);
      break;
    }

    case "COMPLETED_PAYOUTS": {
      const snap = await db
        .collection("withdrawals")
        .where("status", "==", "PAID")
        .orderBy("createdAt", "desc")
        .get();
      columns = [
        "Receipt No",
        "Paid Date",
        "Customer ID",
        "Customer Name",
        "Requested (INR)",
        "Paid (INR)",
        "Released Unused (INR)",
        "Confirmed By",
      ];
      rows = snap.docs
        .map((d) => d.data() as WithdrawalDoc)
        .map((w) => [
          w.payoutReceiptNumber ?? "",
          formatIsoDate(w.paidAt),
          w.customerId,
          w.customerName,
          paiseToRupees(w.requestedAmountPaise).toFixed(2),
          paiseToRupees(w.paidAmountPaise).toFixed(2),
          paiseToRupees(w.releasedAmountPaise).toFixed(2),
          w.paidByName ?? "",
        ]);
      break;
    }

    case "STAFF_ACTIVITY": {
      const snap = await db.collection("adminAuditLogs").orderBy("createdAt", "desc").limit(500).get();
      columns = ["Timestamp", "Admin/Staff", "Role", "Action", "Target Type", "Target ID"];
      rows = snap.docs.map((d) => {
        const log = d.data() as {
          createdAt: Timestamp;
          actorName: string;
          actorRole: string;
          action: string;
          targetType: string;
          targetId: string;
        };
        return [
          formatIsoDate(log.createdAt),
          log.actorName,
          log.actorRole,
          log.action,
          log.targetType,
          log.targetId,
        ];
      });
      break;
    }

    case "COMMISSION_RATE_CHANGES": {
      const snap = await db
        .collection("commissionRateAuditLogs")
        .orderBy("createdAt", "desc")
        .limit(500)
        .get();
      columns = [
        "Timestamp",
        "Customer ID",
        "Customer Name",
        "Old Rate (%)",
        "New Rate (%)",
        "Changed By",
        "Reason",
      ];
      rows = snap.docs.map((d) => {
        const log = d.data() as {
          createdAt: Timestamp;
          customerId: string;
          customerName: string;
          oldRatePercent: number;
          newRatePercent: number;
          changedByName: string;
          reason?: string | null;
        };
        return [
          formatIsoDate(log.createdAt),
          log.customerId,
          log.customerName,
          String(log.oldRatePercent),
          String(log.newRatePercent),
          log.changedByName,
          log.reason ?? "",
        ];
      });
      break;
    }

    default:
      throw new HttpsError("invalid-argument", `Unsupported report type: ${String(reportType)}`);
  }

  return {
    reportType,
    generatedAtMillis: now,
    columns,
    rows,
    csvContent: toCsv(columns, rows),
  };
}
