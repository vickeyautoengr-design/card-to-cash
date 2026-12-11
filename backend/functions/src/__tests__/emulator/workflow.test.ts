import * as admin from "firebase-admin";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
  RulesTestEnvironment,
} from "@firebase/rules-unit-testing";
import * as fs from "fs";
import * as path from "path";
import { bootstrapFirstMainAdmin, createOrUpdateAdminAccount } from "../../services/authService";
import {
  adminRegisterCustomer,
  getReferredCustomersForCaller,
  recordCustomerOrAdminLogin,
  registerSelfCustomer,
  updateCustomerCommissionRate,
  updateCustomerProfile,
  updateCustomerReferralByAdmin,
} from "../../services/customerService";
import {
  approveSwipeTransaction,
  createSwipeTransaction,
  rejectSwipeTransaction,
} from "../../services/transactionService";
import {
  cancelCashWithdrawal,
  confirmCashPayout,
  requestCashWithdrawal,
  reviewCashWithdrawal,
} from "../../services/withdrawalService";
import { generateAdminReport, getAdminDashboardSummary } from "../../services/reportService";
import { CustomerDoc } from "../../types";

/**
 * Full end-to-end integration test against Firebase Firestore + Auth Emulators.
 * Tests:
 * 1. Main Admin bootstrap + Staff Admin creation + permission enforcement
 * 2. Customer registration (self & admin), unique ID & referral code, anti-self-referral
 * 3. Single-level direct referral chain (A -> B -> C): C's swipe credits ONLY B, never A
 * 4. Individual commission rates + rate change applies only to future transactions
 * 5. Transaction duplicate ref rejection, approval & rejection, no card credential storage
 * 6. Commission wallet ledger + partial & full withdrawals + payout receipt + unused reserve release + reject/cancel release
 * 7. Firestore Security Rules preventing direct client writes and cross-customer data leaks
 */
