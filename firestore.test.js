const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const DRIVER_UID = "driver_uid_1";
const MERCHANT_UID = "merchant_uid_2";
const CEO_UID = "ceo_uid_99";
const CTO_UID = "cto_uid_88";
const CMO_UID = "cmo_uid_77";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validRegistrationPayload(uid, email, accountType, verified = false) {
  const past = new Date(Date.now() - 2000);
  return {
    uid,
    fullName: "Amine Benali",
    email,
    phoneNumber: "+213550123456",
    accountType,
    emailVerified: verified,
    registrationDate: past,
    accountStatus: verified ? "ACTIVE" : "PENDING_VERIFICATION",
    acceptedTermsAt: past,
    acceptedPrivacyAt: past,
    updatedAt: past,
  };
}

async function seedAdmin(uid, email, role, fullName, status = "ACTIVE") {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(uid).set({
      uid,
      email,
      role,
      fullName,
      status,
    });
  });
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write /users, /admins, or admin collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(DRIVER_UID).get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(DRIVER_UID)
      .set(validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER"))
  );
  await assertFails(unauthDb.collection("admins").doc(CEO_UID).get());
  await assertFails(unauthDb.collection("adminActivityLogs").get());
  await assertFails(unauthDb.collection("operations").get());
  await assertFails(unauthDb.collection("commissionRecords").get());
  await assertFails(unauthDb.collection("backups").get());
});

