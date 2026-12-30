const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_host_123";
const BOB_UID = "bob_host_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowPast(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

function makeSaleDraftPayload(uid, saleCode = "SG-AB12CD") {
  const ts = nowPast(5000);
  return {
    userId: uid,
    title: "MOVING SALE FURNITURE",
    address: "742 Evergreen Terrace, Springfield",
    cityZip: "Springfield 97477",
    templateId: "HIGHWAY_AMBER",
    arrowDirection: "RIGHT",
    printFormat: "LETTER",
    dailyHours: "Fri-Sun 8AM - 3PM",
    highlights: ["Tools", "Sofa", "Bikes"],
    paymentMethods: ["Cash", "Venmo"],
    parkingNote: "Park on Oak St side",
    status: "DRAFT",
    saleCode,
    qrToken: "tok_abc123456789",
    scanCount: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function makePublicSalePayload(ownerUid, saleCode = "SG-AB12CD", status = "ACTIVE", expiresOffsetHours = 72) {
  const now = nowPast(5000);
  const expiresAt = new Date(now.getTime() + expiresOffsetHours * 3600 * 1000);
  return {
    ownerUid,
    saleCode,
    qrToken: "tok_abc123456789",
    title: "MOVING SALE FURNITURE",
    address: "742 Evergreen Terrace, Springfield",
    cityZip: "Springfield 97477",
    templateId: "HIGHWAY_AMBER",
    dailyHours: "Fri-Sun 8AM - 3PM",
    highlights: ["Tools", "Sofa", "Bikes"],
    paymentMethods: ["Cash", "Venmo"],
    parkingNote: "Park on Oak St side",
    status,
    startsAt: now,
    expiresAt,
    scanCount: 0,
    createdAt: now,
    updatedAt: now,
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

test("Private sales: unauthenticated user denied read/write", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("sales").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("sales").doc("sale_1").set(makeSaleDraftPayload(ALICE_UID))
  );
});

test("Private sales: owner CRUD works and rejects ghost fields, cross-user access, and bad pass duration", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("sales").doc("sale_1");
  await assertSucceeds(ref.set(makeSaleDraftPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("sales").get());

  // Cross-user read/write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("sales").doc("sale_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("sales").doc("sale_1").update({ title: "Hijack" }));

  // Ghost @DocumentId `id` field blocked on create
  const withId = { ...makeSaleDraftPayload(ALICE_UID), id: "sale_2" };
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("sales").doc("sale_2").set(withId));

  // Partial update of mutable fields works
  await assertSucceeds(ref.update({ title: "ESTATE & TOOL SALE", updatedAt: nowPast(1000) }));

  // Immutable createdAt mutation blocked
  await assertFails(ref.update({ createdAt: nowPast(500), updatedAt: nowPast(500) }));

  // Over-long pass window (>4 days) blocked
  const badStart = nowPast(1000);
  const badEnd = new Date(badStart.getTime() + 10 * 24 * 3600 * 1000);
  await assertFails(ref.update({ startsAt: badStart, expiresAt: badEnd, status: "ACTIVE", updatedAt: nowPast(500) }));
});

test("Purchases ledger: owner can create, read, and delete own record; updates and cross-user deletes blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("purchases").doc("pur_1");

  await assertSucceeds(
    ref.set({
      userId: ALICE_UID,
      saleId: "sale_1",
      saleCode: "SG-AB12CD",
      productId: "poster_pass_3day",
      orderId: "GPA.1234-5678",
      purchaseToken: "tok_purchase_xyz",
      priceDisplay: "$3.99",
      source: "PLAY_BILLING",
      purchasedAt: nowPast(2000),
    })
  );
  await assertSucceeds(ref.get());
  await assertFails(ref.update({ priceDisplay: "$0.00" }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("purchases").doc("pur_1").delete());
  await assertSucceeds(ref.delete());
});

test("Public sales: readable by passerby, editable only by owner, scanCount +1 allowed on active only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const pubRef = aliceDb.collection("publicSales").doc("SG-AB12CD");
  await assertSucceeds(pubRef.set(makePublicSalePayload(ALICE_UID, "SG-AB12CD", "ACTIVE", 72)));

  // Unauthenticated driver can read and list
  await assertSucceeds(unauthDb.collection("publicSales").doc("SG-AB12CD").get());
  await assertSucceeds(unauthDb.collection("publicSales").get());

  // Unauthenticated driver can increment scanCount by +1 only
  await assertSucceeds(
    unauthDb.collection("publicSales").doc("SG-AB12CD").update({ scanCount: 1, updatedAt: nowPast(500) })
  );

  // Cannot jump scanCount by +5 or edit title
  await assertFails(
    unauthDb.collection("publicSales").doc("SG-AB12CD").update({ scanCount: 6, updatedAt: nowPast(400) })
  );
  await assertFails(
    unauthDb.collection("publicSales").doc("SG-AB12CD").update({ title: "FAKE SALE", updatedAt: nowPast(400) })
  );

  // Another authenticated user cannot delete or overwrite
  await assertFails(bobDb.collection("publicSales").doc("SG-AB12CD").update({ status: "PAUSED", updatedAt: nowPast(300) }));
  await assertFails(bobDb.collection("publicSales").doc("SG-AB12CD").delete());

  // Owner can pause for rain-out
  await assertSucceeds(pubRef.update({ status: "PAUSED", updatedAt: nowPast(200) }));

  // Scan increment blocked when PAUSED
  await assertFails(
    unauthDb.collection("publicSales").doc("SG-AB12CD").update({ scanCount: 2, updatedAt: nowPast(100) })
  );
});
