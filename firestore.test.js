const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_creator_1";
const BOB_UID = "bob_creator_2";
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function validSettings(ts) {
  return {
    languageStyle: "HINGLISH",
    continuousCall: true,
    autoHandoff: true,
    silentMicRestart: true,
    researchVoice: "auto",
    editorVoice: "auto",
    uploadVoice: "auto",
    growthVoice: "auto",
    researchPitch: 1.0,
    editorPitch: 1.1,
    uploadPitch: 0.95,
    growthPitch: 0.9,
    researchRate: 1.05,
    editorRate: 1.1,
    uploadRate: 1.0,
    growthRate: 1.0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validProject(ts) {
  return {
    title: "AI Agent Team Call Setup",
    description: "Live demo of multi-agent YouTube workflow.",
    tags: "ai agents,youtube automation,hindi tech",
    thumbnailIdea: "Split frame with glowing 4-agent squad grid",
    filterPreset: "CINEMA",
    speedFactor: 1.25,
    voiceEffect: "STUDIO",
    pauseCutEnabled: true,
    trimStartMs: 0,
    trimEndMs: 12000,
    status: "READY_FOR_UPLOAD",
    sourceVideoUri: "content://media/picker/123",
    exportedVideoPath: "",
    youtubeVideoId: "",
    aiScore: 88,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated users are denied all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(db.collection(`users/${ALICE_UID}/settings`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/messages`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/channelAudits`).get());
  await assertFails(db.doc(`users/${ALICE_UID}/settings/studio`).set(validSettings(ts)));
});

test("Owner can read/write/update studio settings; invalid values and cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/settings/studio`).set(validSettings(ts)));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/studio`).update({
      languageStyle: "HINDI",
      researchPitch: 1.2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field & invalid language style rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/studio`).update({
      languageStyle: "INVALID_STYLE",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/studio2`).set({
      ...validSettings(ts),
      id: "studio2",
    })
  );
  // Future timestamp rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/studio_future`).set(validSettings(new Date(Date.now() + 60000)))
  );
  // Cross-user rejected
  await assertFails(bobDb.doc(`users/${ALICE_UID}/settings/studio`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/settings/studio`).update({ languageStyle: "URDU_MIX", updatedAt: ts }));
});

test("Owner messages support create, list, delete; reject updates and invalid role", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/messages`).doc("msg_1").set({
      agentRole: "RESEARCH",
      text: "Bhai AI agents topic abhi trending hai!",
      handoffTo: "EDITOR",
      sessionId: "session_1",
      createdAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/messages`).get());
  await assertFails(aliceDb.collection(`users/${ALICE_UID}/messages`).doc("msg_1").update({ text: "tampered" }));
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/messages`).doc("msg_bad").set({
      agentRole: "HACKER",
      text: "bad",
      handoffTo: "",
      sessionId: "session_1",
      createdAt: ts,
    })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/messages`).get());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/messages`).doc("msg_1").delete());
});

test("Owner video projects and channel audits support valid CRUD and reject tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/projects/proj_1`).set(validProject(ts)));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1`).update({
      status: "UPLOADED",
      youtubeVideoId: "dQw4w9WgXcQ",
      aiScore: 95,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1`).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1`).update({
      speedFactor: 9.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/projects/proj_1`).get());

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/channelAudits/audit_1`).set({
      videoId: "abc123",
      currentTitle: "My video",
      suggestedTitle: "How I Built 4 AI Agents in 10 Min",
      suggestedDescription: "Full breakdown",
      suggestedTags: "ai,agents",
      thumbnailTip: "High contrast text + neon border",
      rating: 72,
      verdict: "Title can be stronger",
      growthTips: "Hook viewers in first 3 seconds",
      createdAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/channelAudits`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/channelAudits`).get());
});
