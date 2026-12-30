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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

test("Unauthenticated users are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("accounts").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("budgets").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("goals").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("debts").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("recurring").get());
});

test("User profile: owner CRUD works, listing and cross-user denied", async () => {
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
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Listing users collection is forbidden
  await assertFails(alice.collection("users").get());
  // Bob cannot read or mutate Alice's profile
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).update({ hideBalances: true, updatedAt: pastDate(1000) })
  );

  // Owner partial update succeeds
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      hideBalances: true,
      currencyCode: "MXN",
      currencySymbol: "$",
      updatedAt: pastDate(1000),
    })
  );

  // Immutable createdAt mutation fails
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(1000),
      updatedAt: pastDate(500),
    })
  );

  // Ghost field injection fails
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );
});

test("Accounts: valid CRUD, cross-user denial, and validation bounds", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  // Empty subcollection list succeeds for owner
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("accounts").get());

  // Valid checking account create (no `id` field)
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_1").set({
      name: "Cuenta Principal",
      type: "CHECKING",
      balanceCents: 150000,
      colorHex: "#0B422D",
      iconKey: "bank",
      includedInNetWorth: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid credit card with optional creditLimitCents
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_card").set({
      name: "Tarjeta Oro",
      type: "CREDIT_CARD",
      balanceCents: -45000,
      creditLimitCents: 300000,
      colorHex: "#C4963B",
      iconKey: "credit_card",
      includedInNetWorth: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user read/write denied
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_1").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("accounts").get());

  // Reject `@DocumentId` collision (`id` key inside document)
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_bad").set({
      id: "acc_bad",
      name: "Bad",
      type: "CASH",
      balanceCents: 0,
      colorHex: "#0B422D",
      iconKey: "cash",
      includedInNetWorth: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject future timestamp
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_future").set({
      name: "Future",
      type: "CASH",
      balanceCents: 0,
      colorHex: "#0B422D",
      iconKey: "cash",
      includedInNetWorth: true,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Valid partial balance update
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_1").update({
      balanceCents: 145000,
      updatedAt: pastDate(1000),
    })
  );
});

test("Transactions: expense, income, transfer validation & queries", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate();

  // Valid expense
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").set({
      type: "EXPENSE",
      amountCents: 5000,
      categoryKey: "FOOD",
      accountId: "acc_1",
      note: "Supermercado",
      dateMillis: Date.now() - 3600000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid transfer
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_2").set({
      type: "TRANSFER",
      amountCents: 20000,
      categoryKey: "TRANSFER",
      accountId: "acc_1",
      toAccountId: "acc_2",
      note: "Ahorro mensual",
      dateMillis: Date.now() - 3600000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Transfer without destination or same source/destination must fail
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_bad_transfer").set({
      type: "TRANSFER",
      amountCents: 1000,
      categoryKey: "TRANSFER",
      accountId: "acc_1",
      toAccountId: "acc_1",
      note: "Self transfer",
      dateMillis: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Negative/zero amount must fail
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_zero").set({
      type: "EXPENSE",
      amountCents: 0,
      categoryKey: "FOOD",
      accountId: "acc_1",
      note: "Zero",
      dateMillis: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Repository list query ordered by dateMillis desc succeeds
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("transactions").orderBy("dateMillis", "desc").get()
  );
});

test("Budgets, Goals, Debts & RecurringBills: valid schemas and guards", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate();

  // Budget
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("budgets").doc("bud_1").set({
      categoryKey: "FOOD",
      monthlyLimitCents: 50000,
      monthKey: "2026-12",
      alertThresholdPct: 80,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Goal
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("goals").doc("goal_1").set({
      name: "Fondo de emergencia",
      targetAmountCents: 500000,
      currentAmountCents: 120000,
      targetDateMillis: Date.now() + 86400000 * 90,
      colorHex: "#148259",
      iconKey: "shield",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Debt
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("debts").doc("debt_1").set({
      name: "Crédito auto",
      direction: "OWED_BY_ME",
      totalAmountCents: 1000000,
      remainingAmountCents: 650000,
      interestRatePct: 8.5,
      minimumPaymentCents: 25000,
      dueDayOfMonth: 15,
      counterparty: "Banco Nacional",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Debt remaining > total must fail
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("debts").doc("debt_bad").set({
      name: "Inválida",
      direction: "OWED_BY_ME",
      totalAmountCents: 1000,
      remainingAmountCents: 2000,
      interestRatePct: 0,
      minimumPaymentCents: 100,
      dueDayOfMonth: 1,
      counterparty: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // RecurringBill
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("recurring").doc("rec_1").set({
      title: "Internet fibra",
      type: "EXPENSE",
      amountCents: 4500,
      categoryKey: "BILLS",
      accountId: "acc_1",
      frequency: "MONTHLY",
      nextDueMillis: Date.now() + 86400000 * 5,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Empty list queries succeed
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("budgets").get());
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("goals").get());
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("debts").get());
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("recurring").get());
});