test("User registration succeeds for valid DRIVER, MERCHANT, and CUSTOMER payloads", async () => {
  const driverDb = testEnv
    .authenticatedContext(DRIVER_UID, {
      email: "driver@loadx.dz",
      email_verified: false,
    })
    .firestore();

  await assertSucceeds(
    driverDb
      .collection("users")
      .doc(DRIVER_UID)
      .set(validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER", false))
  );

  const merchantDb = testEnv
    .authenticatedContext(MERCHANT_UID, {
      email: "merchant@loadx.dz",
      email_verified: false,
    })
    .firestore();

  await assertSucceeds(
    merchantDb
      .collection("users")
      .doc(MERCHANT_UID)
      .set(validRegistrationPayload(MERCHANT_UID, "merchant@loadx.dz", "MERCHANT", false))
  );
});

test("Registration rejects admin roles, ghost fields, future timestamps, and verification spoofing", async () => {
  const driverDb = testEnv
    .authenticatedContext(DRIVER_UID, {
      email: "driver@loadx.dz",
      email_verified: false,
    })
    .firestore();

  await assertFails(
    driverDb
      .collection("users")
      .doc(DRIVER_UID)
      .set(validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "CEO", false))
  );

  await assertFails(
    driverDb
      .collection("users")
      .doc(DRIVER_UID)
      .set(validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER", true))
  );

  await assertFails(
    driverDb
      .collection("users")
      .doc(DRIVER_UID)
      .set({
        ...validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER", false),
        isAdmin: true,
      })
  );

  const futurePayload = validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER", false);
  futurePayload.registrationDate = new Date(Date.now() + 60000);
  await assertFails(driverDb.collection("users").doc(DRIVER_UID).set(futurePayload));
});

test("Email verification sync fails while unverified and succeeds once token email_verified is true", async () => {
  const unverifiedCtx = testEnv.authenticatedContext(DRIVER_UID, {
    email: "driver@loadx.dz",
    email_verified: false,
  });
  await assertSucceeds(
    unverifiedCtx
      .firestore()
      .collection("users")
      .doc(DRIVER_UID)
      .set(validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER", false))
  );

  await assertFails(
    unverifiedCtx.firestore().collection("users").doc(DRIVER_UID).update({
      emailVerified: true,
      accountStatus: "ACTIVE",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  const verifiedCtx = testEnv.authenticatedContext(DRIVER_UID, {
    email: "driver@loadx.dz",
    email_verified: true,
  });
  await assertSucceeds(
    verifiedCtx.firestore().collection("users").doc(DRIVER_UID).update({
      emailVerified: true,
      accountStatus: "ACTIVE",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // User cannot change role or ban/restore themselves
  await assertFails(
    verifiedCtx.firestore().collection("users").doc(DRIVER_UID).update({
      accountType: "MERCHANT",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    verifiedCtx.firestore().collection("users").doc(DRIVER_UID).update({
      accountStatus: "BANNED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user PII read/write and unfiltered list queries are blocked for standard users", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(MERCHANT_UID)
      .set(validRegistrationPayload(MERCHANT_UID, "merchant@loadx.dz", "MERCHANT", true));
  });

  const driverDb = testEnv
    .authenticatedContext(DRIVER_UID, {
      email: "driver@loadx.dz",
      email_verified: true,
    })
    .firestore();

  await assertFails(driverDb.collection("users").doc(MERCHANT_UID).get());
  await assertFails(driverDb.collection("users").get());
  await assertSucceeds(driverDb.collection("users").where("uid", "==", DRIVER_UID).get());
  await assertFails(driverDb.collection("vehicles").get());
  await assertFails(driverDb.collection("operations").get());
  await assertFails(driverDb.collection("complaints").get());
  await assertFails(driverDb.collection("supportTickets").get());
  await assertFails(driverDb.collection("adminActivityLogs").get());
});

test("Client cannot create or modify /admins records; CEO, CTO, CMO verified admins can read own record", async () => {
  const userDb = testEnv
    .authenticatedContext(DRIVER_UID, {
      email: "driver@loadx.dz",
      email_verified: true,
    })
    .firestore();

  await assertFails(
    userDb.collection("admins").doc(DRIVER_UID).set({
      uid: DRIVER_UID,
      email: "driver@loadx.dz",
      role: "CEO",
      status: "ACTIVE",
    })
  );

  await seedAdmin(CEO_UID, "ceo@loadx.dz", "CEO", "LOADX CEO");
  await seedAdmin(CTO_UID, "cto@loadx.dz", "CTO", "LOADX CTO");
  await seedAdmin(CMO_UID, "cmo@loadx.dz", "CMO", "LOADX CMO");

  const unverifiedAdminDb = testEnv
    .authenticatedContext(CEO_UID, {
      email: "ceo@loadx.dz",
      email_verified: false,
    })
    .firestore();
  await assertFails(unverifiedAdminDb.collection("admins").doc(CEO_UID).get());

  for (const [uid, email] of [
    [CEO_UID, "ceo@loadx.dz"],
    [CTO_UID, "cto@loadx.dz"],
    [CMO_UID, "cmo@loadx.dz"],
  ]) {
    const adminDb = testEnv
      .authenticatedContext(uid, { email, email_verified: true })
      .firestore();
    await assertSucceeds(adminDb.collection("admins").doc(uid).get());
    await assertFails(adminDb.collection("admins").get());
    await assertFails(adminDb.collection("admins").doc(uid).update({ role: "CTO" }));
  }
});

test("Active verified executive admin can suspend/ban/restore user, notify user, and append immutable audit log", async () => {
  await seedAdmin(CEO_UID, "ceo@loadx.dz", "CEO", "LOADX CEO");
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(DRIVER_UID)
      .set(validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER", true));
  });

  const ceoDb = testEnv
    .authenticatedContext(CEO_UID, {
      email: "ceo@loadx.dz",
      email_verified: true,
    })
    .firestore();
  const past = new Date(Date.now() - 500);

  // Admin can list users
  await assertSucceeds(ceoDb.collection("users").get());

  // Admin suspends user
  await assertSucceeds(
    ceoDb.collection("users").doc(DRIVER_UID).update({
      accountStatus: "SUSPENDED",
      statusReason: "Missing transport documents",
      lastAdminActionBy: CEO_UID,
      updatedAt: past,
    })
  );

  // Admin sends user notification
  await assertSucceeds(
    ceoDb
      .collection("users")
      .doc(DRIVER_UID)
      .collection("notifications")
      .doc("notif_1")
      .set({
        userId: DRIVER_UID,
        title: "Account Suspended",
        message: "Your account was temporarily suspended.",
        category: "ACCOUNT_STATUS",
        reason: "Missing transport documents",
        read: false,
        createdByAdminUid: CEO_UID,
        createdByRole: "CEO",
        createdAt: past,
      })
  );

  // Admin writes immutable activity log
  await assertSucceeds(
    ceoDb.collection("adminActivityLogs").doc("log_1").set({
      adminUid: CEO_UID,
      adminName: "LOADX CEO",
      adminRole: "CEO",
      actionPerformed: "SUSPEND_USER",
      targetCollection: "users",
      targetDocumentId: DRIVER_UID,
      targetLabel: "Amine Benali",
      reason: "Missing transport documents",
      result: "SUCCESS",
      createdAt: past,
    })
  );

  // Admin CANNOT spoof another role in activity log
  await assertFails(
    ceoDb.collection("adminActivityLogs").doc("log_spoof").set({
      adminUid: CEO_UID,
      adminName: "LOADX CEO",
      adminRole: "CTO",
      actionPerformed: "SUSPEND_USER",
      targetCollection: "users",
      targetDocumentId: DRIVER_UID,
      reason: "Spoof role",
      result: "SUCCESS",
      createdAt: past,
    })
  );

  // Admin CANNOT edit or delete existing activity logs
  await assertFails(
    ceoDb.collection("adminActivityLogs").doc("log_1").update({ reason: "Tampered" })
  );
  await assertFails(ceoDb.collection("adminActivityLogs").doc("log_1").delete());

  // Standard user CANNOT create activity logs or notifications
  const driverDb = testEnv
    .authenticatedContext(DRIVER_UID, {
      email: "driver@loadx.dz",
      email_verified: true,
    })
    .firestore();
  await assertFails(
    driverDb.collection("adminActivityLogs").doc("log_user").set({
      adminUid: DRIVER_UID,
      adminName: "Driver",
      adminRole: "CEO",
      actionPerformed: "FAKE",
      targetCollection: "users",
      targetDocumentId: DRIVER_UID,
      reason: "Unauthorized attempt",
      result: "SUCCESS",
      createdAt: past,
    })
  );
});

test("Vehicle change requests, complaints, support tickets, dual-confirmed commissions, and backup jobs follow strict rules", async () => {
  await seedAdmin(CTO_UID, "cto@loadx.dz", "CTO", "LOADX CTO");
  const past = new Date(Date.now() - 1000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("vehicles").doc("veh_1").set({
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      plateNumber: "00123-116-16",
      vehicleType: "Truck 10T",
      brandModel: "Renault K",
      year: 2022,
      capacityKg: 10000,
      imageUrls: ["https://example.com/truck.jpg"],
      status: "APPROVED",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("vehicleChangeRequests").doc("vcr_1").set({
      vehicleId: "veh_1",
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      requestedPlateNumber: "00123-116-16",
      requestedVehicleType: "Truck 15T",
      requestedBrandModel: "Renault C",
      requestedCapacityKg: 15000,
      requestedImageUrls: ["https://example.com/truck_new.jpg"],
      changeSummary: "Upgraded trailer capacity",
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("complaints").doc("comp_1").set({
      reporterUid: MERCHANT_UID,
      reporterName: "Karim Trade",
      reporterRole: "MERCHANT",
      againstUid: DRIVER_UID,
      againstName: "Amine Benali",
      operationId: "op_1",
      subject: "Delayed delivery",
      description: "Shipment arrived 5 hours late.",
      attachmentUrls: [],
      status: "NEW",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("supportTickets").doc("tkt_1").set({
      userUid: MERCHANT_UID,
      userName: "Karim Trade",
      userEmail: "merchant@loadx.dz",
      userRole: "MERCHANT",
      category: "ACCOUNT",
      priority: "HIGH",
      subject: "Invoice download",
      message: "Need monthly commission summary.",
      attachmentUrls: [],
      status: "OPEN",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("commissionRecords").doc("comm_confirmed").set({
      operationId: "op_1",
      payerUid: DRIVER_UID,
      payerName: "Amine Benali",
      payerRole: "DRIVER",
      billingMonth: "2026-12",
      grossCashAmountDzd: 40000,
      commissionRate: 0.15,
      commissionAmountDzd: 6000,
      paymentStatus: "OUTSTANDING",
      confirmedByBothParties: true,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("commissionRecords").doc("comm_unconfirmed").set({
      operationId: "op_2",
      payerUid: DRIVER_UID,
      payerName: "Amine Benali",
      payerRole: "DRIVER",
      billingMonth: "2026-12",
      grossCashAmountDzd: 20000,
      commissionRate: 0.15,
      commissionAmountDzd: 3000,
      paymentStatus: "OUTSTANDING",
      confirmedByBothParties: false,
      createdAt: past,
      updatedAt: past,
    });
  });

  const ctoDb = testEnv
    .authenticatedContext(CTO_UID, { email: "cto@loadx.dz", email_verified: true })
    .firestore();
  const driverDb = testEnv
    .authenticatedContext(DRIVER_UID, { email: "driver@loadx.dz", email_verified: true })
    .firestore();

  // Driver cannot approve own change request
  await assertFails(
    driverDb.collection("vehicleChangeRequests").doc("vcr_1").update({
      status: "APPROVED",
      updatedAt: past,
    })
  );

  // CTO can reject vehicle change request with reason
  await assertSucceeds(
    ctoDb.collection("vehicleChangeRequests").doc("vcr_1").update({
      status: "REJECTED",
      rejectionReason: "Registration card photo is blurry",
      reviewedByUid: CTO_UID,
      reviewedByRole: "CTO",
      reviewedAt: past,
      updatedAt: past,
    })
  );

  // CTO can resolve complaint & reply to support ticket
  await assertSucceeds(
    ctoDb.collection("complaints").doc("comp_1").update({
      status: "RESOLVED",
      adminResponse: "Reviewed trip timeline and issued warning.",
      decisionNote: "Resolved with driver warning",
      handledByUid: CTO_UID,
      handledByRole: "CTO",
      handledAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    ctoDb.collection("supportTickets").doc("tkt_1").update({
      status: "IN_PROGRESS",
      adminReply: "Investigating your commission export.",
      assignedAdminUid: CTO_UID,
      assignedAdminRole: "CTO",
      updatedAt: past,
    })
  );

  // Confirmed commission can be marked COLLECTED; unconfirmed cannot
  await assertSucceeds(
    ctoDb.collection("commissionRecords").doc("comm_confirmed").update({
      paymentStatus: "COLLECTED",
      collectedAt: past,
      recordedByAdminUid: CTO_UID,
      updatedAt: past,
    })
  );
  await assertFails(
    ctoDb.collection("commissionRecords").doc("comm_unconfirmed").update({
      paymentStatus: "COLLECTED",
      collectedAt: past,
      recordedByAdminUid: CTO_UID,
      updatedAt: past,
    })
  );

  // Backup snapshots cannot be created by clients; backup jobs must be PENDING_BACKEND_EXECUTION with 365-day retention
  await assertFails(
    ctoDb.collection("backups").doc("bk_fake").set({
      schedule: "WEEKLY",
      retentionDays: 365,
      status: "COMPLETED",
      createdAt: past,
    })
  );
  await assertSucceeds(
    ctoDb.collection("backupJobs").doc("job_1").set({
      jobType: "CREATE_BACKUP",
      schedule: "WEEKLY",
      retentionDays: 365,
      status: "PENDING_BACKEND_EXECUTION",
      reason: "Scheduled executive backup verification",
      requestedByUid: CTO_UID,
      requestedByRole: "CTO",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(ctoDb.collection("backupJobs").doc("job_1").update({ status: "COMPLETED" }));
});

test("Active verified driver can manage own vehicles and cannot self-approve or cross-modify", async () => {
  const past = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(DRIVER_UID)
      .set(validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER", true));
    await db
      .collection("users")
      .doc(MERCHANT_UID)
      .set(validRegistrationPayload(MERCHANT_UID, "merchant@loadx.dz", "MERCHANT", true));
  });

  const driverDb = testEnv
    .authenticatedContext(DRIVER_UID, { email: "driver@loadx.dz", email_verified: true })
    .firestore();
  const merchantDb = testEnv
    .authenticatedContext(MERCHANT_UID, { email: "merchant@loadx.dz", email_verified: true })
    .firestore();

  // Driver adds a vehicle (must be PENDING)
  await assertSucceeds(
    driverDb.collection("vehicles").doc("drv_veh_1").set({
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      plateNumber: "00456-116-16",
      registrationInfo: "Carte grise Algiers 2023",
      vehicleCategory: "RENAULT_MASTER",
      vehicleType: "Renault Master",
      brandModel: "Renault Master L3H2",
      year: 2023,
      capacityKg: 1800,
      maxCapacityKg: 1800,
      availableCapacityKg: 1800,
      availabilityStatus: "AVAILABLE",
      imageUrls: [],
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Driver CANNOT self-approve
  await assertFails(
    driverDb.collection("vehicles").doc("drv_veh_1").update({
      status: "APPROVED",
      updatedAt: past,
    })
  );

  // Driver CAN update operational availability/capacity while preserving status
  await assertSucceeds(
    driverDb.collection("vehicles").doc("drv_veh_1").update({
      availableCapacityKg: 1200,
      availabilityStatus: "IN_TRIP",
      updatedAt: past,
    })
  );

  // Driver CAN edit specs/images (resets to PENDING)
  await assertSucceeds(
    driverDb.collection("vehicles").doc("drv_veh_1").update({
      brandModel: "Renault Master L3H3",
      status: "PENDING",
      updatedAt: past,
    })
  );

  // Merchant CANNOT create driver vehicle
  await assertFails(
    merchantDb.collection("vehicles").doc("merch_veh_1").set({
      driverUid: MERCHANT_UID,
      plateNumber: "00999-116-16",
      vehicleCategory: "VAN",
      vehicleType: "Van",
      brandModel: "Peugeot Partner",
      capacityKg: 800,
      imageUrls: [],
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Driver CAN delete own vehicle
  await assertSucceeds(driverDb.collection("vehicles").doc("drv_veh_1").delete());
});

test("Driver trip publishing, open cargo queries, single offer rule, commission isolation, and chat security", async () => {
  const past = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(DRIVER_UID)
      .set(validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER", true));
    await db
      .collection("users")
      .doc(MERCHANT_UID)
      .set(validRegistrationPayload(MERCHANT_UID, "merchant@loadx.dz", "MERCHANT", true));
    await db.collection("operations").doc("req_open_1").set({
      type: "TRANSPORT_REQUEST",
      status: "REQUESTED",
      merchantUid: MERCHANT_UID,
      merchantName: "Karim Trade",
      originWilaya: "Oran",
      destinationWilaya: "Algiers",
      cargoDescription: "Packaged food pallets",
      weightKg: 900,
      agreedCashAmountDzd: 28000,
      driverConfirmedCompletion: false,
      counterpartyConfirmedCompletion: false,
      hasProblemReport: false,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("operations").doc("req_private_ship").set({
      type: "SHIPMENT",
      status: "ACTIVE",
      merchantUid: MERCHANT_UID,
      driverUid: "other_driver_99",
      originWilaya: "Setif",
      destinationWilaya: "Annaba",
      agreedCashAmountDzd: 18000,
      driverConfirmedCompletion: false,
      counterpartyConfirmedCompletion: false,
      hasProblemReport: false,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("cargoOffers").doc("req_booking_1").set({
      operationId: "req_open_1",
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      ownerUid: MERCHANT_UID,
      ownerName: "Karim Trade",
      ownerRole: "MERCHANT",
      vehicleId: "veh_1",
      vehicleSummary: "Renault Master",
      originWilaya: "Oran",
      destinationWilaya: "Algiers",
      proposedPriceDzd: 30000,
      offerDirection: "OWNER_BOOKING_REQUEST",
      status: "PENDING",
      isReturnMatch: true,
      createdAt: past,
      updatedAt: past,
    });
  });

  const driverDb = testEnv
    .authenticatedContext(DRIVER_UID, { email: "driver@loadx.dz", email_verified: true })
    .firestore();
  const merchantDb = testEnv
    .authenticatedContext(MERCHANT_UID, { email: "merchant@loadx.dz", email_verified: true })
    .firestore();

  // Driver can publish and cancel own trip
  await assertSucceeds(
    driverDb.collection("operations").doc("trip_1").set({
      type: "PUBLISHED_TRIP",
      status: "PUBLISHED",
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      vehicleId: "veh_1",
      vehicleCategory: "RENAULT_MASTER",
      vehiclePlate: "00456-116-16",
      originWilaya: "Algiers",
      destinationWilaya: "Oran",
      departureDateMillis: Date.now() + 86400000,
      returnDateMillis: Date.now() + 259200000,
      availableCapacityKg: 1500,
      agreedCashAmountDzd: 0,
      driverConfirmedCompletion: false,
      counterpartyConfirmedCompletion: false,
      hasProblemReport: false,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    driverDb.collection("operations").doc("trip_1").update({
      status: "CANCELLED",
      cancellationReason: "Schedule updated",
      updatedAt: past,
    })
  );

  // Merchant CANNOT publish a driver trip
  await assertFails(
    merchantDb.collection("operations").doc("trip_illegal").set({
      type: "PUBLISHED_TRIP",
      status: "PUBLISHED",
      driverUid: MERCHANT_UID,
      originWilaya: "Algiers",
      destinationWilaya: "Oran",
      agreedCashAmountDzd: 0,
      driverConfirmedCompletion: false,
      counterpartyConfirmedCompletion: false,
      hasProblemReport: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Driver CAN query open cargo requests, CANNOT read private shipment of another driver
  await assertSucceeds(
    driverDb
      .collection("operations")
      .where("type", "==", "TRANSPORT_REQUEST")
      .where("status", "==", "REQUESTED")
      .get()
  );
  await assertFails(driverDb.collection("operations").doc("req_private_ship").get());

  // Driver offer ID must match ${operationId}_${driverUid}
  await assertFails(
    driverDb.collection("cargoOffers").doc("arbitrary_id").set({
      operationId: "req_open_1",
      driverUid: DRIVER_UID,
      ownerUid: MERCHANT_UID,
      vehicleId: "veh_1",
      originWilaya: "Oran",
      destinationWilaya: "Algiers",
      proposedPriceDzd: 29000,
      offerDirection: "DRIVER_TO_CARGO",
      status: "PENDING",
      isReturnMatch: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    driverDb.collection("cargoOffers").doc(`req_open_1_${DRIVER_UID}`).set({
      operationId: "req_open_1",
      driverUid: DRIVER_UID,
      ownerUid: MERCHANT_UID,
      vehicleId: "veh_1",
      originWilaya: "Oran",
      destinationWilaya: "Algiers",
      proposedPriceDzd: 29000,
      offerDirection: "DRIVER_TO_CARGO",
      status: "PENDING",
      isReturnMatch: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Driver can accept incoming OWNER_BOOKING_REQUEST and create linked SHIPMENT
  await assertSucceeds(
    driverDb.collection("cargoOffers").doc("req_booking_1").update({
      status: "ACCEPTED",
      updatedAt: past,
    })
  );
  await assertSucceeds(
    driverDb.collection("operations").doc("ship_accepted_1").set({
      type: "SHIPMENT",
      status: "ACCEPTED",
      merchantUid: MERCHANT_UID,
      merchantName: "Karim Trade",
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      vehicleId: "veh_1",
      originWilaya: "Oran",
      destinationWilaya: "Algiers",
      agreedCashAmountDzd: 30000,
      acceptedOfferId: "req_booking_1",
      driverConfirmedCompletion: false,
      counterpartyConfirmedCompletion: false,
      hasProblemReport: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Driver can start shipment and mark driver completion confirmation
  await assertSucceeds(
    driverDb.collection("operations").doc("ship_accepted_1").update({
      status: "ACTIVE",
      updatedAt: past,
    })
  );
  await assertSucceeds(
    driverDb.collection("operations").doc("ship_accepted_1").update({
      status: "COMPLETED",
      driverConfirmedCompletion: true,
      completedAt: past,
      updatedAt: past,
    })
  );

  // Driver CANNOT alter counterparty confirmation or agreed price on shipment
  await assertFails(
    driverDb.collection("operations").doc("ship_accepted_1").update({
      counterpartyConfirmedCompletion: true,
      updatedAt: past,
    })
  );

  // Participant-scoped chat works for driver/merchant and rejects third parties
  await assertSucceeds(
    driverDb.collection("conversations").doc("conv_1").set({
      participantUids: [DRIVER_UID, MERCHANT_UID],
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      ownerUid: MERCHANT_UID,
      ownerName: "Karim Trade",
      operationId: "req_open_1",
      lastMessageText: "Ready for pickup at 08:00",
      lastSenderUid: DRIVER_UID,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    driverDb.collection("conversations").doc("conv_1").collection("messages").doc("msg_1").set({
      senderUid: DRIVER_UID,
      senderName: "Amine Benali",
      text: "Ready for pickup at 08:00",
      createdAt: past,
    })
  );
  const outsiderDb = testEnv
    .authenticatedContext("outsider_uid_5", { email: "outsider@loadx.dz", email_verified: true })
    .firestore();
  await assertFails(outsiderDb.collection("conversations").doc("conv_1").get());
  await assertFails(
    outsiderDb.collection("conversations").doc("conv_1").collection("messages").get()
  );
});

test("Active verified merchant can manage company profile, cargo requests, and search approved drivers without PII exposure", async () => {
  const past = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(MERCHANT_UID)
      .set(validRegistrationPayload(MERCHANT_UID, "merchant@loadx.dz", "MERCHANT", true));
    await db
      .collection("users")
      .doc(DRIVER_UID)
      .set(validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER", true));
    await db.collection("driverProfiles").doc(DRIVER_UID).set({
      driverUid: DRIVER_UID,
      fullName: "Amine Benali",
      availabilityStatus: "AVAILABLE",
      verified: true,
      rating: 4.8,
      ratingsCount: 12,
      completedOperationsCount: 14,
      updatedAt: past,
    });
    await db.collection("vehicles").doc("veh_approved").set({
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      plateNumber: "00456-116-16",
      vehicleCategory: "RENAULT_MASTER",
      vehicleType: "Renault Master",
      brandModel: "Renault Master",
      year: 2023,
      capacityKg: 1800,
      maxCapacityKg: 1800,
      availableCapacityKg: 1800,
      availabilityStatus: "AVAILABLE",
      imageUrls: [],
      status: "APPROVED",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("operations").doc("trip_pub_1").set({
      type: "PUBLISHED_TRIP",
      status: "PUBLISHED",
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      vehicleId: "veh_approved",
      vehicleCategory: "RENAULT_MASTER",
      vehiclePlate: "00456-116-16",
      originWilaya: "Algiers",
      destinationWilaya: "Oran",
      departureDateMillis: Date.now() + 86400000,
      returnDateMillis: Date.now() + 259200000,
      availableCapacityKg: 1800,
      agreedCashAmountDzd: 0,
      driverConfirmedCompletion: false,
      counterpartyConfirmedCompletion: false,
      hasProblemReport: false,
      createdAt: past,
      updatedAt: past,
    });
  });

  const merchantDb = testEnv
    .authenticatedContext(MERCHANT_UID, { email: "merchant@loadx.dz", email_verified: true })
    .firestore();

  // Merchant can update company details and set verification to PENDING, but CANNOT self-verify
  await assertSucceeds(
    merchantDb.collection("users").doc(MERCHANT_UID).update({
      companyName: "Maghreb Distribution SARL",
      businessActivity: "Food Wholesale",
      businessAddress: "Zone Industrielle Rouiba, Algiers",
      companyDocumentUrls: ["https://example.com/rc.pdf"],
      companyVerificationStatus: "PENDING",
      updatedAt: past,
    })
  );
  await assertFails(
    merchantDb.collection("users").doc(MERCHANT_UID).update({
      companyVerificationStatus: "VERIFIED",
      updatedAt: past,
    })
  );

  // Merchant can discover non-PII driverProfiles, APPROVED vehicles, and PUBLISHED_TRIPs, but NEVER private driver /users/{uid}
  await assertSucceeds(merchantDb.collection("driverProfiles").get());
  await assertSucceeds(merchantDb.collection("vehicles").where("status", "==", "APPROVED").get());
  await assertSucceeds(
    merchantDb
      .collection("operations")
      .where("type", "==", "PUBLISHED_TRIP")
      .where("status", "in", ["PUBLISHED", "ACTIVE"])
      .get()
  );
  await assertFails(merchantDb.collection("users").doc(DRIVER_UID).get());

  // Merchant can create, edit, cancel, and delete own TRANSPORT_REQUEST
  await assertSucceeds(
    merchantDb.collection("operations").doc("merch_req_1").set({
      type: "TRANSPORT_REQUEST",
      status: "REQUESTED",
      merchantUid: MERCHANT_UID,
      merchantName: "Maghreb Distribution SARL",
      cargoTitle: "Packaged Olive Oil",
      cargoDescription: "200 cartons of olive oil",
      cargoCategory: "FOOD_BEVERAGE",
      originWilaya: "Oran",
      originCity: "Es Senia",
      pickupAddress: "Warehouse 4, Es Senia",
      destinationWilaya: "Algiers",
      destinationCity: "Rouiba",
      deliveryAddress: "Zone Industrielle Rouiba",
      weightKg: 1200,
      cargoLengthCm: 200,
      cargoWidthCm: 120,
      cargoHeightCm: 110,
      packageCount: 200,
      requiredVehicleCategory: "RENAULT_MASTER",
      preferredDateMillis: Date.now() + 86400000,
      deliveryDeadlineMillis: Date.now() + 172800000,
      agreedCashAmountDzd: 32000,
      specialInstructions: "Keep upright and dry",
      notes: "Keep upright and dry",
      cargoImageUrls: [],
      driverConfirmedCompletion: false,
      counterpartyConfirmedCompletion: false,
      commissionStatus: "NOT_APPLICABLE",
      hasProblemReport: false,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    merchantDb.collection("operations").doc("merch_req_1").update({
      agreedCashAmountDzd: 34000,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    merchantDb.collection("operations").doc("merch_req_1").update({
      status: "CANCELLED",
      cancellationReason: "Order rescheduled",
      updatedAt: past,
    })
  );
  await assertSucceeds(merchantDb.collection("operations").doc("merch_req_1").delete());
});

test("Merchant atomic offer acceptance blocks competing offers, supports dual completion, and restricts reviews to confirmed completed shipments", async () => {
  const past = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(MERCHANT_UID)
      .set(validRegistrationPayload(MERCHANT_UID, "merchant@loadx.dz", "MERCHANT", true));
    await db
      .collection("users")
      .doc(DRIVER_UID)
      .set(validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER", true));
    await db.collection("operations").doc("cargo_1").set({
      type: "TRANSPORT_REQUEST",
      status: "REQUESTED",
      merchantUid: MERCHANT_UID,
      merchantName: "Maghreb Distribution SARL",
      cargoTitle: "Electronics Pallets",
      cargoDescription: "12 pallets",
      originWilaya: "Oran",
      destinationWilaya: "Algiers",
      weightKg: 1000,
      agreedCashAmountDzd: 30000,
      driverConfirmedCompletion: false,
      counterpartyConfirmedCompletion: false,
      hasProblemReport: false,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("cargoOffers").doc(`cargo_1_${DRIVER_UID}`).set({
      operationId: "cargo_1",
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      ownerUid: MERCHANT_UID,
      ownerName: "Maghreb Distribution SARL",
      ownerRole: "MERCHANT",
      vehicleId: "veh_approved",
      vehicleSummary: "Renault Master",
      originWilaya: "Oran",
      destinationWilaya: "Algiers",
      proposedPriceDzd: 29000,
      offerDirection: "DRIVER_TO_CARGO",
      status: "PENDING",
      isReturnMatch: true,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("cargoOffers").doc("cargo_1_driver_uid_2").set({
      operationId: "cargo_1",
      driverUid: "driver_uid_2",
      driverName: "Second Driver",
      ownerUid: MERCHANT_UID,
      ownerName: "Maghreb Distribution SARL",
      ownerRole: "MERCHANT",
      vehicleId: "veh_2",
      vehicleSummary: "Van",
      originWilaya: "Oran",
      destinationWilaya: "Algiers",
      proposedPriceDzd: 31000,
      offerDirection: "DRIVER_TO_CARGO",
      status: "PENDING",
      isReturnMatch: false,
      createdAt: past,
      updatedAt: past,
    });
  });

  const merchantDb = testEnv
    .authenticatedContext(MERCHANT_UID, { email: "merchant@loadx.dz", email_verified: true })
    .firestore();
  const driverDb = testEnv
    .authenticatedContext(DRIVER_UID, { email: "driver@loadx.dz", email_verified: true })
    .firestore();

  // Merchant atomically accepts first offer via transaction
  await assertSucceeds(
    merchantDb.runTransaction(async (tx) => {
      const cargoRef = merchantDb.collection("operations").doc("cargo_1");
      const offerRef = merchantDb.collection("cargoOffers").doc(`cargo_1_${DRIVER_UID}`);
      const shipRef = merchantDb.collection("operations").doc("ship_from_offer_1");
      await tx.get(cargoRef);
      await tx.get(offerRef);
      tx.update(offerRef, { status: "ACCEPTED", updatedAt: past });
      tx.update(cargoRef, {
        status: "ACCEPTED",
        acceptedOfferId: `cargo_1_${DRIVER_UID}`,
        driverUid: DRIVER_UID,
        driverName: "Amine Benali",
        vehicleId: "veh_approved",
        agreedCashAmountDzd: 29000,
        updatedAt: past,
      });
      tx.set(shipRef, {
        type: "SHIPMENT",
        status: "ACCEPTED",
        merchantUid: MERCHANT_UID,
        merchantName: "Maghreb Distribution SARL",
        driverUid: DRIVER_UID,
        driverName: "Amine Benali",
        vehicleId: "veh_approved",
        originWilaya: "Oran",
        destinationWilaya: "Algiers",
        agreedCashAmountDzd: 29000,
        acceptedOfferId: `cargo_1_${DRIVER_UID}`,
        driverConfirmedCompletion: false,
        counterpartyConfirmedCompletion: false,
        commissionStatus: "NOT_APPLICABLE",
        hasProblemReport: false,
        createdAt: past,
        updatedAt: past,
      });
    })
  );

  // Competing offer CANNOT be accepted after cargo_1 is already ACCEPTED
  await assertFails(
    merchantDb.collection("cargoOffers").doc("cargo_1_driver_uid_2").update({
      status: "ACCEPTED",
      updatedAt: past,
    })
  );

  // Driver advances shipment to ACTIVE and driver-confirmed COMPLETED
  await assertSucceeds(
    driverDb.collection("operations").doc("ship_from_offer_1").update({
      status: "ACTIVE",
      updatedAt: past,
    })
  );
  await assertSucceeds(
    driverDb.collection("operations").doc("ship_from_offer_1").update({
      status: "COMPLETED",
      driverConfirmedCompletion: true,
      completedAt: past,
      updatedAt: past,
    })
  );

  // Review CANNOT be created before merchant also confirms completion
  await assertFails(
    merchantDb.collection("reviews").doc(`ship_from_offer_1_${MERCHANT_UID}`).set({
      operationId: "ship_from_offer_1",
      targetUid: DRIVER_UID,
      authorUid: MERCHANT_UID,
      authorName: "Maghreb Distribution SARL",
      authorRole: "MERCHANT",
      rating: 5,
      comment: "Fast return trip",
      createdAt: past,
    })
  );

  // Merchant confirms completion -> now both parties confirmed
  await assertSucceeds(
    merchantDb.collection("operations").doc("ship_from_offer_1").update({
      counterpartyConfirmedCompletion: true,
      updatedAt: past,
    })
  );

  // Merchant CANNOT fabricate commissionRecords
  await assertFails(
    merchantDb.collection("commissionRecords").doc("comm_fake").set({
      operationId: "ship_from_offer_1",
      payerUid: MERCHANT_UID,
      payerRole: "MERCHANT",
      billingMonth: "2026-12",
      grossCashAmountDzd: 29000,
      commissionRate: 0.1,
      commissionAmountDzd: 2900,
      paymentStatus: "COLLECTED",
      confirmedByBothParties: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Now review creation succeeds!
  await assertSucceeds(
    merchantDb.collection("reviews").doc(`ship_from_offer_1_${MERCHANT_UID}`).set({
      operationId: "ship_from_offer_1",
      targetUid: DRIVER_UID,
      authorUid: MERCHANT_UID,
      authorName: "Maghreb Distribution SARL",
      authorRole: "MERCHANT",
      rating: 5,
      comment: "Punctual delivery and safe handling.",
      createdAt: past,
    })
  );
});

const CUSTOMER_UID = "customer_uid_6";
const OTHER_CUSTOMER_UID = "customer_uid_other_7";

test("Active verified customer can manage profile, personal transportation requests, and search approved drivers without PII leaks", async () => {
  const past = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(CUSTOMER_UID)
      .set(validRegistrationPayload(CUSTOMER_UID, "customer@loadx.dz", "CUSTOMER", true));
    await db
      .collection("users")
      .doc(OTHER_CUSTOMER_UID)
      .set(validRegistrationPayload(OTHER_CUSTOMER_UID, "other_cust@loadx.dz", "CUSTOMER", true));
    await db
      .collection("users")
      .doc(DRIVER_UID)
      .set(validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER", true));
    await db.collection("driverProfiles").doc(DRIVER_UID).set({
      driverUid: DRIVER_UID,
      fullName: "Amine Benali",
      availabilityStatus: "AVAILABLE",
      verified: true,
      rating: 4.9,
      ratingsCount: 8,
      completedOperationsCount: 11,
      updatedAt: past,
    });
    await db.collection("vehicles").doc("veh_cust_approved").set({
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      plateNumber: "00789-116-16",
      vehicleCategory: "VAN",
      vehicleType: "Utility Van",
      brandModel: "Peugeot Partner",
      year: 2023,
      capacityKg: 850,
      maxCapacityKg: 850,
      availableCapacityKg: 850,
      availabilityStatus: "AVAILABLE",
      imageUrls: ["https://example.com/van.jpg"],
      status: "APPROVED",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("operations").doc("trip_cust_pub").set({
      type: "PUBLISHED_TRIP",
      status: "PUBLISHED",
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      vehicleId: "veh_cust_approved",
      vehicleCategory: "VAN",
      vehiclePlate: "00789-116-16",
      originWilaya: "Algiers",
      destinationWilaya: "Blida",
      departureDateMillis: Date.now() + 86400000,
      returnDateMillis: Date.now() + 172800000,
      availableCapacityKg: 850,
      agreedCashAmountDzd: 0,
      driverConfirmedCompletion: false,
      counterpartyConfirmedCompletion: false,
      hasProblemReport: false,
      createdAt: past,
      updatedAt: past,
    });
  });

  const customerDb = testEnv
    .authenticatedContext(CUSTOMER_UID, { email: "customer@loadx.dz", email_verified: true })
    .firestore();
  const otherCustomerDb = testEnv
    .authenticatedContext(OTHER_CUSTOMER_UID, { email: "other_cust@loadx.dz", email_verified: true })
    .firestore();

  // Customer can update own fullName, phoneNumber, and photoUrl without tampering role/email
  await assertSucceeds(
    customerDb.collection("users").doc(CUSTOMER_UID).update({
      fullName: "Nabil Cherif",
      phoneNumber: "+213551223344",
      photoUrl: "https://example.com/customer.jpg",
      updatedAt: past,
    })
  );
  await assertFails(
    customerDb.collection("users").doc(CUSTOMER_UID).update({
      accountType: "MERCHANT",
      updatedAt: past,
    })
  );

  // Customer can read non-PII driver discovery data, NEVER driver private /users/{uid}
  await assertSucceeds(customerDb.collection("driverProfiles").get());
  await assertSucceeds(customerDb.collection("vehicles").where("status", "==", "APPROVED").get());
  await assertSucceeds(
    customerDb
      .collection("operations")
      .where("type", "==", "PUBLISHED_TRIP")
      .where("status", "in", ["PUBLISHED", "ACTIVE"])
      .get()
  );
  await assertFails(customerDb.collection("users").doc(DRIVER_UID).get());

  // Customer can create, edit, cancel, and delete own personal TRANSPORT_REQUEST
  await assertSucceeds(
    customerDb.collection("operations").doc("cust_req_1").set({
      type: "TRANSPORT_REQUEST",
      status: "REQUESTED",
      customerUid: CUSTOMER_UID,
      customerName: "Nabil Cherif",
      cargoTitle: "Home Washing Machine & Fridge",
      cargoDescription: "Moving two appliances safely",
      cargoCategory: "FURNITURE",
      originWilaya: "Blida",
      originCity: "Boufarik",
      pickupAddress: "Cite 120 Logements, Boufarik",
      destinationWilaya: "Algiers",
      destinationCity: "Hydra",
      deliveryAddress: "Rue Yahia Mazouni, Hydra",
      weightKg: 140,
      cargoLengthCm: 150,
      cargoWidthCm: 80,
      cargoHeightCm: 180,
      packageCount: 2,
      requiredVehicleCategory: "VAN",
      preferredDateMillis: Date.now() + 86400000,
      deliveryDeadlineMillis: Date.now() + 172800000,
      agreedCashAmountDzd: 6500,
      specialInstructions: "Need straps and upright carry",
      notes: "Need straps and upright carry",
      cargoImageUrls: ["https://example.com/pkg.jpg"],
      driverConfirmedCompletion: false,
      counterpartyConfirmedCompletion: false,
      commissionStatus: "NOT_APPLICABLE",
      hasProblemReport: false,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    customerDb.collection("operations").doc("cust_req_1").update({
      agreedCashAmountDzd: 7000,
      updatedAt: past,
    })
  );
  // Another customer CANNOT modify or delete cust_req_1
  await assertFails(
    otherCustomerDb.collection("operations").doc("cust_req_1").update({
      agreedCashAmountDzd: 1000,
      updatedAt: past,
    })
  );
  await assertFails(otherCustomerDb.collection("operations").doc("cust_req_1").delete());

  await assertSucceeds(
    customerDb.collection("operations").doc("cust_req_1").update({
      status: "CANCELLED",
      cancellationReason: "Schedule postponed",
      updatedAt: past,
    })
  );
  await assertSucceeds(customerDb.collection("operations").doc("cust_req_1").delete());
});

test("Customer atomic offer acceptance blocks competing offers, supports dual completion, and restricts reviews to verified completed deliveries", async () => {
  const past = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(CUSTOMER_UID)
      .set(validRegistrationPayload(CUSTOMER_UID, "customer@loadx.dz", "CUSTOMER", true));
    await db
      .collection("users")
      .doc(DRIVER_UID)
      .set(validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER", true));
    await db.collection("operations").doc("cust_cargo_1").set({
      type: "TRANSPORT_REQUEST",
      status: "REQUESTED",
      customerUid: CUSTOMER_UID,
      customerName: "Nabil Cherif",
      cargoTitle: "Sofa Set Delivery",
      cargoDescription: "3-seat sofa + armchair",
      originWilaya: "Blida",
      destinationWilaya: "Algiers",
      weightKg: 110,
      agreedCashAmountDzd: 6000,
      driverConfirmedCompletion: false,
      counterpartyConfirmedCompletion: false,
      hasProblemReport: false,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("cargoOffers").doc(`cust_cargo_1_${DRIVER_UID}`).set({
      operationId: "cust_cargo_1",
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      ownerUid: CUSTOMER_UID,
      ownerName: "Nabil Cherif",
      ownerRole: "CUSTOMER",
      vehicleId: "veh_cust_approved",
      vehicleSummary: "Peugeot Partner",
      originWilaya: "Blida",
      destinationWilaya: "Algiers",
      proposedPriceDzd: 5500,
      offerDirection: "DRIVER_TO_CARGO",
      status: "PENDING",
      isReturnMatch: true,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("cargoOffers").doc("cust_cargo_1_driver_uid_2").set({
      operationId: "cust_cargo_1",
      driverUid: "driver_uid_2",
      driverName: "Second Driver",
      ownerUid: CUSTOMER_UID,
      ownerName: "Nabil Cherif",
      ownerRole: "CUSTOMER",
      vehicleId: "veh_2",
      vehicleSummary: "Van",
      originWilaya: "Blida",
      destinationWilaya: "Algiers",
      proposedPriceDzd: 6500,
      offerDirection: "DRIVER_TO_CARGO",
      status: "PENDING",
      isReturnMatch: false,
      createdAt: past,
      updatedAt: past,
    });
  });

  const customerDb = testEnv
    .authenticatedContext(CUSTOMER_UID, { email: "customer@loadx.dz", email_verified: true })
    .firestore();
  const driverDb = testEnv
    .authenticatedContext(DRIVER_UID, { email: "driver@loadx.dz", email_verified: true })
    .firestore();

  // Customer atomically accepts first offer via transaction
  await assertSucceeds(
    customerDb.runTransaction(async (tx) => {
      const cargoRef = customerDb.collection("operations").doc("cust_cargo_1");
      const offerRef = customerDb.collection("cargoOffers").doc(`cust_cargo_1_${DRIVER_UID}`);
      const shipRef = customerDb.collection("operations").doc("cust_ship_1");
      await tx.get(cargoRef);
      await tx.get(offerRef);
      tx.update(offerRef, { status: "ACCEPTED", updatedAt: past });
      tx.update(cargoRef, {
        status: "ACCEPTED",
        acceptedOfferId: `cust_cargo_1_${DRIVER_UID}`,
        driverUid: DRIVER_UID,
        driverName: "Amine Benali",
        vehicleId: "veh_cust_approved",
        agreedCashAmountDzd: 5500,
        updatedAt: past,
      });
      tx.set(shipRef, {
        type: "SHIPMENT",
        status: "ACCEPTED",
        customerUid: CUSTOMER_UID,
        customerName: "Nabil Cherif",
        driverUid: DRIVER_UID,
        driverName: "Amine Benali",
        vehicleId: "veh_cust_approved",
        originWilaya: "Blida",
        destinationWilaya: "Algiers",
        agreedCashAmountDzd: 5500,
        acceptedOfferId: `cust_cargo_1_${DRIVER_UID}`,
        driverConfirmedCompletion: false,
        counterpartyConfirmedCompletion: false,
        commissionStatus: "NOT_APPLICABLE",
        hasProblemReport: false,
        createdAt: past,
        updatedAt: past,
      });
    })
  );

  // Competing offer CANNOT be accepted after cust_cargo_1 is ACCEPTED
  await assertFails(
    customerDb.collection("cargoOffers").doc("cust_cargo_1_driver_uid_2").update({
      status: "ACCEPTED",
      updatedAt: past,
    })
  );

  // Driver advances shipment to ACTIVE and marks driverConfirmedCompletion
  await assertSucceeds(
    driverDb.collection("operations").doc("cust_ship_1").update({
      status: "ACTIVE",
      updatedAt: past,
    })
  );
  await assertSucceeds(
    driverDb.collection("operations").doc("cust_ship_1").update({
      status: "COMPLETED",
      driverConfirmedCompletion: true,
      completedAt: past,
      updatedAt: past,
    })
  );

  // Review CANNOT be created before customer confirms completion
  await assertFails(
    customerDb.collection("reviews").doc(`cust_ship_1_${CUSTOMER_UID}`).set({
      operationId: "cust_ship_1",
      targetUid: DRIVER_UID,
      authorUid: CUSTOMER_UID,
      authorName: "Nabil Cherif",
      authorRole: "CUSTOMER",
      rating: 5,
      comment: "Great service",
      createdAt: past,
    })
  );

  // Customer confirms completion
  await assertSucceeds(
    customerDb.collection("operations").doc("cust_ship_1").update({
      counterpartyConfirmedCompletion: true,
      updatedAt: past,
    })
  );

  // Customer review succeeds after dual confirmation
  await assertSucceeds(
    customerDb.collection("reviews").doc(`cust_ship_1_${CUSTOMER_UID}`).set({
      operationId: "cust_ship_1",
      targetUid: DRIVER_UID,
      authorUid: CUSTOMER_UID,
      authorName: "Nabil Cherif",
      authorRole: "CUSTOMER",
      rating: 5,
      comment: "Very careful with furniture and arrived on time.",
      createdAt: past,
    })
  );
});

test("Phase 7 coordinates, route metrics, and driver foreground location sharing enforce ownership and valid bounds", async () => {
  const past = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(DRIVER_UID)
      .set(validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER", true));
    await db
      .collection("users")
      .doc(MERCHANT_UID)
      .set(validRegistrationPayload(MERCHANT_UID, "merchant@loadx.dz", "MERCHANT", true));
    await db.collection("driverProfiles").doc(DRIVER_UID).set({
      driverUid: DRIVER_UID,
      fullName: "Amine Benali",
      availabilityStatus: "AVAILABLE",
      verified: true,
      rating: 4.8,
      ratingsCount: 4,
      completedOperationsCount: 5,
      updatedAt: past,
    });
  });

  const driverDb = testEnv
    .authenticatedContext(DRIVER_UID, { email: "driver@loadx.dz", email_verified: true })
    .firestore();
  const merchantDb = testEnv
    .authenticatedContext(MERCHANT_UID, { email: "merchant@loadx.dz", email_verified: true })
    .firestore();

  // Driver CAN share valid foreground coordinates in Algiers
  await assertSucceeds(
    driverDb.collection("driverProfiles").doc(DRIVER_UID).update({
      currentLatitude: 36.7764,
      currentLongitude: 3.0586,
      currentLocationLabel: "16 - Algiers",
      locationSharingEnabled: true,
      locationUpdatedAt: past,
      updatedAt: past,
    })
  );

  // Out-of-range latitude/longitude MUST fail
  await assertFails(
    driverDb.collection("driverProfiles").doc(DRIVER_UID).update({
      currentLatitude: 120.5,
      currentLongitude: 3.0586,
      locationSharingEnabled: true,
      locationUpdatedAt: past,
      updatedAt: past,
    })
  );

  // Merchant CANNOT overwrite another driver's location
  await assertFails(
    merchantDb.collection("driverProfiles").doc(DRIVER_UID).update({
      currentLatitude: 35.6911,
      currentLongitude: -0.6417,
      locationSharingEnabled: true,
      updatedAt: past,
    })
  );

  // Driver CAN publish trip with verified coordinates and driving route distance/duration
  await assertSucceeds(
    driverDb.collection("operations").doc("trip_p7_1").set({
      type: "PUBLISHED_TRIP",
      status: "PUBLISHED",
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      vehicleId: "veh_1",
      vehicleCategory: "RENAULT_MASTER",
      vehiclePlate: "00456-116-16",
      originWilaya: "Algiers",
      originCity: "Rouiba",
      pickupAddress: "Rouiba Industrial Park",
      pickupLatitude: 36.7381,
      pickupLongitude: 3.2804,
      destinationWilaya: "Oran",
      destinationCity: "Es Senia",
      deliveryAddress: "Es Senia Logistics Hub",
      destinationLatitude: 35.6478,
      destinationLongitude: -0.6240,
      estimatedDistanceKm: 421.6,
      estimatedDurationMinutes: 274,
      encodedPolyline: "u`r_Fe`wR??",
      departureDateMillis: Date.now() + 86400000,
      availableCapacityKg: 1500,
      agreedCashAmountDzd: 0,
      driverConfirmedCompletion: false,
      counterpartyConfirmedCompletion: false,
      hasProblemReport: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Negative distance or invalid coordinates MUST fail
  await assertFails(
    merchantDb.collection("operations").doc("cargo_p7_invalid").set({
      type: "TRANSPORT_REQUEST",
      status: "REQUESTED",
      merchantUid: MERCHANT_UID,
      merchantName: "Maghreb Distribution SARL",
      originWilaya: "Algiers",
      destinationWilaya: "Setif",
      pickupLatitude: 36.7764,
      pickupLongitude: 3.0586,
      destinationLatitude: 36.1911,
      destinationLongitude: 5.4137,
      estimatedDistanceKm: -50,
      agreedCashAmountDzd: 25000,
      driverConfirmedCompletion: false,
      counterpartyConfirmedCompletion: false,
      hasProblemReport: false,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Phase 8 savedMatches isolation and atomic driver direct opportunity acceptance enforce vehicle, capacity, and price guards", async () => {
  const past = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(DRIVER_UID)
      .set(validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER", true));
    await db
      .collection("users")
      .doc(MERCHANT_UID)
      .set(validRegistrationPayload(MERCHANT_UID, "merchant@loadx.dz", "MERCHANT", true));
    await db.collection("vehicles").doc("veh_ok_p8").set({
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      plateNumber: "00456-116-16",
      vehicleCategory: "RENAULT_MASTER",
      vehicleType: "Renault Master",
      brandModel: "Renault Master 2023",
      year: 2023,
      capacityKg: 2000,
      maxCapacityKg: 2000,
      availableCapacityKg: 2000,
      availabilityStatus: "AVAILABLE",
      imageUrls: ["https://storage.googleapis.com/loadx/veh.jpg"],
      status: "APPROVED",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("vehicles").doc("veh_small_p8").set({
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      plateNumber: "00789-116-16",
      vehicleCategory: "VAN",
      vehicleType: "Van",
      brandModel: "Kangoo Van",
      year: 2022,
      capacityKg: 600,
      maxCapacityKg: 600,
      availableCapacityKg: 600,
      availabilityStatus: "AVAILABLE",
      imageUrls: ["https://storage.googleapis.com/loadx/van.jpg"],
      status: "APPROVED",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("operations").doc("cargo_p8_1").set({
      type: "TRANSPORT_REQUEST",
      status: "REQUESTED",
      merchantUid: MERCHANT_UID,
      merchantName: "Maghreb Distribution SARL",
      originWilaya: "Constantine",
      destinationWilaya: "Algiers",
      cargoTitle: "Medical Supplies",
      cargoCategory: "PHARMACEUTICAL",
      weightKg: 1400,
      requiredVehicleCategory: "RENAULT_MASTER",
      agreedCashAmountDzd: 34000,
      driverConfirmedCompletion: false,
      counterpartyConfirmedCompletion: false,
      hasProblemReport: false,
      createdAt: past,
      updatedAt: past,
    });
  });

  const driverDb = testEnv
    .authenticatedContext(DRIVER_UID, { email: "driver@loadx.dz", email_verified: true })
    .firestore();
  const merchantDb = testEnv
    .authenticatedContext(MERCHANT_UID, { email: "merchant@loadx.dz", email_verified: true })
    .firestore();

  // Driver can save and delete own smart match bookmark
  await assertSucceeds(
    driverDb.collection("users").doc(DRIVER_UID).collection("savedMatches").doc("cargo_p8_1").set({
      operationId: "cargo_p8_1",
      driverUid: DRIVER_UID,
      cargoTitle: "Medical Supplies",
      originWilaya: "Constantine",
      destinationWilaya: "Algiers",
      matchScore: 96,
      routeType: "EXACT_RETURN",
      agreedCashAmountDzd: 34000,
      weightKg: 1400,
      savedAt: past,
    })
  );

  // Merchant CANNOT read or write driver's savedMatches or user profile PII
  await assertFails(
    merchantDb.collection("users").doc(DRIVER_UID).collection("savedMatches").doc("cargo_p8_1").get()
  );
  await assertFails(merchantDb.collection("users").doc(DRIVER_UID).get());

  // Driver CANNOT directly accept with insufficient capacity vehicle
  await assertFails(
    driverDb.collection("cargoOffers").doc(`cargo_p8_1_${DRIVER_UID}`).set({
      operationId: "cargo_p8_1",
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      ownerUid: MERCHANT_UID,
      ownerName: "Maghreb Distribution SARL",
      ownerRole: "MERCHANT",
      vehicleId: "veh_small_p8",
      vehicleSummary: "Kangoo Van",
      originWilaya: "Constantine",
      destinationWilaya: "Algiers",
      cargoDescription: "Medical Supplies",
      proposedPriceDzd: 34000,
      offerDirection: "DRIVER_TO_CARGO",
      status: "ACCEPTED",
      isReturnMatch: true,
      message: "Direct accept",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Driver CANNOT directly accept while altering agreedCashAmountDzd
  await assertFails(
    driverDb.collection("cargoOffers").doc(`cargo_p8_1_${DRIVER_UID}`).set({
      operationId: "cargo_p8_1",
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      ownerUid: MERCHANT_UID,
      ownerName: "Maghreb Distribution SARL",
      ownerRole: "MERCHANT",
      vehicleId: "veh_ok_p8",
      vehicleSummary: "Renault Master 2023",
      originWilaya: "Constantine",
      destinationWilaya: "Algiers",
      cargoDescription: "Medical Supplies",
      proposedPriceDzd: 55000,
      offerDirection: "DRIVER_TO_CARGO",
      status: "ACCEPTED",
      isReturnMatch: true,
      message: "Price tamper",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Atomic batch accept with eligible vehicle and exact price SUCCEEDS
  await assertSucceeds(
    driverDb.runTransaction(async (tx) => {
      const cargoRef = driverDb.collection("operations").doc("cargo_p8_1");
      const offerRef = driverDb.collection("cargoOffers").doc(`cargo_p8_1_${DRIVER_UID}`);
      const shipRef = driverDb.collection("operations").doc("ship_p8_1");
      const vehRef = driverDb.collection("vehicles").doc("veh_ok_p8");

      tx.set(offerRef, {
        operationId: "cargo_p8_1",
        driverUid: DRIVER_UID,
        driverName: "Amine Benali",
        ownerUid: MERCHANT_UID,
        ownerName: "Maghreb Distribution SARL",
        ownerRole: "MERCHANT",
        vehicleId: "veh_ok_p8",
        vehicleSummary: "Renault Master 2023 (00456-116-16)",
        originWilaya: "Constantine",
        destinationWilaya: "Algiers",
        cargoDescription: "Medical Supplies",
        proposedPriceDzd: 34000,
        offerDirection: "DRIVER_TO_CARGO",
        status: "ACCEPTED",
        isReturnMatch: true,
        message: "Accepted via Smart Match",
        createdAt: past,
        updatedAt: past,
      });
      tx.update(cargoRef, {
        status: "ACCEPTED",
        acceptedOfferId: `cargo_p8_1_${DRIVER_UID}`,
        driverUid: DRIVER_UID,
        driverName: "Amine Benali",
        vehicleId: "veh_ok_p8",
        updatedAt: past,
      });
      tx.set(shipRef, {
        type: "SHIPMENT",
        status: "ACCEPTED",
        merchantUid: MERCHANT_UID,
        merchantName: "Maghreb Distribution SARL",
        driverUid: DRIVER_UID,
        driverName: "Amine Benali",
        vehicleId: "veh_ok_p8",
        originWilaya: "Constantine",
        destinationWilaya: "Algiers",
        cargoTitle: "Medical Supplies",
        cargoCategory: "PHARMACEUTICAL",
        weightKg: 1400,
        agreedCashAmountDzd: 34000,
        acceptedOfferId: `cargo_p8_1_${DRIVER_UID}`,
        driverConfirmedCompletion: false,
        counterpartyConfirmedCompletion: false,
        commissionStatus: "NOT_APPLICABLE",
        hasProblemReport: false,
        createdAt: past,
        updatedAt: past,
      });
      tx.update(vehRef, {
        availableCapacityKg: 600,
        updatedAt: past,
      });
    })
  );

  // Clean up saved match succeeds for owner
  await assertSucceeds(
    driverDb.collection("users").doc(DRIVER_UID).collection("savedMatches").doc("cargo_p8_1").delete()
  );
});

test("Phase 9 real-time messaging enforces participant isolation, unread counters, read receipts, archive toggles, and message immutability", async () => {
  const past = new Date(Date.now() - 2000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(DRIVER_UID)
      .set(validRegistrationPayload(DRIVER_UID, "driver@loadx.dz", "DRIVER", true));
    await db
      .collection("users")
      .doc(MERCHANT_UID)
      .set(validRegistrationPayload(MERCHANT_UID, "merchant@loadx.dz", "MERCHANT", true));
    await db
      .collection("users")
      .doc(CUSTOMER_UID)
      .set(validRegistrationPayload(CUSTOMER_UID, "customer@loadx.dz", "CUSTOMER", true));
  });

  const driverDb = testEnv
    .authenticatedContext(DRIVER_UID, { email: "driver@loadx.dz", email_verified: true })
    .firestore();
  const merchantDb = testEnv
    .authenticatedContext(MERCHANT_UID, { email: "merchant@loadx.dz", email_verified: true })
    .firestore();
  const customerDb = testEnv
    .authenticatedContext(CUSTOMER_UID, { email: "customer@loadx.dz", email_verified: true })
    .firestore();
  const outsiderDb = testEnv
    .authenticatedContext("outsider_p9", { email: "outsider_p9@loadx.dz", email_verified: true })
    .firestore();

  const convMerchantId = `${DRIVER_UID}_${MERCHANT_UID}_cargo_p9`;
  const convCustomerId = `${DRIVER_UID}_${CUSTOMER_UID}`;

  // 1. Conversation creation fails if creator initializes non-zero unread counts
  await assertFails(
    merchantDb.collection("conversations").doc(convMerchantId).set({
      participantUids: [DRIVER_UID, MERCHANT_UID],
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      ownerUid: MERCHANT_UID,
      ownerName: "Karim Trade",
      ownerRole: "MERCHANT",
      operationId: "cargo_p9",
      routeSummary: "Algiers -> Oran",
      contextType: "CARGO_REQUEST",
      contextTitle: "Palletized Freight",
      status: "OPEN",
      lastMessageText: "",
      lastMessageId: "",
      lastSenderUid: MERCHANT_UID,
      unreadCounts: { [DRIVER_UID]: 5, [MERCHANT_UID]: 0 },
      participantLastReadAt: {},
      lastMessageAt: null,
      createdAt: past,
      updatedAt: past,
    })
  );

  // 2. Merchant and Driver can create deterministic Driver-Merchant and Driver-Customer conversations
  await assertSucceeds(
    merchantDb.collection("conversations").doc(convMerchantId).set({
      participantUids: [DRIVER_UID, MERCHANT_UID],
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      ownerUid: MERCHANT_UID,
      ownerName: "Karim Trade",
      ownerRole: "MERCHANT",
      operationId: "cargo_p9",
      routeSummary: "Algiers -> Oran",
      contextType: "CARGO_REQUEST",
      contextTitle: "Palletized Freight",
      status: "OPEN",
      lastMessageText: "",
      lastMessageId: "",
      lastSenderUid: MERCHANT_UID,
      unreadCounts: { [DRIVER_UID]: 0, [MERCHANT_UID]: 0 },
      participantLastReadAt: {},
      lastMessageAt: null,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    customerDb.collection("conversations").doc(convCustomerId).set({
      participantUids: [DRIVER_UID, CUSTOMER_UID],
      driverUid: DRIVER_UID,
      driverName: "Amine Benali",
      ownerUid: CUSTOMER_UID,
      ownerName: "Nabil Cherif",
      ownerRole: "CUSTOMER",
      operationId: "",
      routeSummary: "",
      contextType: "GENERAL",
      contextTitle: "",
      status: "OPEN",
      lastMessageText: "",
      lastMessageId: "",
      lastSenderUid: CUSTOMER_UID,
      unreadCounts: { [DRIVER_UID]: 0, [CUSTOMER_UID]: 0 },
      participantLastReadAt: {},
      lastMessageAt: null,
      createdAt: past,
      updatedAt: past,
    })
  );

  // 3. Two non-driver users or self-conversations MUST fail
  await assertFails(
    customerDb.collection("conversations").doc(`${MERCHANT_UID}_${CUSTOMER_UID}`).set({
      participantUids: [MERCHANT_UID, CUSTOMER_UID],
      driverUid: MERCHANT_UID,
      driverName: "Karim Trade",
      ownerUid: CUSTOMER_UID,
      ownerName: "Nabil Cherif",
      ownerRole: "CUSTOMER",
      operationId: "",
      status: "OPEN",
      lastMessageText: "",
      lastSenderUid: CUSTOMER_UID,
      unreadCounts: { [MERCHANT_UID]: 0, [CUSTOMER_UID]: 0 },
      createdAt: past,
      updatedAt: past,
    })
  );

  // 4. Merchant sends a real-time message & atomically increments Driver unread count (+1)
  await assertSucceeds(
    merchantDb.runTransaction(async (tx) => {
      const convRef = merchantDb.collection("conversations").doc(convMerchantId);
      const msgRef = convRef.collection("messages").doc("msg_m1");
      await tx.get(convRef);
      tx.set(msgRef, {
        senderUid: MERCHANT_UID,
        senderName: "Karim Trade",
        text: "Salam, can you load at 09:00 tomorrow?",
        clientMessageId: "msg_m1",
        status: "SENT",
        readBy: [MERCHANT_UID],
        createdAt: past,
      });
      tx.update(convRef, {
        lastMessageText: "Salam, can you load at 09:00 tomorrow?",
        lastMessageId: "msg_m1",
        lastSenderUid: MERCHANT_UID,
        lastMessageAt: past,
        updatedAt: past,
        status: "OPEN",
        [`unreadCounts.${MERCHANT_UID}`]: 0,
        [`unreadCounts.${DRIVER_UID}`]: 1,
        [`participantLastReadAt.${MERCHANT_UID}`]: past,
      });
    })
  );

  // 5. Sender CANNOT pre-mark message status as READ or send > 1000 characters
  await assertFails(
    merchantDb.collection("conversations").doc(convMerchantId).collection("messages").doc("msg_fake_read").set({
      senderUid: MERCHANT_UID,
      senderName: "Karim Trade",
      text: "Spoofed read state",
      clientMessageId: "msg_fake_read",
      status: "READ",
      readBy: [MERCHANT_UID, DRIVER_UID],
      createdAt: past,
    })
  );
  await assertFails(
    merchantDb.collection("conversations").doc(convMerchantId).collection("messages").doc("msg_too_long").set({
      senderUid: MERCHANT_UID,
      senderName: "Karim Trade",
      text: "x".repeat(1001),
      clientMessageId: "msg_too_long",
      status: "SENT",
      readBy: [MERCHANT_UID],
      createdAt: past,
    })
  );

  // 6. Outsider & uninvolved participant CANNOT read or write to conversation or messages
  await assertFails(customerDb.collection("conversations").doc(convMerchantId).get());
  await assertFails(customerDb.collection("conversations").doc(convMerchantId).collection("messages").get());
  await assertFails(outsiderDb.collection("conversations").doc(convCustomerId).get());
  await assertFails(
    customerDb.collection("conversations").doc(convMerchantId).collection("messages").doc("msg_unauth").set({
      senderUid: CUSTOMER_UID,
      senderName: "Nabil Cherif",
      text: "Intruder message",
      createdAt: past,
    })
  );

  // 7. Driver marks conversation & partner message as READ, clearing ONLY own unread count
  await assertSucceeds(
    driverDb.collection("conversations").doc(convMerchantId).update({
      [`unreadCounts.${DRIVER_UID}`]: 0,
      [`participantLastReadAt.${DRIVER_UID}`]: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    driverDb.collection("conversations").doc(convMerchantId).collection("messages").doc("msg_m1").update({
      readBy: [MERCHANT_UID, DRIVER_UID],
      status: "READ",
    })
  );

  // 8. Sender CANNOT mark own message as READ, CANNOT edit sent message text, and NO ONE can delete messages/conversations
  await assertFails(
    merchantDb.collection("conversations").doc(convMerchantId).collection("messages").doc("msg_m1").update({
      readBy: [MERCHANT_UID, DRIVER_UID],
      status: "READ",
    })
  );
  await assertFails(
    merchantDb.collection("conversations").doc(convMerchantId).collection("messages").doc("msg_m1").update({
      text: "Altered text",
    })
  );
  await assertFails(
    merchantDb.collection("conversations").doc(convMerchantId).collection("messages").doc("msg_m1").delete()
  );
  await assertFails(driverDb.collection("conversations").doc(convMerchantId).delete());

  // 9. Driver CANNOT alter Merchant's unread count directly when clearing own read status
  await assertFails(
    driverDb.collection("conversations").doc(convMerchantId).update({
      [`unreadCounts.${DRIVER_UID}`]: 0,
      [`unreadCounts.${MERCHANT_UID}`]: 9,
      [`participantLastReadAt.${DRIVER_UID}`]: past,
      updatedAt: past,
    })
  );

  // 10. Participant CAN archive and reopen the conversation
  await assertSucceeds(
    driverDb.collection("conversations").doc(convMerchantId).update({
      status: "ARCHIVED",
      updatedAt: past,
    })
  );
  await assertSucceeds(
    merchantDb.collection("conversations").doc(convMerchantId).update({
      status: "OPEN",
      updatedAt: past,
    })
  );
});




