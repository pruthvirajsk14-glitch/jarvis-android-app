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

test("Unauthenticated user: cannot read or write memories or conversations", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get());
});

test("Authenticated user: can create, list, update, and delete own memory", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const memRef = aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1");
  const now = new Date(Date.now() - 1000);
  await assertSucceeds(
    memRef.set({
      userId: ALICE_UID,
      title: "Preferred Language",
      content: "User prefers Marathi for daily news.",
      category: "preference",
      language: "mr",
      pinned: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertSucceeds(
    memRef.update({
      content: "User prefers Hindi and Marathi.",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(memRef.delete());
});

test("Cross-user isolation: Bob cannot read or write Alice's memories or conversations", async () => {
  const now = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_secret").set({
      userId: ALICE_UID,
      title: "Secret Note",
      content: "Private project notes",
      category: "project",
      language: "en",
      pinned: false,
      createdAt: now,
      updatedAt: now,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_bob").set({
      userId: ALICE_UID,
      title: "Injected",
      content: "Malicious write",
      category: "note",
      language: "en",
      pinned: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Shadow update & schema validation: rejects ghost fields and invalid categories", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);
  const memRef = aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_bad");
  await assertFails(
    memRef.set({
      userId: ALICE_UID,
      title: "Bad Memory",
      content: "Has ghost field",
      category: "preference",
      language: "en",
      pinned: false,
      isAdmin: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    memRef.set({
      userId: ALICE_UID,
      title: "Invalid Category",
      content: "Bad category",
      category: "unknown_cat",
      language: "en",
      pinned: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Conversation messages: valid multilingual message succeeds, invalid role fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);
  const msgRef = aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      role: "jarvis",
      text: "नक्की! मी तुम्हाला आजच्या महत्त्वाच्या बातम्या सांगतो.",
      language: "mr",
      sourceTag: "realtime_tool",
      toolSummary: "Live News Feed",
      createdAt: now,
      updatedAt: now,
    })
  );
  const badMsgRef = aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("msg_2");
  await assertFails(
    badMsgRef.set({
      userId: ALICE_UID,
      role: "system_override",
      text: "Invalid role",
      language: "en",
      sourceTag: "conversation",
      createdAt: now,
      updatedAt: now,
    })
  );
});
