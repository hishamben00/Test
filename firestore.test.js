const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_001";
const ADMIN_EMAIL = "hicham.bennouna@usmba.ac.ma";
const DISPATCHER_UID = "disp_002";
const PENDING_UID = "pending_003";
const ACTIVE_UID = "active_004";
const OTHER_UID = "other_005";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

function makeUserPayload(uid, overrides = {}) {
  const now = pastTime();
  return {
    userId: uid,
    firstName: "Karim",
    lastName: "El Idrissi",
    email: `${uid}@civilprotection.ma`,
    phoneNumber: "+212600112233",
    phoneVerified: true,
    role: "PERSONNEL",
    status: "PENDING_APPROVAL",
    termsVersion: "MA-2026.1",
    termsAcceptedAt: now,
    membershipUnitIds: [],
    subscriptionUnitIds: [],
    mandatoryUnitIds: [],
    currentDutyUnitId: "",
    availabilityStatus: "AVAILABLE",
    canMultiUnit: false,
    canTargetUsers: false,
    canModifyAlerts: false,
    canCancelAlerts: false,
    directoryViewerUids: [],
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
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

test("Unauthenticated callers are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("alerts").get());
  await assertFails(unauthDb.collection("units").get());
  await assertFails(unauthDb.collection("auditLogs").get());
});

test("Self-registration enforces PENDING_APPROVAL and PERSONNEL role; blocks privilege escalation", async () => {
  const pendingDb = testEnv.authenticatedContext(PENDING_UID).firestore();
  await assertSucceeds(
    pendingDb.collection("users").doc(PENDING_UID).set(makeUserPayload(PENDING_UID))
  );

  // Cannot self-assign ADMIN or ACTIVE
  await assertFails(
    pendingDb.collection("users").doc(PENDING_UID).update({
      role: "ADMIN",
      status: "ACTIVE",
      updatedAt: pastTime(500),
    })
  );

  // Cannot create another user's profile as ACTIVE ADMIN
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  await assertFails(
    otherDb.collection("users").doc(OTHER_UID).set(
      makeUserPayload(OTHER_UID, { role: "SUPER_ADMIN", status: "ACTIVE" })
    )
  );
});

test("Bootstrapped Admin email requires verified email; spoofed unverified email is rejected", async () => {
  const spoofedDb = testEnv
    .authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();
  await assertFails(
    spoofedDb.collection("users").doc("spoof_uid").set(
      makeUserPayload("spoof_uid", { email: ADMIN_EMAIL, role: "SUPER_ADMIN", status: "ACTIVE" })
    )
  );

  const realAdminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  await assertSucceeds(
    realAdminDb.collection("users").doc(ADMIN_UID).set(
      makeUserPayload(ADMIN_UID, { email: ADMIN_EMAIL, role: "SUPER_ADMIN", status: "ACTIVE" })
    )
  );
  await assertSucceeds(
    realAdminDb.collection("admins").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      email: ADMIN_EMAIL,
      grantedBy: ADMIN_UID,
      createdAt: pastTime(),
    })
  );
});

test("PII Isolation: pending/active personnel cannot list or read other users' profiles", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ACTIVE_UID).set(
      makeUserPayload(ACTIVE_UID, { status: "ACTIVE", directoryViewerUids: [ADMIN_UID] })
    );
    await db.collection("users").doc(OTHER_UID).set(
      makeUserPayload(OTHER_UID, { status: "ACTIVE", directoryViewerUids: [ADMIN_UID] })
    );
  });

  const activeDb = testEnv.authenticatedContext(ACTIVE_UID).firestore();
  await assertSucceeds(activeDb.collection("users").doc(ACTIVE_UID).get());
  await assertSucceeds(activeDb.collection("users").where("userId", "==", ACTIVE_UID).get());
  await assertFails(activeDb.collection("users").doc(OTHER_UID).get());
  await assertFails(activeDb.collection("users").get());
});

test("Pending account cannot read units or operational alerts", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(PENDING_UID).set(makeUserPayload(PENDING_UID, { status: "PENDING_APPROVAL" }));
    await db.collection("units").doc("unit_ccf").set({
      name: "CCF",
      code: "CCF",
      group: "FIRE_RESPONSE",
      sortOrder: 1,
      active: true,
      archived: false,
      colorHex: "#D32F2F",
      soundId: "snd_fire",
      mandatory: false,
      authorizedUids: [ACTIVE_UID, ADMIN_UID],
      createdByUid: ADMIN_UID,
      createdAt: pastTime(),
      updatedAt: pastTime(),
    });
  });

  const pendingDb = testEnv.authenticatedContext(PENDING_UID).firestore();
  await assertFails(pendingDb.collection("units").doc("unit_ccf").get());
  await assertFails(pendingDb.collection("units").get());
  await assertFails(pendingDb.collection("alerts").get());
  const emptySnap = await assertSucceeds(
    pendingDb.collection("units").where("authorizedUids", "array-contains", PENDING_UID).get()
  );
  if (!emptySnap.empty) {
    throw new Error("Pending account must never see any unit documents");
  }
});

