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

function validInvestigationPayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    address: "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh",
    blockchain: "BTC",
    networkLabel: "Bitcoin Mainnet",
    balanceCoin: 0.425,
    usdValue: 38250.0,
    receivedTotalCoin: 1.25,
    spentTotalCoin: 0.825,
    feesPaidCoin: 0.0012,
    txCount: 14,
    recentTxHashes: ["4a5e1e4baab89f3a32518a88c31bc87f618f76673e2cc77ab2127b7afdeda33b"],
    status: "VERIFIED",
    createdAt: now,
    updatedAt: now,
  };
}

function validMiningConfigPayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    poolProvider: "TWOMINERS",
    label: "Main LTC Rig",
    endpointUrl: "https://ltc.2miners.com/api/accounts/LValidAddress123456789",
    workerOrAddress: "LValidAddress123456789",
    coinSymbol: "LTC",
    pollingIntervalSec: 30,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated access is denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("investigations").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("investigations").doc("inv1").set(validInvestigationPayload(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("miningConfigs").get());
  await assertFails(unauthDb.collection("presence").where("active", "==", true).get());
});

test("Owner can create, read back, list, update notes/rescan, and delete own wallet investigation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const invRef = aliceDb.collection("users").doc(ALICE_UID).collection("investigations").doc("inv_01");
  await assertSucceeds(invRef.set(validInvestigationPayload(ALICE_UID)));

  const readBack = await assertSucceeds(invRef.get());
  if (!readBack.exists || readBack.data().address !== "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh") {
    throw new Error("Expected investigation document read-back to match written payload");
  }

  const listSnap = await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("investigations").get());
  if (listSnap.size !== 1) {
    throw new Error(`Expected 1 investigation document, got ${listSnap.size}`);
  }

  await assertSucceeds(
    invRef.update({
      balanceCoin: 0.5,
      notes: "Cold storage audit",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    invRef.update({
      notes: "",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(invRef.delete());
});

test("Shadow updates, @DocumentId 'id' injection, future timestamps, invalid coins, and secret fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const invCol = aliceDb.collection("users").doc(ALICE_UID).collection("investigations");
  const cfgCol = aliceDb.collection("users").doc(ALICE_UID).collection("miningConfigs");

  // Extra @DocumentId 'id' field rejected
  await assertFails(invCol.doc("inv_bad_id").set({ ...validInvestigationPayload(ALICE_UID), id: "inv_bad_id" }));

  // Ghost field rejected
  await assertFails(invCol.doc("inv_ghost").set({ ...validInvestigationPayload(ALICE_UID), isAdmin: true }));

  // Secret fields strictly rejected across collections
  await assertFails(invCol.doc("inv_pk").set({ ...validInvestigationPayload(ALICE_UID), privateKey: "0xdeadbeef" }));
  await assertFails(invCol.doc("inv_seed").set({ ...validInvestigationPayload(ALICE_UID), seedPhrase: "abandon abandon..." }));
  await assertFails(cfgCol.doc("cfg_secret").set({ ...validMiningConfigPayload(ALICE_UID), apiToken: "secret-token" }));
  await assertFails(cfgCol.doc("cfg_pwd").set({ ...validMiningConfigPayload(ALICE_UID), password: "secret-password" }));

  // Invalid blockchain rejected
  await assertFails(invCol.doc("inv_bad_coin").set({ ...validInvestigationPayload(ALICE_UID), blockchain: "DOGE" }));

  // Future timestamp rejected
  await assertFails(invCol.doc("inv_future").set(validInvestigationPayload(ALICE_UID, new Date(Date.now() + 60000))));
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's investigations and mining configs", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("investigations").doc("alice_inv").set(validInvestigationPayload(ALICE_UID));
    await db.collection("users").doc(ALICE_UID).collection("miningConfigs").doc("alice_cfg").set(validMiningConfigPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("investigations").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("investigations").doc("alice_inv").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("investigations").doc("alice_inv").set(validInvestigationPayload(ALICE_UID)));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("investigations").doc("alice_inv").delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("miningConfigs").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("miningConfigs").doc("alice_cfg").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("miningConfigs").doc("alice_cfg").update({ label: "Hijacked" }));
});

test("Owner can create, read, update, and delete mining config within valid polling bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const cfgRef = aliceDb.collection("users").doc(ALICE_UID).collection("miningConfigs").doc("cfg_01");
  await assertSucceeds(cfgRef.set(validMiningConfigPayload(ALICE_UID)));
  const readCfg = await assertSucceeds(cfgRef.get());
  if (!readCfg.exists || readCfg.data().poolProvider !== "TWOMINERS") {
    throw new Error("Expected mining config read-back to succeed");
  }
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("miningConfigs").get());
  await assertSucceeds(cfgRef.update({ pollingIntervalSec: 15, updatedAt: new Date(Date.now() - 1000) }));

  // Out of bounds polling interval fails
  await assertFails(cfgRef.update({ pollingIntervalSec: 1, updatedAt: new Date(Date.now() - 1000) }));
  await assertSucceeds(cfgRef.delete());
});

test("Presence supports own writes, hides inactive users, and blocks unfiltered list and cross-user writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("presence").doc(ALICE_UID).set({
      userId: ALICE_UID,
      active: true,
      lastSeen: now,
      updatedAt: now,
    })
  );

  // Filtered active query succeeds
  const activeSnap = await assertSucceeds(bobDb.collection("presence").where("active", "==", true).get());
  if (activeSnap.size !== 1) {
    throw new Error(`Expected 1 active presence doc, got ${activeSnap.size}`);
  }

  // Unfiltered list fails
  await assertFails(bobDb.collection("presence").get());

  // Cross-user write fails
  await assertFails(
    bobDb.collection("presence").doc(ALICE_UID).update({
      active: false,
      updatedAt: now,
    })
  );

  // Alice marks herself inactive on sign out -> Bob can no longer get Alice's inactive presence doc
  await assertSucceeds(
    aliceDb.collection("presence").doc(ALICE_UID).update({
      active: false,
      lastSeen: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("presence").doc(ALICE_UID).get());
  const postSignOutActiveSnap = await assertSucceeds(bobDb.collection("presence").where("active", "==", true).get());
  if (postSignOutActiveSnap.size !== 0) {
    throw new Error(`Expected 0 active presence docs after sign out, got ${postSignOutActiveSnap.size}`);
  }
});
