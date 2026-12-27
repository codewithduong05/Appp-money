const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated users cannot read or write backups", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(db.collection(`users/${ALICE_UID}/wallets`).get());
  await assertFails(
    db.doc(`users/${ALICE_UID}/meta/backup`).set({
      userId: ALICE_UID,
      deviceName: "Pixel",
      walletCount: 1,
      categoryCount: 1,
      transactionCount: 0,
      budgetCount: 0,
      appSchemaVersion: 2,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can create, update, and list backup snapshots", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/meta/backup`).set({
      userId: ALICE_UID,
      deviceName: "Pixel 9",
      walletCount: 2,
      categoryCount: 5,
      transactionCount: 10,
      budgetCount: 3,
      appSchemaVersion: 2,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/wallets/w_1`).set({
      userId: ALICE_UID,
      localId: 1,
      name: "Tiền mặt",
      balance: 2500000,
      iconKey: "cash",
      colorHex: 0xff0d7a5f,
      defaultWallet: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/categories/c_1`).set({
      userId: ALICE_UID,
      localId: 1,
      name: "Ăn uống",
      type: "EXPENSE",
      iconKey: "food",
      colorHex: 0xffe86a33,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/categories/c_11`).set({
      userId: ALICE_UID,
      localId: 11,
      name: "Cà phê",
      type: "EXPENSE",
      iconKey: "coffee",
      colorHex: 0xffe86a33,
      parentLocalId: 1,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/transactions/t_1`).set({
      userId: ALICE_UID,
      localId: 1,
      walletLocalId: 1,
      categoryLocalId: 11,
      type: "EXPENSE",
      amount: 45000,
      note: "Cà phê sáng",
      timestamp: Date.now() - 1000,
      yearMonth: "2026-12",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/budgets/b_1`).set({
      userId: ALICE_UID,
      localId: 1,
      categoryLocalId: 1,
      yearMonth: "2026-12",
      limitAmount: 4000000,
      alertThresholdPercent: 80,
      alertsEnabled: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/wallets`).get());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/categories`).get());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/transactions`).get());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/budgets`).get());
});

test("Cross-user access and invalid payloads are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/wallets/w_1`).set({
      userId: ALICE_UID,
      localId: 1,
      name: "Ví chính",
      balance: 1000000,
      iconKey: "cash",
      colorHex: 0xff0d7a5f,
      defaultWallet: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(bobDb.doc(`users/${ALICE_UID}/wallets/w_1`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/wallets`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/wallets/w_1`).delete());

  // Shadow extra field rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/wallets/w_2`).set({
      userId: ALICE_UID,
      localId: 2,
      name: "Evil",
      balance: 0,
      iconKey: "cash",
      colorHex: 0xff0d7a5f,
      defaultWallet: false,
      isAdmin: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/wallets/w_3`).set({
      userId: ALICE_UID,
      localId: 3,
      name: "Future",
      balance: 0,
      iconKey: "cash",
      colorHex: 0xff0d7a5f,
      defaultWallet: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Immutable createdAt change rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/wallets/w_1`).update({
      name: "Updated",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
