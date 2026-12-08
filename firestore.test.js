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
const CHARLIE_UID = "charlie_uid_789";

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

test("Unauthenticated users cannot read or write profiles, chats, or calls", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("invites").doc("CX1234").get());
  await assertFails(unauth.collection("chats").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("calls").where("memberUids", "array-contains", ALICE_UID).get());
});

test("User profile & invite code lookup obey PII isolation and no list scraping", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      phoneNumber: "+1 415 555 0101",
      about: "Online",
      connectCode: "CXALICE1",
      online: true,
      lastSeenMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot read Alice's private user document (PII isolation)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // Alice publishes exact invite code lookup card (no PII)
  await assertSucceeds(
    aliceDb.collection("invites").doc("CXALICE1").set({
      uid: ALICE_UID,
      displayName: "Alice",
      connectCode: "CXALICE1",
      about: "Online",
      avatarColorHex: 0x10B981,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can get exact invite doc, but CANNOT list/scrape all invites
  await assertSucceeds(bobDb.collection("invites").doc("CXALICE1").get());
  await assertFails(bobDb.collection("invites").get());

  // Bob adds Alice to his scoped contacts subcollection
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("contacts").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      connectCode: "CXALICE1",
      about: "Online",
      avatarColorHex: 0x10B981,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice cannot read Bob's contacts subcollection
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("contacts").get());
});

test("Real-time 1-to-1 chat & messages work for participants and block outsiders", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 2000);
  const chatId = `dm_${ALICE_UID}_${BOB_UID}`;

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      title: "Direct Chat",
      groupChat: false,
      memberUids: [ALICE_UID, BOB_UID],
      participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      lastMessagePreview: "Hey Bob!",
      lastMessageSenderId: ALICE_UID,
      createdBy: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered Kotlin query succeeds for Alice and Bob; unfiltered fails; Charlie denied
  await assertSucceeds(aliceDb.collection("chats").where("memberUids", "array-contains", ALICE_UID).get());
  await assertSucceeds(bobDb.collection("chats").where("memberUids", "array-contains", BOB_UID).get());
  await assertFails(aliceDb.collection("chats").get());
  await assertFails(charlieDb.collection("chats").doc(chatId).get());

  // Alice sends a message
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "TEXT",
      textContent: "Hey Bob!",
      fileSizeBytes: 0,
      voiceDurationSec: 0,
      status: "SENT",
      readByUids: [ALICE_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob reads messages and marks as READ
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").update({
      status: "READ",
      readByUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob CANNOT tamper with Alice's message textContent
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").update({
      textContent: "Tampered text",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Charlie cannot read or send messages in Alice/Bob's chat
  await assertFails(charlieDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").get());
});

test("WebRTC call signaling & ICE candidates work for participants and lock after ENDED", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 2000);
  const callId = "call_101";

  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).set({
      callerId: ALICE_UID,
      callerName: "Alice",
      calleeId: BOB_UID,
      calleeName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      videoCall: true,
      status: "RINGING",
      offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob queries incoming calls
  await assertSucceeds(bobDb.collection("calls").where("memberUids", "array-contains", BOB_UID).get());
  await assertFails(charlieDb.collection("calls").doc(callId).get());

  // Bob accepts with answer SDP
  await assertSucceeds(
    bobDb.collection("calls").doc(callId).update({
      status: "ACCEPTED",
      answerSdp: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\n",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // ICE candidates exchange
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).collection("candidates").doc("cand_1").set({
      senderId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 UDP 2122252543 192.168.1.2 54321 typ host",
      createdAt: ts,
    })
  );

  // Alice ends call -> terminal state locked
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).update({
      status: "ENDED",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Cannot reopen after ENDED
  await assertFails(
    bobDb.collection("calls").doc(callId).update({
      status: "ACCEPTED",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
