const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

test("Unauthenticated users denied on all collections including categories", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("accounts").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("budgets").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("goals").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("debts").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("recurring").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("categories").get());
});

test("User profile supports extended preferences and blocks cross-user/ghost fields", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      displayName: "Ana García",
      email: "ana@example.com",
      currencyCode: "USD",
      currencySymbol: "$",
      monthlyBudgetGoalCents: 250000,
      themeMode: "SYSTEM",
      hideBalances: false,
      dateFormat: "DMY",
      firstDayOfWeek: "MONDAY",
      savingsGoalPct: 20,
      onboardingDone: true,
      secureScreenEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      dateFormat: "MDY",
      savingsGoalPct: 25,
      updatedAt: pastDate(500),
    })
  );
});

test("Accounts support archive, credit card dates, and reference numbers", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("accounts").doc("card_1").set({
      name: "Visa Platino",
      type: "CREDIT_CARD",
      balanceCents: -25000,
      creditLimitCents: 500000,
      colorHex: "#B3852E",
      iconKey: "credit_card",
      includedInNetWorth: true,
      archived: false,
      statementDay: 15,
      paymentDueDay: 5,
      referenceNumber: "**** 4821",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("accounts").doc("card_1").update({
      archived: true,
      updatedAt: pastDate(500),
    })
  );

  // Invalid statementDay rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("accounts").doc("card_bad").set({
      name: "Bad",
      type: "CREDIT_CARD",
      balanceCents: 0,
      colorHex: "#B3852E",
      iconKey: "credit_card",
      includedInNetWorth: true,
      statementDay: 40,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Transactions support tags, fees, soft delete trash, and idempotency key", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_t1").set({
      type: "TRANSFER",
      amountCents: 10000,
      feeCents: 250,
      categoryKey: "TRANSFER",
      accountId: "acc_1",
      toAccountId: "acc_2",
      note: "Ahorro",
      tags: ["mensual", "ahorro"],
      dateMillis: Date.now() - 1000,
      deleted: false,
      clientRequestId: "req_abc123",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Soft delete to trash succeeds
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_t1").update({
      deleted: true,
      deletedAtMillis: Date.now(),
      updatedAt: pastDate(500),
    })
  );

  // Reject > 10 tags
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_many_tags").set({
      type: "EXPENSE",
      amountCents: 500,
      categoryKey: "FOOD",
      accountId: "acc_1",
      note: "Too many tags",
      tags: ["1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11"],
      dateMillis: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Custom categories, budgets with rollover, goals, debts & recurring work", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("categories").doc("cat_1").set({
      name: "Café de especialidad",
      type: "EXPENSE",
      colorHex: "#8C5A3C",
      iconKey: "coffee",
      subcategories: ["Espresso", "Cold Brew"],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("categories").get());

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("budgets").doc("bud_r1").set({
      categoryKey: "FOOD",
      monthlyLimitCents: 50000,
      monthKey: "2026-12",
      alertThresholdPct: 80,
      rollover: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("goals").doc("g_1").set({
      name: "Viaje",
      targetAmountCents: 200000,
      currentAmountCents: 50000,
      colorHex: "#148259",
      iconKey: "flight",
      accountId: "acc_savings",
      priority: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("debts").doc("d_1").set({
      name: "Préstamo",
      direction: "OWED_BY_ME",
      totalAmountCents: 500000,
      remainingAmountCents: 300000,
      interestRatePct: 12.5,
      interestType: "FIXED",
      minimumPaymentCents: 20000,
      dueDayOfMonth: 20,
      counterparty: "Banco",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("recurring").doc("r_1").set({
      title: "Streaming",
      type: "EXPENSE",
      amountCents: 1599,
      categoryKey: "SUBSCRIPTIONS",
      accountId: "acc_1",
      frequency: "MONTHLY",
      nextDueMillis: Date.now() + 86400000 * 10,
      active: true,
      unused: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Physical delete strictly forbidden on financial collections; soft delete allowed; user delete allowed for owner", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      displayName: "Ana",
      currencyCode: "USD",
      currencySymbol: "$",
      themeMode: "SYSTEM",
      hideBalances: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  const userDoc = alice.collection("users").doc(ALICE_UID);
  await assertSucceeds(
    userDoc.collection("accounts").doc("a1").set({
      name: "Banco",
      type: "CHECKING",
      balanceCents: 10000,
      colorHex: "#10B981",
      iconKey: "bank",
      includedInNetWorth: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    userDoc.collection("transactions").doc("t1").set({
      type: "EXPENSE",
      amountCents: 500,
      categoryKey: "FOOD",
      accountId: "a1",
      note: "Almuerzo",
      dateMillis: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    userDoc.collection("budgets").doc("b1").set({
      categoryKey: "FOOD",
      monthlyLimitCents: 30000,
      monthKey: "2026-12",
      alertThresholdPct: 80,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    userDoc.collection("goals").doc("g1").set({
      name: "Fondo",
      targetAmountCents: 100000,
      currentAmountCents: 10000,
      colorHex: "#10B981",
      iconKey: "savings",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    userDoc.collection("debts").doc("d1").set({
      name: "Tarjeta",
      direction: "OWED_BY_ME",
      totalAmountCents: 50000,
      remainingAmountCents: 20000,
      interestRatePct: 24,
      minimumPaymentCents: 3000,
      dueDayOfMonth: 15,
      counterparty: "Banco",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    userDoc.collection("recurring").doc("r1").set({
      title: "Internet",
      type: "EXPENSE",
      amountCents: 4500,
      categoryKey: "BILLS",
      accountId: "a1",
      frequency: "MONTHLY",
      nextDueMillis: Date.now() + 86400000,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    userDoc.collection("categories").doc("c1").set({
      name: "Mascotas",
      type: "EXPENSE",
      colorHex: "#334155",
      iconKey: "pets",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Physical deletes MUST fail on all financial collections
  await assertFails(userDoc.collection("accounts").doc("a1").delete());
  await assertFails(userDoc.collection("transactions").doc("t1").delete());
  await assertFails(userDoc.collection("budgets").doc("b1").delete());
  await assertFails(userDoc.collection("goals").doc("g1").delete());
  await assertFails(userDoc.collection("debts").doc("d1").delete());
  await assertFails(userDoc.collection("recurring").doc("r1").delete());
  await assertFails(userDoc.collection("categories").doc("c1").delete());

  // Soft deletes MUST succeed on all financial collections
  const softPayload = {
    deleted: true,
    deletedAtMillis: Date.now(),
    deletedAt: pastDate(500),
    updatedAt: pastDate(500),
  };
  await assertSucceeds(userDoc.collection("accounts").doc("a1").update(softPayload));
  await assertSucceeds(userDoc.collection("transactions").doc("t1").update(softPayload));
  await assertSucceeds(userDoc.collection("budgets").doc("b1").update(softPayload));
  await assertSucceeds(userDoc.collection("goals").doc("g1").update(softPayload));
  await assertSucceeds(userDoc.collection("debts").doc("d1").update(softPayload));
  await assertSucceeds(userDoc.collection("recurring").doc("r1").update(softPayload));
  await assertSucceeds(userDoc.collection("categories").doc("c1").update(softPayload));

  // Cross-user delete of profile denied; owner delete allowed
  await assertFails(bob.collection("users").doc(ALICE_UID).delete());
  await assertSucceeds(userDoc.delete());
});

