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

// ---------------------------------------------------------------------------
// App 2.0
// ---------------------------------------------------------------------------

const { serverTimestamp, setDoc, doc, updateDoc, deleteDoc, getDocs, collection, writeBatch } = require("firebase/firestore");

const asUser = (uid) => testEnv.authenticatedContext(uid).firestore();
const at = (db, path) => doc(db, path);

const ledger = (kind, data, overrides = {}) => ({
  userId: ALICE_UID, kind, rev: 1, deleted: false, data,
  deviceId: "device-a", clientUpdatedAt: 1000, updatedAt: serverTimestamp(), ...overrides,
});
const wallet = { name: "Tiền mặt", openingBalance: -5000, iconKey: "cash", colorHex: 0xff0d7a5f, isDefault: true };
const expense = { type: "EXPENSE", amount: 45000, note: "Cà phê", timestamp: 1700000000000, wallet: "w1", category: "c1" };
const transfer = { type: "TRANSFER", amount: 45000, note: "", timestamp: 1700000000000, wallet: "w1", toWallet: "w2" };
const budget = { category: "c1", yearMonth: "2026-12", limitAmount: 1000000, alertThresholdPercent: 80, alertsEnabled: true };
const recurring = {
  type: "EXPENSE", amount: 5000000, note: "Tiền nhà", unit: "MONTH", interval: 1,
  startAt: 1700000000000, nextDueAt: 1700000000000, isActive: true, wallet: "w1", category: "c1",
};
const goal = { name: "Mua xe", targetAmount: 30000000, savedAmount: 0, startAt: 1700000000000, note: "" };
const template = { name: "Cơm trưa", type: "EXPENSE", amount: 40000, note: "", wallet: "w1" };

const ledgerPath = (id, uid = ALICE_UID) => `users/${uid}/ledger/${id}`;
const backupFields = (extra) => ({
  userId: ALICE_UID, snapshotId: "snap-1", createdAt: serverTimestamp(), updatedAt: serverTimestamp(), localId: 1, ...extra,
});

test("ledger: owner can create every kind of record", async () => {
  const db = asUser(ALICE_UID);
  const all = { WALLET: wallet, CATEGORY: { name: "Ăn uống", type: "EXPENSE", iconKey: "food", colorHex: 1 }, TRANSACTION: expense, BUDGET: budget, RECURRING: recurring, GOAL: goal, TEMPLATE: template };
  for (const [kind, data] of Object.entries(all)) {
    await assertSucceeds(setDoc(at(db, ledgerPath(`id_${kind}`)), ledger(kind, data)));
  }
  await assertSucceeds(setDoc(at(db, ledgerPath("id_transfer")), ledger("TRANSACTION", transfer)));
  await assertSucceeds(getDocs(collection(db, `users/${ALICE_UID}/ledger`)));
});