describe("Card-to-Cash End-to-End Emulator Integration", () => {
  let testEnv: RulesTestEnvironment;
  let db: admin.firestore.Firestore;
  let authApp: admin.auth.Auth;

  const projectId = "card-to-cash-test";

  beforeAll(async () => {
    process.env.FIRESTORE_EMULATOR_HOST = process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8080";
    process.env.FIREBASE_AUTH_EMULATOR_HOST = process.env.FIREBASE_AUTH_EMULATOR_HOST || "127.0.0.1:9099";

    if (!admin.apps.length) {
      admin.initializeApp({ projectId });
    }
    db = admin.firestore();
    authApp = admin.auth();

    const rulesPath = path.resolve(__dirname, "../../../../firestore.rules");
    testEnv = await initializeTestEnvironment({
      projectId,
      firestore: {
        rules: fs.readFileSync(rulesPath, "utf8"),
        host: "127.0.0.1",
        port: 8080,
      },
    });
  });

  afterAll(async () => {
    await testEnv.cleanup();
  });

  beforeEach(async () => {
    await testEnv.clearFirestore();
  });

  test("executes complete referral, rate, transaction, withdrawal, payout, and security workflow", async () => {
    // 1. Bootstrap Main Admin & create Staff Admin
    const mainUser = await authApp.createUser({ phoneNumber: "+919000000001", displayName: "Owner" });
    const mainAdmin = await bootstrapFirstMainAdmin(
      db,
      authApp,
      { uid: mainUser.uid, phoneNumber: "+919000000001" },
      "Owner Main"
    );
    expect(mainAdmin.role).toBe("MAIN_ADMIN");

    // Second bootstrap attempt must fail
    await expect(
      bootstrapFirstMainAdmin(db, authApp, { uid: "other", phoneNumber: "+919000000099" }, "Attacker")
    ).rejects.toThrow();

    const staffAdmin = await createOrUpdateAdminAccount(db, authApp, mainAdmin, {
      name: "Staff One",
      mobileNumber: "+919000000002",
      role: "STAFF_ADMIN",
      active: true,
    });
    expect(staffAdmin.role).toBe("STAFF_ADMIN");

    // Staff cannot create another admin
    await expect(
      createOrUpdateAdminAccount(db, authApp, staffAdmin, {
        name: "Rogue Admin",
        mobileNumber: "+919000000003",
        role: "MAIN_ADMIN",
        active: true,
      })
    ).rejects.toThrow();

    // 2. Register Customer A (0.1%), B (0.2%, referred by A), C (0.5%, referred by B)
    const userA = await authApp.createUser({ phoneNumber: "+919876500001" });
    const custA = await registerSelfCustomer(
      db,
      { uid: userA.uid, phoneNumber: "+919876500001" },
      { name: "Customer A", address: "Chennai" }
    );
    expect(custA.customerId).toBe("CTC100001");
    expect(custA.commissionRatePercent).toBe(0.1);

    // Self-referral check via adminRegisterCustomer or updateCustomerReferral
    const custB = await adminRegisterCustomer(db, authApp, mainAdmin, {
      name: "Customer B",
      mobileNumber: "9876500002",
      referralCode: custA.referralCode,
      commissionRatePercent: 0.2,
    });
    expect(custB.customerId).toBe("CTC100002");
    expect(custB.referredByUid).toBe(custA.uid);
    expect(custB.commissionRatePercent).toBe(0.2);

    // Staff Admin cannot set custom commission rate
    await expect(
      adminRegisterCustomer(db, authApp, staffAdmin, {
        name: "Customer Fail",
        mobileNumber: "9876500099",
        commissionRatePercent: 0.9,
      })
    ).rejects.toThrow();

    // Staff Admin registers Customer C with default rate, then Main Admin updates rate to 0.5%
    const custC = await adminRegisterCustomer(db, authApp, staffAdmin, {
      name: "Customer C",
      mobileNumber: "9876500003",
      referralCode: custB.referralCode,
    });
    expect(custC.referredByUid).toBe(custB.uid);

    await updateCustomerCommissionRate(db, mainAdmin, {
      customerUid: custC.uid,
      newRatePercent: 0.5,
      reason: "VIP tier",
    });

    // Staff cannot change commission rates
    await expect(
      updateCustomerCommissionRate(db, staffAdmin, {
        customerUid: custA.uid,
        newRatePercent: 1.0,
      })
    ).rejects.toThrow();

    // 3. Single-level referral transaction: Customer C swipes ₹1,00,000
    // Only Customer B (direct referrer, rate 0.2%) earns ₹200. Customer A earns ₹0!
    const tx1 = await createSwipeTransaction(db, staffAdmin, {
      customerUid: custC.uid,
      referenceNumber: "SWP-1001",
      transactionDateMillis: Date.now(),
      amountPaise: 10_000_000, // ₹1,00,000
    });
    expect(tx1.status).toBe("PENDING");
    expect(tx1.referrerUid).toBe(custB.uid);
    expect(tx1.applicableCommissionRatePercent).toBe(0.2);
    expect(tx1.calculatedCommissionPaise).toBe(20_000); // ₹200

    // Duplicate reference number rejected
    await expect(
      createSwipeTransaction(db, staffAdmin, {
        customerUid: custC.uid,
        referenceNumber: "swp-1001",
        transactionDateMillis: Date.now(),
        amountPaise: 500_000,
      })
    ).rejects.toThrow();

    // Card number rejected in reference
    await expect(
      createSwipeTransaction(db, staffAdmin, {
        customerUid: custC.uid,
        referenceNumber: "4111222233334444",
        transactionDateMillis: Date.now(),
        amountPaise: 500_000,
      })
    ).rejects.toThrow();

    // Staff Admin cannot approve transactions
    await expect(
      approveSwipeTransaction(db, staffAdmin, { transactionId: tx1.transactionId })
    ).rejects.toThrow();

    // Main Admin approves tx1
    const approvedTx1 = await approveSwipeTransaction(db, mainAdmin, {
      transactionId: tx1.transactionId,
    });
    expect(approvedTx1.status).toBe("APPROVED");
    expect(approvedTx1.commissionCredited).toBe(true);

    // Duplicate approval prevented
    await expect(
      approveSwipeTransaction(db, mainAdmin, { transactionId: tx1.transactionId })
    ).rejects.toThrow();

    // Verify B got ₹200 and A got ₹0
    const bAfterTx1 = (await db.collection("customers").doc(custB.uid).get()).data() as CustomerDoc;
    const aAfterTx1 = (await db.collection("customers").doc(custA.uid).get()).data() as CustomerDoc;
    expect(bAfterTx1.walletAvailablePaise).toBe(20_000);
    expect(aAfterTx1.walletAvailablePaise).toBe(0);

    // 4. Rate change on B (0.2% -> 0.5%) applies ONLY to future transactions; tx1 retains 0.2%
    await updateCustomerCommissionRate(db, mainAdmin, {
      customerUid: custB.uid,
      newRatePercent: 0.5,
      reason: "Top referrer upgrade",
    });

    const tx1Persisted = (await db.collection("transactions").doc(tx1.transactionId).get()).data();
    expect(tx1Persisted?.applicableCommissionRatePercent).toBe(0.2);
    expect(tx1Persisted?.calculatedCommissionPaise).toBe(20_000);

    // Rejected transaction generates NO commission
    const tx2 = await createSwipeTransaction(db, staffAdmin, {
      customerUid: custC.uid,
      referenceNumber: "SWP-1002",
      transactionDateMillis: Date.now(),
      amountPaise: 10_000_000,
    });
    const rejectedTx2 = await rejectSwipeTransaction(db, mainAdmin, {
      transactionId: tx2.transactionId,
      reason: "Invalid receipt",
    });
    expect(rejectedTx2.status).toBe("REJECTED");
    expect(rejectedTx2.calculatedCommissionPaise).toBe(0);

    // New approved transaction uses B's new 0.5% rate -> ₹1,00,000 * 0.5% = ₹500
    // Plus another ₹1,80,000 * 1? Let's do ₹4,60,000 * 0.5% = ₹2,300 so B has ₹2,500 total!
    const tx3 = await createSwipeTransaction(db, staffAdmin, {
      customerUid: custC.uid,
      referenceNumber: "SWP-1003",
      transactionDateMillis: Date.now(),
      amountPaise: 46_000_000, // ₹4,60,000
    });
    await approveSwipeTransaction(db, mainAdmin, { transactionId: tx3.transactionId });

    const bAfterTx3 = (await db.collection("customers").doc(custB.uid).get()).data() as CustomerDoc;
    expect(bAfterTx3.walletAvailablePaise).toBe(250_000); // ₹2,500.00!

    // 5. Cash Withdrawal: Prompt Example (Available ₹2,500 -> Request ₹1,000 -> Pay ₹1,000 -> Remaining ₹1,500)
    // First test < ₹100 rejected
    await expect(
      requestCashWithdrawal(db, { uid: custB.uid, phoneNumber: custB.mobileNumber }, { amountPaise: 9_900 })
    ).rejects.toThrow();

    const w1 = await requestCashWithdrawal(
      db,
      { uid: custB.uid, phoneNumber: custB.mobileNumber },
      { amountPaise: 100_000 } // ₹1,000
    );
    const bReserved = (await db.collection("customers").doc(custB.uid).get()).data() as CustomerDoc;
    expect(bReserved.walletAvailablePaise).toBe(150_000);
    expect(bReserved.walletReservedPaise).toBe(100_000);

    // Staff cannot approve withdrawal
    await expect(
      reviewCashWithdrawal(db, staffAdmin, { withdrawalId: w1.withdrawalId, decision: "APPROVE" })
    ).rejects.toThrow();

    await reviewCashWithdrawal(db, mainAdmin, {
      withdrawalId: w1.withdrawalId,
      decision: "APPROVE",
    });

    // Staff cannot confirm payout
    await expect(
      confirmCashPayout(db, staffAdmin, {
        withdrawalId: w1.withdrawalId,
        actualPaidAmountPaise: 100_000,
      })
    ).rejects.toThrow();

    const paidW1 = await confirmCashPayout(db, mainAdmin, {
      withdrawalId: w1.withdrawalId,
      actualPaidAmountPaise: 100_000,
    });
    expect(paidW1.status).toBe("PAID");
    expect(paidW1.payoutReceiptNumber).toMatch(/^PAY-\d{8}-\d{4}$/);

    // Duplicate payout prevented
    await expect(
      confirmCashPayout(db, mainAdmin, {
        withdrawalId: w1.withdrawalId,
        actualPaidAmountPaise: 100_000,
      })
    ).rejects.toThrow();

    const bAfterPay1 = (await db.collection("customers").doc(custB.uid).get()).data() as CustomerDoc;
    expect(bAfterPay1.walletAvailablePaise).toBe(150_000); // ₹1,500 remaining!
    expect(bAfterPay1.walletReservedPaise).toBe(0);
    expect(bAfterPay1.totalWithdrawnPaise).toBe(100_000);

    // Partial payout release test: request ₹500, pay ₹300 -> ₹200 unused released back!
    const w2 = await requestCashWithdrawal(
      db,
      { uid: custB.uid, phoneNumber: custB.mobileNumber },
      { amountPaise: 50_000 }
    );
    await reviewCashWithdrawal(db, mainAdmin, { withdrawalId: w2.withdrawalId, decision: "APPROVE" });
    const paidW2 = await confirmCashPayout(db, mainAdmin, {
      withdrawalId: w2.withdrawalId,
      actualPaidAmountPaise: 30_000,
    });
    expect(paidW2.releasedAmountPaise).toBe(20_000);

    const bAfterPay2 = (await db.collection("customers").doc(custB.uid).get()).data() as CustomerDoc;
    expect(bAfterPay2.walletAvailablePaise).toBe(120_000); // ₹1,500 - ₹300 = ₹1,200!
    expect(bAfterPay2.walletReservedPaise).toBe(0);

    // Cancel & Reject release test:
    const w3 = await requestCashWithdrawal(
      db,
      { uid: custB.uid, phoneNumber: custB.mobileNumber },
      { amountPaise: 20_000 }
    );
    await cancelCashWithdrawal(db, { uid: custB.uid, phoneNumber: custB.mobileNumber }, { withdrawalId: w3.withdrawalId });
    const bAfterCancel = (await db.collection("customers").doc(custB.uid).get()).data() as CustomerDoc;
    expect(bAfterCancel.walletAvailablePaise).toBe(120_000);

    const w4 = await requestCashWithdrawal(
      db,
      { uid: custB.uid, phoneNumber: custB.mobileNumber },
      { amountPaise: 20_000 }
    );
    await reviewCashWithdrawal(db, mainAdmin, { withdrawalId: w4.withdrawalId, decision: "REJECT" });
    const bAfterReject = (await db.collection("customers").doc(custB.uid).get()).data() as CustomerDoc;
    expect(bAfterReject.walletAvailablePaise).toBe(120_000);
    expect(bAfterReject.walletReservedPaise).toBe(0);

    // 6. Reports & Dashboard Summary + Staff Report Permission Check
    const summary = await getAdminDashboardSummary(db);
    expect(summary.totalRegisteredCustomers).toBe(3);
    expect(summary.approvedTransactions).toBe(2);
    expect(summary.completedCashPayoutsCount).toBe(2);
    expect(summary.completedCashPayoutsPaise).toBe(130_000);

    const rateReport = await generateAdminReport(db, mainAdmin, {
      reportType: "COMMISSION_RATE_CHANGES",
    });
    expect(rateReport.rows.length).toBe(2);

    // Staff cannot view COMMISSION_RATE_CHANGES or STAFF_ACTIVITY
    await expect(
      generateAdminReport(db, staffAdmin, { reportType: "COMMISSION_RATE_CHANGES" })
    ).rejects.toThrow();
    await expect(
      generateAdminReport(db, staffAdmin, { reportType: "STAFF_ACTIVITY" })
    ).rejects.toThrow();

    // Staff CAN view permitted transaction reports
    const dailyReport = await generateAdminReport(db, staffAdmin, {
      reportType: "DAILY_TRANSACTIONS",
    });
    expect(dailyReport.rows.length).toBeGreaterThanOrEqual(2);

    // 6b. Customer login recording, profile update, direct referrals list, and referral guardrails
    const loginRes = await recordCustomerOrAdminLogin(
      db,
      { uid: custA.uid, phoneNumber: custA.mobileNumber },
      "CUSTOMER"
    );
    expect(loginRes.recorded).toBe(true);

    const updatedProfile = await updateCustomerProfile(
      db,
      { uid: custA.uid, phoneNumber: custA.mobileNumber },
      { name: "Customer A Updated", address: "Madurai" }
    );
    expect(updatedProfile.name).toBe("Customer A Updated");

    const referralsOfA = await getReferredCustomersForCaller(db, {
      uid: custA.uid,
      phoneNumber: custA.mobileNumber,
    });
    expect(referralsOfA.length).toBe(1);
    expect(referralsOfA[0].customerId).toBe(custB.customerId);

    // Self-referral & duplicate referral prevented; Staff cannot modify referral
    await expect(
      updateCustomerReferralByAdmin(db, mainAdmin, {
        customerUid: custA.uid,
        newReferralCode: custA.referralCode,
      })
    ).rejects.toThrow();
    await expect(
      updateCustomerReferralByAdmin(db, mainAdmin, {
        customerUid: custB.uid,
        newReferralCode: custA.referralCode,
      })
    ).rejects.toThrow();
    await expect(
      updateCustomerReferralByAdmin(db, staffAdmin, {
        customerUid: custC.uid,
        newReferralCode: custA.referralCode,
      })
    ).rejects.toThrow();

    // 7. Firestore Security Rules verification:
    // Customer A cannot read Customer B's doc or write directly to wallet/customers
    const ctxA = testEnv.authenticatedContext(custA.uid, { phone_number: custA.mobileNumber });
    const dbA = ctxA.firestore();
    await assertSucceeds(dbA.collection("customers").doc(custA.uid).get());
    await assertFails(dbA.collection("customers").doc(custB.uid).get());
    await assertFails(
      dbA.collection("customers").doc(custA.uid).update({ walletAvailablePaise: 9999999 })
    );
  });
});
