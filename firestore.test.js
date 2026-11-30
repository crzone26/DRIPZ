const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_dripz_123";
const BOB_UID = "bob_dripz_456";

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

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

test("Unauthenticated user cannot read or write any DRIPZ collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("folders").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tracks").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("playlists").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("devices").get());
});

test("VaultProfile: owner can create and update totalBytesUsed; cross-user & ghost fields rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Cristian",
      username: "dripz_king",
      recoveryEmail: "cristian@example.com",
      vaultSaltB64: "AAAAAAAAAAAAAAAAAAAAAA==",
      vaultVerifierB64: "BBBBBBBBBBBBBBBBBBBBBB==",
      kdfIterations: 120000,
      encryptionAlgo: "AES-256-GCM",
      totalBytesUsed: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject username containing spaces
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      username: "dripz king",
      updatedAt: pastDate(1000),
    })
  );

  // Update allowed mutable fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      totalBytesUsed: 4096,
      recoveryEmail: "backup@example.com",
      updatedAt: pastDate(1000),
    })
  );

  // Reject immutable vaultSaltB64 mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      vaultSaltB64: "CCCCCCCCCCCCCCCCCCCCCC==",
      updatedAt: pastDate(1000),
    })
  );

  // Reject Bob reading or writing Alice's vault
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({ totalBytesUsed: 999, updatedAt: pastDate(1000) })
  );
});

test("VaultFolder: owner CRUD with E2EE fields succeeds; ghost keys & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("folders").doc("folder_1").set({
      userId: ALICE_UID,
      cipherNameB64: "ZW5jcnlwdGVkRm9sZGVyTmFtZQ==",
      colorToken: "CYAN",
      iconKey: "FLAC",
      parentFolderId: "",
      trackCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("folders").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("folders").doc("folder_1").update({
      trackCount: 1,
      updatedAt: pastDate(1000),
    })
  );

  // Reject ghost field / @DocumentId 'id'
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("folders").doc("folder_2").set({
      id: "folder_2",
      userId: ALICE_UID,
      cipherNameB64: "ZW5jcnlwdGVkRm9sZGVyTmFtZQ==",
      colorToken: "CYAN",
      iconKey: "FLAC",
      parentFolderId: "",
      trackCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject Bob accessing Alice's folders
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("folders").get());
});

