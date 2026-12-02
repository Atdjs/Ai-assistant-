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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      workoutStreak: 1,
      lastWorkoutDate: "2026-12-02",
      preferredLanguage: "Auto",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("notes_todos").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("alarms").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("chats").get()
  );
});

test("Owner can create, update, read, and delete UserProfile with strict schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      workoutStreak: 3,
      lastWorkoutDate: "2026-12-02",
      preferredLanguage: "Hinglish",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      workoutStreak: 4,
      lastWorkoutDate: "2026-12-03",
      updatedAt: updated,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Reject ghost field, invalid language, future timestamp, and immutable createdAt overwrite
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: updated,
      updatedAt: updated,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "Spanish",
      updatedAt: updated,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: updated,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      workoutStreak: 5,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());
});

test("Owner can CRUD notes_todos, alarms, and chats without @DocumentId id key", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // Notes & Todos
  const notesRef = aliceDb.collection("users").doc(ALICE_UID).collection("notes_todos");
  await assertSucceeds(
    notesRef.doc("note_1").set({
      userId: ALICE_UID,
      title: "Morning checklist",
      body: "Drink water and stretch",
      itemType: "TODO",
      completed: false,
      localId: 1,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    notesRef.doc("note_1").update({
      completed: true,
      updatedAt: updated,
    })
  );
  await assertSucceeds(notesRef.orderBy("updatedAt").get());

  // Reject @DocumentId "id" key in payload
  await assertFails(
    notesRef.doc("note_2").set({
      id: "note_2",
      userId: ALICE_UID,
      title: "Bad note",
      body: "Includes id field",
      itemType: "NOTE",
      completed: false,
      localId: 2,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Alarms
  const alarmsRef = aliceDb.collection("users").doc(ALICE_UID).collection("alarms");
  await assertSucceeds(
    alarmsRef.doc("alarm_1").set({
      userId: ALICE_UID,
      label: "Workout",
      alarmType: "WORKOUT",
      triggerAtMillis: Date.now() + 3600000,
      repeatDaily: true,
      active: true,
      localId: 1,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    alarmsRef.doc("alarm_1").update({
      active: false,
      updatedAt: updated,
    })
  );
  await assertSucceeds(alarmsRef.orderBy("triggerAtMillis").get());

  // Chats
  const chatsRef = aliceDb.collection("users").doc(ALICE_UID).collection("chats");
  await assertSucceeds(
    chatsRef.doc("chat_1").set({
      userId: ALICE_UID,
      role: "user",
      text: "Hey Jarvis, set an alarm for 7 AM",
      languageTag: "English",
      localId: 1,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(chatsRef.orderBy("createdAt").get());
  await assertFails(
    chatsRef.doc("chat_2").set({
      userId: ALICE_UID,
      role: "system_admin",
      text: "Invalid role",
      languageTag: "English",
      localId: 2,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Cross-user isolation blocks Alice from reading or writing Bob's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const past = new Date(Date.now() - 10000);
    const bobRoot = context.firestore().collection("users").doc(BOB_UID);
    await bobRoot.set({
      userId: BOB_UID,
      displayName: "Bob",
      workoutStreak: 2,
      lastWorkoutDate: "2026-12-01",
      preferredLanguage: "English",
      createdAt: past,
      updatedAt: past,
    });
    await bobRoot.collection("notes_todos").doc("bob_note").set({
      userId: BOB_UID,
      title: "Bob Private Note",
      body: "Secret",
      itemType: "NOTE",
      completed: false,
      localId: 10,
      createdAt: past,
      updatedAt: past,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      workoutStreak: 99,
      updatedAt: past,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("notes_todos").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("notes_todos")
      .doc("bob_note")
      .delete()
  );
});
