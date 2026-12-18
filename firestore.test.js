const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated user cannot read or write any Zyro user data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("scheduledOrders").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Anon",
      alwaysOnService: false,
      wakeWordEnabled: false,
      ttsEnabled: true,
      continuousGuardEnabled: true,
      vaultHasPassphrase: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and partially update UserProfile, while cross-user and ghost-field writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      alwaysOnService: true,
      wakeWordEnabled: true,
      ttsEnabled: true,
      continuousGuardEnabled: true,
      vaultHasPassphrase: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      wakeWordEnabled: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject createdAt tampering
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject cross-user read or write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: new Date(Date.now() - 100) }));
});

test("ScheduledOrders CRUD, query, and terminal status lock enforce owner parity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scheduledOrders").doc("order_1").set({
      userId: ALICE_UID,
      actionType: "CALL",
      targetName: "Rahul",
      targetContact: "+919999999999",
      messageBody: "How are you",
      commandText: "call Rahul at 4:00 and say How are you",
      triggerAtMillis: Date.now() + 600000,
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // List subcollection succeeds for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scheduledOrders").get()
  );

  // Cross-user list denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("scheduledOrders").get()
  );

  // Reject @DocumentId 'id' inside payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("scheduledOrders").doc("order_2").set({
      id: "order_2",
      userId: ALICE_UID,
      actionType: "SMS",
      targetName: "Rahul",
      commandText: "text Rahul",
      triggerAtMillis: Date.now() + 600000,
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cancel order -> terminal CANCELLED state locks future updates
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scheduledOrders").doc("order_1").update({
      status: "CANCELLED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("scheduledOrders").doc("order_1").update({
      status: "PENDING",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("CommandHistory, AllowlistRules, and ThreatLogs enforce schema and ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("commandHistory").doc("cmd_1").set({
      userId: ALICE_UID,
      prompt: "turn on flashlight",
      reply: "Flashlight enabled.",
      actionType: "FLASHLIGHT",
      actionTarget: "on",
      status: "EXECUTED",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("allowlistRules").doc("rule_1").set({
      userId: ALICE_UID,
      ruleType: "KEYWORD",
      pattern: "adb",
      label: "Developer debugging",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("threatLogs").doc("threat_1").set({
      userId: ALICE_UID,
      title: "USB Debugging Enabled",
      category: "ADB",
      severity: "HIGH",
      target: "adb_enabled",
      details: "ADB is currently enabled on this device.",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("threatLogs").doc("threat_1").update({
      status: "IGNORED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("allowlistRules").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("threatLogs").get());
});