test("ledger: strangers and signed-out users have no access", async () => {
  await setDoc(at(asUser(ALICE_UID), ledgerPath("w1")), ledger("WALLET", wallet));
  for (const db of [asUser(BOB_UID), testEnv.unauthenticatedContext().firestore()]) {
    await assertFails(getDocs(collection(db, `users/${ALICE_UID}/ledger`)));
    await assertFails(setDoc(at(db, ledgerPath("x")), ledger("WALLET", wallet)));
    await assertFails(updateDoc(at(db, ledgerPath("w1")), { rev: 2, updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(at(db, ledgerPath("w1"))));
  }
  // Bob may not claim Alice's uid inside his own tree either.
  await assertFails(setDoc(at(asUser(BOB_UID), ledgerPath("w1", BOB_UID)), ledger("WALLET", wallet)));
});

test("ledger: a write must be based on the current revision", async () => {
  const db = asUser(ALICE_UID);
  const ref = at(db, ledgerPath("t1"));
  await assertFails(setDoc(ref, ledger("TRANSACTION", expense, { rev: 5 })));
  await assertSucceeds(setDoc(ref, ledger("TRANSACTION", expense)));
  await assertFails(setDoc(ref, ledger("TRANSACTION", { ...expense, amount: 1 }, { rev: 1 })));
  await assertFails(setDoc(ref, ledger("TRANSACTION", { ...expense, amount: 1 }, { rev: 3 })));
  await assertSucceeds(setDoc(ref, ledger("TRANSACTION", { ...expense, amount: 1 }, { rev: 2 })));
});

test("ledger: kind and owner are immutable, deletion is a tombstone", async () => {
  const db = asUser(ALICE_UID);
  const ref = at(db, ledgerPath("t1"));
  await setDoc(ref, ledger("TRANSACTION", expense));
  await assertFails(setDoc(ref, ledger("WALLET", wallet, { rev: 2 })));
  await assertFails(setDoc(ref, ledger("TRANSACTION", expense, { rev: 2, userId: BOB_UID })));
  await assertFails(deleteDoc(ref));
  await assertFails(setDoc(ref, ledger("TRANSACTION", { ...expense, amount: 7 }, { rev: 2, deleted: true })));
  await assertSucceeds(setDoc(ref, ledger("TRANSACTION", expense, { rev: 2, deleted: true })));
  await assertSucceeds(setDoc(ref, ledger("TRANSACTION", { ...expense, amount: 8 }, { rev: 3 })));
});

test("ledger: invalid financial data is rejected", async () => {
  const db = asUser(ALICE_UID);
  const { wallet: _w, ...noWallet } = expense;
  const bad = [
    ["TRANSACTION", { ...expense, amount: 0 }],
    ["TRANSACTION", { ...expense, amount: -1 }],
    ["TRANSACTION", { ...expense, amount: 10.5 }],
    ["TRANSACTION", { ...expense, amount: 1000000000000 }],
    ["TRANSACTION", { ...expense, amount: "45000" }],
    ["TRANSACTION", { ...expense, type: "GIFT" }],
    ["TRANSACTION", { ...expense, isAdmin: true }],
    ["TRANSACTION", noWallet],
    ["TRANSACTION", { ...expense, toWallet: "w2" }],
    ["TRANSACTION", { ...transfer, toWallet: "w1" }],
    ["TRANSACTION", { ...transfer, category: "c1" }],
    ["TRANSACTION", { type: "TRANSFER", amount: 1, note: "", timestamp: 1, wallet: "w1" }],
    ["WALLET", { ...wallet, openingBalance: 0.5 }],
    ["WALLET", { ...wallet, name: "" }],
    ["BUDGET", { ...budget, limitAmount: 0 }],
    ["BUDGET", { ...budget, yearMonth: "2026-13" }],
    ["BUDGET", { ...budget, alertThresholdPercent: 101 }],
    ["RECURRING", { ...recurring, unit: "HOUR" }],
    ["RECURRING", { ...recurring, interval: 0 }],
    ["GOAL", { ...goal, savedAmount: -1 }],
    ["SECRET", {}],
  ];
  for (const [kind, data] of bad) {
    await assertFails(setDoc(at(db, ledgerPath("bad")), ledger(kind, data)));
  }
  await assertFails(setDoc(at(db, ledgerPath("bad")), ledger("WALLET", wallet, { updatedAt: new Date(0) })));
});

test("backup 2.0: snapshot records and metadata are accepted", async () => {
  const db = asUser(ALICE_UID);
  const root = `users/${ALICE_UID}`;
  const batch = writeBatch(db);
  batch.set(at(db, `${root}/wallets/snap-1_w_1`), backupFields({ syncId: "abc", name: "Ví", balance: 1, openingBalance: 1, iconKey: "cash", colorHex: 1, defaultWallet: true }));
  batch.set(at(db, `${root}/transactions/snap-1_t_1`), backupFields({ syncId: "abd", walletLocalId: 1, toWalletLocalId: 2, type: "TRANSFER", amount: 5, note: "", timestamp: 1, yearMonth: "2026-12" }));
  batch.set(at(db, `${root}/recurring/snap-1_r_1`), backupFields({ type: "EXPENSE", walletLocalId: 1, amount: 5, note: "", unit: "MONTH", interval: 1, startAt: 1, nextDueAt: 1, isActive: true }));
  batch.set(at(db, `${root}/goals/snap-1_g_1`), backupFields(goal));
  batch.set(at(db, `${root}/templates/snap-1_t_1`), backupFields({ name: "Mẫu", type: "EXPENSE", amount: 5, note: "", walletLocalId: 1 }));
  await assertSucceeds(batch.commit());
  await assertSucceeds(setDoc(at(db, `${root}/meta/backup`), {
    userId: ALICE_UID, deviceName: "Pixel", deviceId: "device-a", snapshotId: "snap-1",
    walletCount: 1, categoryCount: 0, transactionCount: 1, budgetCount: 0, recurringCount: 1, goalCount: 1, templateCount: 1,
    appSchemaVersion: 3, createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
  }));
});

test("backup 2.0: invalid, foreign or incomplete records are rejected", async () => {
  const alice = asUser(ALICE_UID);
  const root = `users/${ALICE_UID}`;
  const tx = { walletLocalId: 1, type: "EXPENSE", amount: 5, note: "", timestamp: 1, yearMonth: "2026-12" };
  await assertFails(setDoc(at(alice, `${root}/transactions/a`), backupFields({ ...tx, amount: 0 })));
  await assertFails(setDoc(at(alice, `${root}/transactions/a`), backupFields({ ...tx, toWalletLocalId: 2 })));
  await assertFails(setDoc(at(alice, `${root}/transactions/a`), backupFields({ ...tx, type: "TRANSFER", toWalletLocalId: 1 })));
  const { walletLocalId: _x, ...incomplete } = tx;
  await assertFails(setDoc(at(alice, `${root}/transactions/a`), backupFields(incomplete)));
  await assertFails(setDoc(at(alice, `${root}/goals/a`), { ...backupFields(goal), userId: BOB_UID }));
  await assertFails(setDoc(at(asUser(BOB_UID), `${root}/goals/a`), backupFields(goal)));
  await assertFails(setDoc(at(alice, `${root}/unknown/a`), backupFields(goal)));
  await assertFails(setDoc(at(alice, `users/${ALICE_UID}`), { any: 1 }));
});

test("backup: strangers cannot delete", async () => {
  const root = `users/${ALICE_UID}`;
  await setDoc(at(asUser(ALICE_UID), `${root}/goals/a`), backupFields(goal));
  await assertFails(deleteDoc(at(asUser(BOB_UID), `${root}/goals/a`)));
  await assertFails(deleteDoc(at(testEnv.unauthenticatedContext().firestore(), `${root}/goals/a`)));
  await assertSucceeds(deleteDoc(at(asUser(ALICE_UID), `${root}/goals/a`)));
});
