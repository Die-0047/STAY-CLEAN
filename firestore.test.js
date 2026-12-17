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

function validTrackerPayload(uid, createdAt = new Date(Date.now() - 5000)) {
  return {
    userId: uid,
    dayMode: "weekday",
    themeMode: "dark",
    countdownTitle: "17 Feb",
    countdownDateIso: "2027-02-17",
    streakCount: 0,
    lastActiveDate: "2026-12-09",
    waterMl: 0,
    top1: "",
    top2: "",
    top3: "",
    check1Done: false,
    check2Done: false,
    check3Done: false,
    check4Done: false,
    check5Done: false,
    check6Done: false,
    eyeRestEnabled: true,
    scratchNotes: "",
    createdAt,
    updatedAt: createdAt,
  };
}

function validScheduleBlockPayload(uid, createdAt = new Date(Date.now() - 5000)) {
  return {
    userId: uid,
    dayMode: "weekday",
    startTime: "08:00",
    endTime: "09:30",
    title: "Study (Paper Recall)",
    blockType: "study",
    sortOrder: 1,
    createdAt,
    updatedAt: createdAt,
  };
}

function validStrokePayload(uid, createdAt = new Date(Date.now() - 5000)) {
  return {
    userId: uid,
    colorHex: "#22D3EE",
    strokeWidth: 4.5,
    eraser: false,
    orderIndex: 0,
    points: [
      { x: 0.1, y: 0.2 },
      { x: 0.35, y: 0.45 },
    ],
    createdAt,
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

test("Unauthenticated user cannot read or write any Aspect Tracker collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("state").doc("tracker").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("state")
      .doc("tracker")
      .set(validTrackerPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("schedule").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("scratchStrokes").get()
  );
});

test("Owner can create, read, and partially update tracker state; shadow/immutable/future writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const trackerRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("state")
    .doc("tracker");

  const created = new Date(Date.now() - 10000);
  await assertSucceeds(trackerRef.set(validTrackerPayload(ALICE_UID, created)));
  await assertSucceeds(trackerRef.get());

  // Valid action: preferences update (sunday and custom)
  await assertSucceeds(
    trackerRef.update({
      dayMode: "sunday",
      countdownTitle: "Board Exam",
      countdownDateIso: "2027-03-01",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    trackerRef.update({
      dayMode: "custom",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid action: habits & water update
  await assertSucceeds(
    trackerRef.update({
      waterMl: 3000,
      check2Done: true,
      top1: "Maths Ch. 6 proofs",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid action: scratch notes update
  await assertSucceeds(
    trackerRef.update({
      scratchNotes: "F = ma, V = IR",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    trackerRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost/shadow field injection
  await assertFails(
    trackerRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp tampering
  await assertFails(
    trackerRef.update({
      scratchNotes: "tampered",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject invalid stateId doc name
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("state")
      .doc("other_doc")
      .set(validTrackerPayload(ALICE_UID, created))
  );
});

test("Owner can CRUD schedule blocks; invalid time format or extra @DocumentId 'id' fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const scheduleCol = aliceDb.collection("users").doc(ALICE_UID).collection("schedule");

  // Empty collection list succeeds
  await assertSucceeds(scheduleCol.get());

  const created = new Date(Date.now() - 10000);
  await assertSucceeds(
    scheduleCol.doc("w2").set(validScheduleBlockPayload(ALICE_UID, created))
  );

  // Partial update succeeds
  await assertSucceeds(
    scheduleCol.doc("w2").update({
      title: "Study (Physics Derivations)",
      startTime: "08:15",
      endTime: "09:45",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Invalid HH:mm time rejected
  await assertFails(
    scheduleCol.doc("w2").update({
      startTime: "25:99",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject redundant @DocumentId `id` key in payload
  await assertFails(
    scheduleCol.doc("w_bad").set({
      id: "w_bad",
      ...validScheduleBlockPayload(ALICE_UID, created),
    })
  );

  // Valid action: switch to custom day mode & create custom schedule block
  await assertSucceeds(
    scheduleCol.doc("c1").set({
      ...validScheduleBlockPayload(ALICE_UID, created),
      dayMode: "custom",
      title: "Extra Study Marathon Sprint",
    })
  );

  // Invalid dayMode rejected
  await assertFails(
    scheduleCol.doc("c_bad").set({
      ...validScheduleBlockPayload(ALICE_UID, created),
      dayMode: "holiday",
    })
  );

  // Delete succeeds
  await assertSucceeds(scheduleCol.doc("w2").delete());
  await assertSucceeds(scheduleCol.doc("c1").delete());
});

test("Owner can create, list, and delete scratch strokes; updates are denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const strokesCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("scratchStrokes");

  await assertSucceeds(strokesCol.get());
  await assertSucceeds(strokesCol.doc("stroke_1").set(validStrokePayload(ALICE_UID)));

  // Strokes are immutable
  await assertFails(strokesCol.doc("stroke_1").update({ strokeWidth: 10 }));

  // Delete (undo / clear) succeeds
  await assertSucceeds(strokesCol.doc("stroke_1").delete());
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("state")
      .doc("tracker")
      .set(validTrackerPayload(ALICE_UID));
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("schedule")
      .doc("w1")
      .set(validScheduleBlockPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("state").doc("tracker").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("state")
      .doc("tracker")
      .update({ streakCount: 99, updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("schedule").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("schedule").doc("w1").delete()
  );
});
