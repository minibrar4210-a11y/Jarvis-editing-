const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_creator_123";
const BOB_UID = "bob_creator_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validUserProfilePayload(uid, now) {
  return {
    userId: uid,
    displayName: "Alice Editor",
    handle: "@alice_edits",
    email: "alice@example.com",
    photoUrl: "https://example.com/alice.png",
    proPreviewEnabled: false,
    createdAt: now,
    updatedAt: now,
  };
}

function validCloudProjectPayload(uid, now, overrides = {}) {
  return {
    userId: uid,
    name: "Cyberpunk Reel Cut",
    aspectRatioId: "9:16",
    targetFps: 30,
    targetResolutionId: "1080p",
    filterPresetId: "cyber_neon",
    colorAdjustments: {
      brightness: 0.05,
      contrast: 1.2,
      saturation: 1.3,
    },
    clips: [
      {
        clipId: "clip_1",
        uriString: "content://media/picker/0/video/101",
        displayName: "clip_1.mp4",
        mediaType: "VIDEO",
        originalDurationMs: 12000,
        trimStartMs: 0,
        trimEndMs: 8000,
        width: 1080,
        height: 1920,
        speed: 1.0,
        rotationDegrees: 0,
        flipHorizontal: false,
        cropModeId: "fit",
        reversed: false,
        volume: 1.0,
        transitionAfterId: "cross_dissolve",
      },
    ],
    audioTracks: [
      {
        trackId: "audio_1",
        uriString: "file:///cache/audio/neon_pulse.wav",
        title: "Neon Pulse 128 BPM",
        durationMs: 15000,
        startOnTimelineMs: 0,
        volume: 0.8,
        muted: false,
        synthesized: true,
      },
    ],
    textOverlays: [
      {
        overlayId: "txt_1",
        text: "JARVIS STUDIO",
        fontId: "orbitron",
        colorHex: 4278255615,
        backgroundHex: 2567309067,
        fontSizeSp: 24,
        startMs: 0,
        endMs: 4000,
        normalizedX: 0.5,
        normalizedY: 0.78,
        subtitle: false,
        hasGlow: true,
      },
    ],
    stickers: [],
    beatMarkersMs: [0, 468, 937, 1406],
    totalDurationMs: 8000,
    draftAutoSaved: true,
    clientCreatedAtMs: Date.now() - 5000,
    clientUpdatedAtMs: Date.now() - 1000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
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

// --- UNAUTHENTICATED ACCESS DENIAL ---

test("Unauthenticated user cannot read or write profiles or projects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .set(validUserProfilePayload(ALICE_UID, past))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_unauth")
      .set(validCloudProjectPayload(ALICE_UID, past))
  );
});

// --- USER PROFILE SECURITY & VALIDATION ---

test("Authenticated owner can create and update their own UserProfile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .set(validUserProfilePayload(ALICE_UID, created))
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Partial update preserves immutable userId and createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Pro",
      handle: "@alice_pro",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating createdAt or adding unexpected keys
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("User listing and cross-user profile access are denied", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .set(validUserProfilePayload(BOB_UID, past));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

// --- CLOUD PROJECT CRUD, QUERY ALIGNMENT & VALIDATION ---

test("Authenticated owner can create, list, update, and delete CloudProject", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const projectRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("projects")
    .doc("550e8400-e29b-41d4-a716-446655440000");

  // Listing empty subcollection must succeed (no existing() read in allow list)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );

  // Create matching Kotlin toCreateMap() (no `id` key)
  await assertSucceeds(
    projectRef.set(validCloudProjectPayload(ALICE_UID, created))
  );

  // List & orderBy matching Kotlin repository snapshot query
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .orderBy("clientUpdatedAtMs", "desc")
      .get()
  );

  // Partial update matching Kotlin toUpdateMap()
  await assertSucceeds(
    projectRef.update({
      name: "Cyberpunk Reel Cut v2",
      targetFps: 60,
      clientUpdatedAtMs: Date.now(),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Delete own project
  await assertSucceeds(projectRef.delete());
});

test("Rejects @DocumentId id key, future timestamps, invalid enums, and immutable mutation on CloudProject", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const projectsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("projects");

  // Extra `id` key rejected
  await assertFails(
    projectsCol.doc("proj_extra_id").set({
      id: "proj_extra_id",
      ...validCloudProjectPayload(ALICE_UID, created),
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    projectsCol
      .doc("proj_future_ts")
      .set(validCloudProjectPayload(ALICE_UID, new Date(Date.now() + 60000)))
  );

  // Invalid aspect ratio enum rejected
  await assertFails(
    projectsCol
      .doc("proj_bad_ratio")
      .set(
        validCloudProjectPayload(ALICE_UID, created, { aspectRatioId: "4:3" })
      )
  );

  // Invalid FPS out of bounds rejected
  await assertFails(
    projectsCol
      .doc("proj_bad_fps")
      .set(validCloudProjectPayload(ALICE_UID, created, { targetFps: 240 }))
  );

  // Immutable clientCreatedAtMs mutation rejected
  await assertSucceeds(
    projectsCol
      .doc("proj_immutable_test")
      .set(validCloudProjectPayload(ALICE_UID, created))
  );
  await assertFails(
    projectsCol.doc("proj_immutable_test").update({
      clientCreatedAtMs: 12345,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user access to another creator's projects is strictly denied", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("projects")
      .doc("bob_proj_1")
      .set(validCloudProjectPayload(BOB_UID, past));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobProjects = aliceDb
    .collection("users")
    .doc(BOB_UID)
    .collection("projects");

  await assertFails(bobProjects.get());
  await assertFails(bobProjects.doc("bob_proj_1").get());
  await assertFails(
    bobProjects.doc("bob_proj_1").update({
      name: "Stolen Project",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobProjects.doc("bob_proj_1").delete());
  await assertFails(
    bobProjects.doc("injected_proj").set(validCloudProjectPayload(BOB_UID, past))
  );
});

test("Unmatched collections are denied by default catch-all rule", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("secrets").doc("k1").get());
  await assertFails(aliceDb.collection("secrets").doc("k1").set({ key: "x" }));
});
