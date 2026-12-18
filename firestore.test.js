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
const ADMIN_UID = "admin_789";
const ADMIN_EMAIL = "sahid50534@gmail.com";
const DEVICE_ID = "dev_alice_01";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("devices").where("userId", "==", ALICE_UID).get());
  await assertFails(unauth.collection("permissions").where("userId", "==", ALICE_UID).get());
  await assertFails(unauth.collection("shared_media").where("userId", "==", ALICE_UID).get());
  await assertFails(unauth.collection("shared_files").where("userId", "==", ALICE_UID).get());
  await assertFails(unauth.collection("shared_contacts").where("userId", "==", ALICE_UID).get());
  await assertFails(unauth.collection("access_logs").where("userId", "==", ALICE_UID).get());
  await assertFails(unauth.collection("notifications").where("userId", "==", ALICE_UID).get());
});

test("User profile creation, update, cross-user denial, and privilege escalation prevention", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = pastTime();

  // Valid create (no @DocumentId id field)
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      phoneVerified: false,
      emailVerified: true,
      role: "user",
      accountStatus: "active",
      permissionCompletionPct: 22,
      deviceCount: 1,
      lastLoginAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject self-assigned admin role on create
  await assertFails(
    bob.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      email: "bob@example.com",
      displayName: "Bob",
      phoneVerified: false,
      emailVerified: true,
      role: "admin",
      accountStatus: "active",
      permissionCompletionPct: 0,
      deviceCount: 0,
      lastLoginAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject ghost field / @DocumentId id key
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: pastTime(500),
    })
  );

  // Valid partial update
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      permissionCompletionPct: 55,
      updatedAt: pastTime(500),
    })
  );

  // Cross-user read & write fail
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: pastTime(500) }));
});

test("Verified Admin can list users and suspend accounts, while unverified admin email spoof fails", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const t = pastTime(5000);
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      phoneVerified: false,
      emailVerified: true,
      role: "user",
      accountStatus: "active",
      permissionCompletionPct: 33,
      deviceCount: 1,
      lastLoginAt: t,
      createdAt: t,
      updatedAt: t,
    });
  });

  // Spoofed unverified admin email fails
  const spoofAdmin = testEnv.authenticatedContext("spoof_1", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  await assertFails(spoofAdmin.collection("users").get());
  await assertFails(spoofAdmin.collection("users").doc(ALICE_UID).update({ accountStatus: "suspended", updatedAt: pastTime() }));

  // Verified admin succeeds
  const admin = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  await assertSucceeds(admin.collection("users").get());
  await assertSucceeds(admin.collection("users").doc(ALICE_UID).update({ accountStatus: "suspended", updatedAt: pastTime() }));
});