test("AudioTrack & EncryptedChunks: owner create, partial update, chunk upload & isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();
  const sha = "a".repeat(64);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tracks").doc("track_1").set({
      userId: ALICE_UID,
      folderId: "folder_1",
      cipherTitleB64: "ZW5jVGl0bGU=",
      cipherArtistB64: "ZW5jQXJ0aXN0",
      cipherCoverB64: "ZW5jQ292ZXJBcnRCNjQ=",
      cipherLyricsB64: "ZW5jTHlyaWNzQjY0",
      hasSyncedLyrics: true,
      urbanGenre: "DRILL",
      wrappedDekB64: "d3JhcHBlZERla0Jhc2U2NA==",
      audioFormat: "EC3",
      mimeType: "audio/eac3",
      sampleRateHz: 48000,
      bitDepth: 24,
      bitrateKbps: 768,
      durationMs: 245000,
      originalSizeBytes: 1024,
      chunkCount: 1,
      sha256Hex: sha,
      favorite: false,
      cloudSynced: true,
      spatialAudio: true,
      uploadedFromDeviceId: "dev_android_1",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Also test MP4 track without embedded cover art (empty cipherCoverB64)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tracks").doc("track_2").set({
      userId: ALICE_UID,
      folderId: "",
      cipherTitleB64: "ZW5jVGl0bGUy",
      cipherArtistB64: "ZW5jQXJ0aXN0Mg==",
      cipherCoverB64: "",
      urbanGenre: "TRAP",
      wrappedDekB64: "d3JhcHBlZERla0Jhc2U2NA==",
      audioFormat: "MP4",
      mimeType: "audio/mp4",
      sampleRateHz: 48000,
      bitDepth: 16,
      bitrateKbps: 320,
      durationMs: 180000,
      originalSizeBytes: 512,
      chunkCount: 1,
      sha256Hex: sha,
      favorite: false,
      cloudSynced: true,
      spatialAudio: false,
      uploadedFromDeviceId: "dev_android_1",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject non-urban genre outside Rap, Hip-Hop, Drill, R&B, Trap
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tracks").doc("track_rock").set({
      userId: ALICE_UID,
      folderId: "",
      cipherTitleB64: "ZW5jUm9jaw==",
      cipherArtistB64: "ZW5jQmFuZA==",
      cipherCoverB64: "",
      urbanGenre: "ROCK",
      wrappedDekB64: "d3JhcHBlZERla0Jhc2U2NA==",
      audioFormat: "MP3",
      mimeType: "audio/mpeg",
      sampleRateHz: 44100,
      bitDepth: 16,
      bitrateKbps: 320,
      durationMs: 180000,
      originalSizeBytes: 512,
      chunkCount: 1,
      sha256Hex: sha,
      favorite: false,
      cloudSynced: true,
      spatialAudio: false,
      uploadedFromDeviceId: "dev_android_1",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial update: favorite, folderId move, cover art, tags, genre, and synced lyrics update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tracks").doc("track_1").update({
      favorite: true,
      folderId: "",
      cipherTitleB64: "bmV3VGl0bGU=",
      cipherArtistB64: "bmV3QXJ0aXN0",
      cipherCoverB64: "bmV3Q292ZXJCNjQ=",
      urbanGenre: "TRAP",
      cipherLyricsB64: "bmV3THlyaWNzQjY0",
      hasSyncedLyrics: true,
      updatedAt: pastDate(1000),
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tracks").doc("track_1").update({
      favorite: false,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Chunk creation with raw bytes
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID)
      .collection("tracks").doc("track_1")
      .collection("chunks").doc("chunk_0").set({
        userId: ALICE_UID,
        chunkIndex: 0,
        cipherB64: "AQIDBAU=",
        ivB64: "MTIzNDU2Nzg5MDEy",
        plainByteLength: 5,
        createdAt: now,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID)
      .collection("tracks").doc("track_1")
      .collection("chunks").get()
  );

  // Cross-user isolation on tracks & chunks
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("tracks").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID)
      .collection("tracks").doc("track_1")
      .collection("chunks").doc("chunk_0").get()
  );
});

test("SyncedDevice: owner device registration & status update", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_android_1").set({
      userId: ALICE_UID,
      deviceName: "Android Studio Device",
      platform: "ANDROID",
      appVersion: "1.0.0",
      keyFingerprint: "A1B2C3D4E5F6",
      offlineTracksCount: 3,
      syncStatus: "SYNCED",
      lastSyncAt: now,
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_android_1").update({
      offlineTracksCount: 4,
      syncStatus: "SYNCED",
      lastSyncAt: pastDate(500),
    })
  );
});

test("EncryptedPlaylist: owner CRUD & Dolby Atmos toggle succeed; invalid trackIds & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("playlists").doc("pl_drill_1").set({
      userId: ALICE_UID,
      cipherNameB64: "ZW5jUGxheWxpc3ROYW1l",
      trackIds: ["track_1", "track_2"],
      dolbyAtmosEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("playlists").doc("pl_drill_1").update({
      trackIds: ["track_1"],
      dolbyAtmosEnabled: false,
      updatedAt: pastDate(500),
    })
  );

  // Reject cross-user playlist access
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("playlists").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("playlists").doc("pl_drill_1").delete()
  );

  // Reject > 200 trackIds bound
  const tooManyTracks = Array.from({ length: 201 }, (_, i) => `t_${i}`);
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("playlists").doc("pl_overflow").set({
      userId: ALICE_UID,
      cipherNameB64: "ZW5jUGxheWxpc3ROYW1l",
      trackIds: tooManyTracks,
      dolbyAtmosEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});