test("Dispatcher alert lifecycle, optimistic lock, independent Ack vs StopSound, and immutable events", async () => {
  const now = pastTime();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(DISPATCHER_UID).set(
      makeUserPayload(DISPATCHER_UID, {
        role: "DISPATCHER",
        status: "ACTIVE",
        canMultiUnit: true,
        canModifyAlerts: true,
        canCancelAlerts: true,
      })
    );
    await db.collection("users").doc(ACTIVE_UID).set(
      makeUserPayload(ACTIVE_UID, { role: "PERSONNEL", status: "ACTIVE" })
    );
  });

  const dispDb = testEnv.authenticatedContext(DISPATCHER_UID).firestore();
  const alertRef = dispDb.collection("alerts").doc("alert_101");

  await assertSucceeds(
    alertRef.set({
      messageType: "ALERTE",
      testMode: false,
      primaryUnitId: "unit_ccf",
      primaryUnitName: "CCF",
      primaryUnitColorHex: "#D32F2F",
      soundId: "snd_fire",
      targetUnitIds: ["unit_ccf"],
      targetedUserIds: [ACTIVE_UID],
      authorizedUids: [ACTIVE_UID, DISPATCHER_UID],
      locationAddress: "Avenue Mohammed V, Fes",
      locationLandmarks: "Near central roundabout",
      accessInstructions: "Enter via main gate",
      latitude: 34.0331,
      longitude: -5.0003,
      mapLink: "https://maps.google.com/?q=34.0331,-5.0003",
      additionalInstructions: "Smoke visible on 3rd floor",
      createdByUid: DISPATCHER_UID,
      createdByName: "Disp Samira",
      lastModifiedByUid: DISPATCHER_UID,
      lastModifiedByName: "Disp Samira",
      version: 1,
      audioStatus: "NONE",
      audioDurationMs: 0,
      transcriptAutoGenerated: false,
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Create recipient & event
  await assertSucceeds(
    alertRef.collection("recipients").doc(ACTIVE_UID).set({
      alertId: "alert_101",
      userId: ACTIVE_UID,
      userName: "Karim El Idrissi",
      unitName: "CCF",
      targeted: true,
      sent: true,
      deliveryStatus: "PENDING",
      acknowledged: false,
      soundStopped: false,
      viewerUids: [ACTIVE_UID, DISPATCHER_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    alertRef.collection("events").doc("evt_1").set({
      alertId: "alert_101",
      eventType: "ALERTE",
      actorUid: DISPATCHER_UID,
      actorName: "Disp Samira",
      summary: "Alert dispatched to CCF",
      authorizedUids: [ACTIVE_UID, DISPATCHER_UID],
      createdAt: now,
    })
  );

  // Active recipient stops sound first without acknowledging, then acknowledges
  const activeDb = testEnv.authenticatedContext(ACTIVE_UID).firestore();
  await assertSucceeds(
    activeDb.collection("alerts").where("authorizedUids", "array-contains", ACTIVE_UID).get()
  );
  await assertSucceeds(
    activeDb.collection("alerts").doc("alert_101").collection("recipients").doc(ACTIVE_UID).update({
      soundStopped: true,
      soundStoppedAt: pastTime(500),
      deliveryStatus: "DELIVERED",
      updatedAt: pastTime(500),
    })
  );
  await assertSucceeds(
    activeDb.collection("alerts").doc("alert_101").collection("recipients").doc(ACTIVE_UID).update({
      acknowledged: true,
      acknowledgedAt: pastTime(200),
      responseDelaySeconds: 12,
      updatedAt: pastTime(200),
    })
  );

  // Personnel cannot alter targeted flag or edit alert events
  await assertFails(
    activeDb.collection("alerts").doc("alert_101").collection("recipients").doc(ACTIVE_UID).update({
      targeted: false,
      updatedAt: pastTime(100),
    })
  );
  await assertFails(
    dispDb.collection("alerts").doc("alert_101").collection("events").doc("evt_1").update({
      summary: "Tampered history",
    })
  );

  // Optimistic locking: dispatcher update with wrong version fails; version+1 succeeds
  await assertFails(
    alertRef.update({
      messageType: "MODIFICATION",
      status: "MODIFIED",
      version: 1,
      lastModifiedByUid: DISPATCHER_UID,
      lastModifiedByName: "Disp Samira",
      updatedAt: pastTime(100),
    })
  );
  await assertSucceeds(
    alertRef.update({
      messageType: "MODIFICATION",
      status: "MODIFIED",
      additionalInstructions: "Access via secondary road",
      version: 2,
      lastModifiedByUid: DISPATCHER_UID,
      lastModifiedByName: "Disp Samira",
      updatedAt: pastTime(100),
    })
  );
});

test("Shadow update with ghost fields and future timestamps are rejected", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  await assertFails(
    adminDb.collection("units").doc("unit_ghost").set({
      name: "VPI",
      code: "VPI",
      group: "FIRE_RESPONSE",
      sortOrder: 3,
      active: true,
      archived: false,
      colorHex: "#D32F2F",
      soundId: "snd_fire",
      mandatory: false,
      authorizedUids: [ADMIN_UID],
      createdByUid: ADMIN_UID,
      ghostField: true,
      createdAt: pastTime(),
      updatedAt: pastTime(),
    })
  );
  await assertFails(
    adminDb.collection("auditLogs").doc("log_future").set({
      actorUid: ADMIN_UID,
      actorName: "Admin",
      action: "TEST",
      targetId: "unit_1",
      details: "Future timestamp attempt",
      viewerUids: [ADMIN_UID],
      createdAt: new Date(Date.now() + 120000),
    })
  );
});