test("Devices, Permissions, Consents, Shared Media/Files/Contacts, Logs, Notifications parity", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const admin = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const t = pastTime(3000);

  // Device create & scoped query
  await assertSucceeds(
    alice.collection("devices").doc(DEVICE_ID).set({
      userId: ALICE_UID,
      deviceName: "Pixel 9 Pro",
      manufacturer: "Google",
      model: "Pixel 9 Pro",
      androidVersion: "15",
      appVersion: "1.0",
      availableStorageBytes: 64000000000,
      totalStorageBytes: 128000000000,
      batteryLevel: 88,
      charging: true,
      networkType: "Wi-Fi",
      registrationStatus: "active",
      locationSharingActive: false,
      lastActiveAt: t,
      createdAt: t,
      updatedAt: t,
    })
  );
  await assertSucceeds(alice.collection("devices").where("userId", "==", ALICE_UID).get());
  await assertFails(bob.collection("devices").get());

  // Permission create, owner update, admin can ONLY revoke (cannot silently grant)
  const permId = `${ALICE_UID}_${DEVICE_ID}_camera`;
  await assertSucceeds(
    alice.collection("permissions").doc(permId).set({
      userId: ALICE_UID,
      deviceId: DEVICE_ID,
      permissionKey: "camera",
      permissionName: "Camera",
      purpose: "Scan security badges when explicitly triggered by user",
      status: "granted",
      sharedWithAdmin: true,
      lastUpdatedAt: t,
      createdAt: t,
      updatedAt: t,
    })
  );
  await assertFails(
    admin.collection("permissions").doc(permId).update({
      status: "granted",
      sharedWithAdmin: true,
      lastUpdatedAt: pastTime(500),
      updatedAt: pastTime(500),
    })
  );
  await assertSucceeds(
    admin.collection("permissions").doc(permId).update({
      status: "revoked",
      sharedWithAdmin: false,
      lastUpdatedAt: pastTime(500),
      updatedAt: pastTime(500),
    })
  );

  // Shared media, files, contacts, consents, logs, notifications
  await assertSucceeds(
    alice.collection("shared_media").doc("media_1").set({
      userId: ALICE_UID,
      deviceId: DEVICE_ID,
      mediaType: "photo",
      fileName: "badge_photo.jpg",
      mimeType: "image/jpeg",
      sizeBytes: 20480,
      thumbnailBase64: "dGVzdA==",
      checksumSha256: "abc123",
      status: "active",
      createdAt: t,
      updatedAt: t,
    })
  );
  await assertSucceeds(
    admin.collection("shared_media").doc("media_1").update({
      status: "removed_by_admin",
      updatedAt: pastTime(400),
    })
  );

  await assertSucceeds(
    alice.collection("shared_files").doc("file_1").set({
      userId: ALICE_UID,
      deviceId: DEVICE_ID,
      fileName: "compliance.pdf",
      mimeType: "application/pdf",
      sizeBytes: 102400,
      previewText: "Compliance document preview",
      checksumSha256: "def456",
      folder: false,
      status: "active",
      createdAt: t,
      updatedAt: t,
    })
  );

  await assertSucceeds(
    alice.collection("shared_contacts").doc("contact_1").set({
      userId: ALICE_UID,
      deviceId: DEVICE_ID,
      contactName: "Security Desk",
      phoneNumber: "+15551234567",
      email: "desk@example.com",
      status: "active",
      createdAt: t,
      updatedAt: t,
    })
  );

  await assertSucceeds(
    alice.collection("consents").doc("consent_1").set({
      userId: ALICE_UID,
      deviceId: DEVICE_ID,
      category: "contacts",
      action: "granted",
      purpose: "Share emergency contact",
      grantedToAdmin: true,
      createdAt: t,
    })
  );
  await assertFails(alice.collection("consents").doc("consent_1").update({ action: "revoked" }));

  await assertSucceeds(
    alice.collection("access_logs").doc("log_1").set({
      userId: ALICE_UID,
      actorId: ALICE_UID,
      actorRole: "user",
      eventType: "LOGIN",
      summary: "Signed in via Google",
      details: "Device Pixel 9 Pro",
      createdAt: t,
    })
  );

  await assertSucceeds(
    alice.collection("notifications").doc("notif_1").set({
      userId: ALICE_UID,
      title: "New Device Login",
      message: "Pixel 9 Pro connected to your account",
      category: "login_alert",
      read: false,
      createdAt: t,
      updatedAt: t,
    })
  );
  await assertSucceeds(
    alice.collection("notifications").doc("notif_1").update({
      read: true,
      updatedAt: pastTime(200),
    })
  );

  // Bob cannot list Alice's collections
  await assertFails(bob.collection("shared_media").where("userId", "==", ALICE_UID).get());
  await assertFails(bob.collection("shared_files").where("userId", "==", ALICE_UID).get());
  await assertFails(bob.collection("shared_contacts").where("userId", "==", ALICE_UID).get());
  await assertFails(bob.collection("access_logs").where("userId", "==", ALICE_UID).get());
});
