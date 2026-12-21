const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const EVE_UID = "eve_999";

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

test("Unauthenticated user: cannot read users profile", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
});

test("Authenticated user: Alice can create and read her own profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set({
    uid: ALICE_UID,
    displayName: "Alice",
    username: "alice",
    usernameNormalized: "alice",
    createdAt: Date.now()
  }));

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
});

test("Authenticated user: Bob cannot update Alice's profile", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      createdAt: Date.now()
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({
    displayName: "Hacked Alice"
  }));
});

test("Authenticated user: Alice can create a conversation she belongs to", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("conversations").doc("conv_alice_bob").set({
    id: "conv_alice_bob",
    title: "Alice & Bob",
    isGroup: false,
    memberUids: [ALICE_UID, BOB_UID],
    visibleFor: [ALICE_UID, BOB_UID],
    lastMessageTimestamp: Date.now()
  }));
});

test("Authenticated user: Alice can list conversations matching visibleFor array-contains", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("conversations").doc("conv_alice_bob").set({
      id: "conv_alice_bob",
      memberUids: [ALICE_UID, BOB_UID],
      visibleFor: [ALICE_UID, BOB_UID],
      lastMessageTimestamp: Date.now()
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("conversations").where("visibleFor", "array-contains", ALICE_UID).get()
  );
});

test("Authenticated user: Bob can send message and list messages in conversation", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("conversations").doc("conv_alice_bob").set({
      id: "conv_alice_bob",
      memberUids: [ALICE_UID, BOB_UID],
      visibleFor: [ALICE_UID, BOB_UID]
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertSucceeds(bobDb.collection("conversations").doc("conv_alice_bob").collection("messages").doc("msg_1").set({
    senderUid: BOB_UID,
    senderName: "Bob",
    text: "Hello Alice",
    timestamp: Date.now(),
    isEncrypted: false
  }));

  // List messages inside conversation
  await assertSucceeds(bobDb.collection("conversations").doc("conv_alice_bob").collection("messages").get());

  // List typing inside conversation
  await assertSucceeds(bobDb.collection("conversations").doc("conv_alice_bob").collection("typing").get());
});

test("Unauthenticated user: cannot read conversation or messages", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("conversations").doc("conv_alice_bob").set({
      id: "conv_alice_bob",
      memberUids: [ALICE_UID, BOB_UID],
      visibleFor: [ALICE_UID, BOB_UID]
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("conversations").doc("conv_alice_bob").get());
  await assertFails(unauthDb.collection("conversations").doc("conv_alice_bob").collection("messages").get());
});

// Seed a private Alice<->Bob conversation with one message and typing status
async function seedAliceBobChat() {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("conversations").doc("conv_alice_bob").set({
      id: "conv_alice_bob",
      title: "Alice & Bob",
      isGroup: false,
      memberUids: [ALICE_UID, BOB_UID],
      visibleFor: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      lastMessageTimestamp: Date.now()
    });
    await db.collection("conversations").doc("conv_alice_bob").collection("messages").doc("msg_1").set({
      senderUid: BOB_UID,
      senderName: "Bob",
      text: "private secret",
      timestamp: Date.now()
    });
    await db.collection("conversations").doc("conv_alice_bob").collection("typing").doc(BOB_UID).set({
      isTyping: true,
      updatedAt: Date.now()
    });
  });
}

test("Outsider cannot read a private conversation, its messages, or typing status", async () => {
  await seedAliceBobChat();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();

  await assertFails(eveDb.collection("conversations").doc("conv_alice_bob").get());
  await assertFails(eveDb.collection("conversations").doc("conv_alice_bob").collection("messages").get());
  await assertFails(eveDb.collection("conversations").doc("conv_alice_bob").collection("messages").doc("msg_1").get());
  await assertFails(eveDb.collection("conversations").doc("conv_alice_bob").collection("typing").get());
});

test("Outsider cannot write messages, typing, or conversation metadata", async () => {
  await seedAliceBobChat();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const convRef = eveDb.collection("conversations").doc("conv_alice_bob");

  await assertFails(convRef.collection("messages").doc("eve_msg_1").set({
    senderUid: EVE_UID,
    senderName: "Eve",
    text: "injected",
    timestamp: Date.now()
  }));
  await assertFails(convRef.collection("typing").doc(EVE_UID).set({
    isTyping: true,
    updatedAt: Date.now()
  }));
  await assertFails(convRef.update({ title: "Pwned" }));
  await assertFails(convRef.collection("messages").doc("msg_1").update({ text: "tampered" }));
  await assertFails(convRef.collection("messages").doc("msg_1").delete());
  await assertFails(convRef.delete());
});

test("User cannot write another user's presence", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("status").doc("presence").set({
      isOnline: true,
      lastSeen: Date.now()
    })
  );
});

test("Member cannot spoof another sender's uid when sending a message", async () => {
  await seedAliceBobChat();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const messages = bobDb.collection("conversations").doc("conv_alice_bob").collection("messages");

  await assertFails(messages.doc("spoofed").set({
    senderUid: ALICE_UID,
    senderName: "Alice",
    text: "sent as Alice",
    timestamp: Date.now()
  }));

  await assertSucceeds(messages.doc("real_bob_msg").set({
    senderUid: BOB_UID,
    senderName: "Bob",
    text: "from Bob",
    timestamp: Date.now()
  }));
});

test("Member can react to any message but cannot edit another member's message", async () => {
  await seedAliceBobChat();
  const aliceMsg = testEnv.authenticatedContext(ALICE_UID).firestore()
    .collection("conversations").doc("conv_alice_bob").collection("messages").doc("msg_1");
  const bobMsg = testEnv.authenticatedContext(BOB_UID).firestore()
    .collection("conversations").doc("conv_alice_bob").collection("messages").doc("msg_1");

  await assertFails(aliceMsg.update({ text: "tampered" }));
  await assertSucceeds(aliceMsg.update({ reaction: "👍" }));
  await assertSucceeds(bobMsg.update({ text: "edited by Bob", isEdited: true }));
});

test("Creating a conversation requires the creator to be a member", async () => {
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();

  await assertFails(eveDb.collection("conversations").doc("conv_alice_bob").set({
    id: "conv_alice_bob",
    memberUids: [ALICE_UID, BOB_UID],
    visibleFor: [ALICE_UID, BOB_UID],
    lastMessageTimestamp: Date.now()
  }));

  await assertSucceeds(eveDb.collection("conversations").doc("conv_eve_bob").set({
    id: "conv_eve_bob",
    memberUids: [EVE_UID, BOB_UID],
    visibleFor: [EVE_UID, BOB_UID],
    lastMessageTimestamp: Date.now()
  }));
});

test("Member can leave a group by updating memberUids and read state", async () => {
  await seedAliceBobChat();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const convRef = aliceDb.collection("conversations").doc("conv_alice_bob");

  await assertSucceeds(convRef.set({
    lastReadTimestamps: { [ALICE_UID]: Date.now() }
  }, { merge: true }));
  await assertSucceeds(convRef.update({
    memberUids: [BOB_UID],
    visibleFor: [BOB_UID],
    memberNames: { [BOB_UID]: "Bob" }
  }));

  // After leaving, Alice can no longer read the conversation
  await assertFails(convRef.get());
});

test("Private profile fields are stored in owner-only subcollection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const aliceRef = aliceDb.collection("users").doc(ALICE_UID);
  const alicePrivate = aliceRef.collection("private").doc("profile");

  // Public user doc cannot carry private fields
  await assertFails(aliceRef.set({
    uid: ALICE_UID,
    displayName: "Alice",
    email: "alice@example.com"
  }));

  await assertSucceeds(aliceRef.set({
    uid: ALICE_UID,
    displayName: "Alice"
  }));

  await assertSucceeds(alicePrivate.set({
    email: "alice@example.com",
    phoneNumber: "+8801000000000",
    blockedUsers: [BOB_UID]
  }));
  await assertSucceeds(alicePrivate.get());

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const bobAlicePrivate = bobDb.collection("users").doc(ALICE_UID).collection("private");
  await assertFails(bobAlicePrivate.doc("profile").get());
  await assertFails(bobAlicePrivate.get());
  await assertFails(bobAlicePrivate.doc("profile").set({
    email: "hacked@example.com"
  }));
  await assertFails(bobAlicePrivate.doc("profile").delete());
});

test("Existing public doc with legacy private fields must have them removed on update", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      phoneNumber: "+8801000000000",
      blockedUsers: [BOB_UID]
    });
  });

  const aliceRef = testEnv.authenticatedContext(ALICE_UID).firestore()
    .collection("users").doc(ALICE_UID);

  // Keeping a legacy private field in the resulting document is rejected
  await assertFails(aliceRef.update({ displayName: "Alice 2" }));
});

const GROUP_ID = "group_alice_bob_eve";

async function seedGroupChat() {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("conversations").doc(GROUP_ID).set({
      id: GROUP_ID,
      title: "Test Group",
      isGroup: true,
      category: "Groups",
      memberUids: [ALICE_UID, BOB_UID, EVE_UID],
      visibleFor: [ALICE_UID, BOB_UID, EVE_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob", [EVE_UID]: "Eve" },
      groupAdminUids: [ALICE_UID],
      lastMessageTimestamp: Date.now()
    });
  });
}

test("Group admin can rename group and manage members; non-admin cannot", async () => {
  await seedGroupChat();
  const aliceRef = testEnv.authenticatedContext(ALICE_UID).firestore()
    .collection("conversations").doc(GROUP_ID);
  const bobRef = testEnv.authenticatedContext(BOB_UID).firestore()
    .collection("conversations").doc(GROUP_ID);

  // Non-admin cannot rename, add, remove, promote, or change another member's name
  await assertFails(bobRef.update({ title: "Hijacked" }));
  await assertFails(bobRef.update({ memberUids: [ALICE_UID, BOB_UID] }));
  await assertFails(bobRef.update({ memberUids: [ALICE_UID, BOB_UID, EVE_UID, "mallory"] }));
  await assertFails(bobRef.update({ groupAdminUids: [ALICE_UID, BOB_UID] }));
  await assertFails(bobRef.update({ memberNames: { [ALICE_UID]: "Hacked" } }));

  // Non-admin can update read state and their own member name
  await assertSucceeds(bobRef.update({ lastReadTimestamps: { [BOB_UID]: Date.now() } }));
  await assertSucceeds(bobRef.update({
    memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bobby", [EVE_UID]: "Eve" }
  }));

  // Admin can rename and remove a member
  await assertSucceeds(aliceRef.update({ title: "Renamed Group" }));
  await assertSucceeds(aliceRef.update({
    memberUids: [ALICE_UID, EVE_UID],
    visibleFor: [ALICE_UID, EVE_UID],
    memberNames: { [ALICE_UID]: "Alice", [EVE_UID]: "Eve" },
    groupAdminUids: [ALICE_UID]
  }));

  // Removed Bob can no longer read the group
  await assertFails(bobRef.get());
});

test("Non-admin member can leave group only as themselves", async () => {
  await seedGroupChat();
  const bobRef = testEnv.authenticatedContext(BOB_UID).firestore()
    .collection("conversations").doc(GROUP_ID);

  // Cannot remove another member while "leaving"
  await assertFails(bobRef.update({
    memberUids: [ALICE_UID],
    visibleFor: [ALICE_UID],
    memberNames: { [ALICE_UID]: "Alice" }
  }));

  // Leaving without syncing visibleFor is rejected
  await assertFails(bobRef.update({
    memberUids: [ALICE_UID, EVE_UID],
    memberNames: { [ALICE_UID]: "Alice", [EVE_UID]: "Eve" }
  }));

  // Can remove only themselves
  await assertSucceeds(bobRef.update({
    memberUids: [ALICE_UID, EVE_UID],
    visibleFor: [ALICE_UID, EVE_UID],
    memberNames: { [ALICE_UID]: "Alice", [EVE_UID]: "Eve" }
  }));
  await assertFails(bobRef.get());
});

test("Direct conversation membership cannot be hijacked or expanded", async () => {
  await seedAliceBobChat();
  const bobRef = testEnv.authenticatedContext(BOB_UID).firestore()
    .collection("conversations").doc("conv_alice_bob");

  await assertFails(bobRef.update({ memberUids: [ALICE_UID, BOB_UID, EVE_UID] }));
  await assertFails(bobRef.update({ memberUids: [BOB_UID] }));
  await assertFails(bobRef.update({ title: "Renamed DM" }));

  // Normal chat updates still work
  await assertSucceeds(bobRef.update({
    lastMessageText: "Hi",
    lastMessageSenderUid: BOB_UID,
    lastMessageTimestamp: Date.now(),
    lastReadTimestamps: { [BOB_UID]: Date.now() }
  }));

  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  await assertFails(eveDb.collection("conversations").doc("conv_eve_alice_bob").set({
    id: "conv_eve_alice_bob",
    isGroup: false,
    memberUids: [EVE_UID, ALICE_UID, BOB_UID]
  }));
});

test("Blocked user cannot read or send messages or see presence; blocker can read history", async () => {
  await seedAliceBobChat();
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(ALICE_UID).collection("private").doc("profile").set({
      email: "alice@example.com",
      blockedUsers: [BOB_UID]
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceMsg = aliceDb.collection("conversations").doc("conv_alice_bob").collection("messages");
  const bobMsg = bobDb.collection("conversations").doc("conv_alice_bob").collection("messages");

  // Blocked Bob cannot read messages, send, react, type, or see Alice's presence
  await assertFails(bobMsg.get());
  await assertFails(bobMsg.doc("msg_1").get());
  await assertFails(bobMsg.doc("from_bob").set({
    senderUid: BOB_UID,
    senderName: "Bob",
    text: "still here",
    timestamp: Date.now()
  }));
  await assertFails(bobMsg.doc("msg_1").update({ reaction: "👍" }));
  await assertFails(bobDb.collection("conversations").doc("conv_alice_bob").collection("typing").doc(BOB_UID).set({
    isTyping: true,
    updatedAt: Date.now()
  }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("status").doc("presence").get());

  // Alice (blocker) can still read history but cannot send while block is active
  await assertSucceeds(aliceMsg.get());
  await assertFails(aliceMsg.doc("from_alice").set({
    senderUid: ALICE_UID,
    senderName: "Alice",
    text: "hello?",
    timestamp: Date.now()
  }));
  await assertSucceeds(aliceDb.collection("users").doc(BOB_UID).collection("status").doc("presence").get());

  // A group chat is not affected by the direct-chat block
  await seedGroupChat();
  await assertSucceeds(bobDb.collection("conversations").doc(GROUP_ID).collection("messages").doc("group_msg").set({
    senderUid: BOB_UID,
    senderName: "Bob",
    text: "group still works",
    timestamp: Date.now()
  }));

  // Unblocking restores direct messages
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(ALICE_UID).collection("private").doc("profile").set({
      blockedUsers: []
    });
  });
  await assertSucceeds(bobMsg.doc("after_unblock").set({
    senderUid: BOB_UID,
    senderName: "Bob",
    text: "back",
    timestamp: Date.now()
  }));
});

test("Delete-for-me hides a message only for that user; delete-for-everyone is sender-only", async () => {
  await seedAliceBobChat();
  const aliceMsg = testEnv.authenticatedContext(ALICE_UID).firestore()
    .collection("conversations").doc("conv_alice_bob").collection("messages").doc("msg_1");
  const bobMsg = testEnv.authenticatedContext(BOB_UID).firestore()
    .collection("conversations").doc("conv_alice_bob").collection("messages").doc("msg_1");

  // Non-sender cannot delete the shared document
  await assertFails(aliceMsg.delete());

  // Non-sender can hide it for themselves only
  await assertSucceeds(aliceMsg.update({ deletedFor: [ALICE_UID] }));

  // Cannot hide on behalf of someone else or tamper with existing entries
  await assertFails(aliceMsg.update({ deletedFor: [ALICE_UID, BOB_UID] }));
  await assertFails(aliceMsg.update({ deletedFor: [] }));
  await assertFails(aliceMsg.update({ deletedFor: [ALICE_UID], text: "tampered" }));

  // Sender can still read/delete their own message
  await assertSucceeds(bobMsg.get());
  await assertSucceeds(bobMsg.delete());
});

test("Clear chat and delete chat are per-user state", async () => {
  await seedAliceBobChat();
  const aliceRef = testEnv.authenticatedContext(ALICE_UID).firestore()
    .collection("conversations").doc("conv_alice_bob");
  const bobRef = testEnv.authenticatedContext(BOB_UID).firestore()
    .collection("conversations").doc("conv_alice_bob");

  // Each user can set only their own clear/delete timestamps
  await assertSucceeds(bobRef.update({ clearedAt: { [BOB_UID]: Date.now() } }));
  await assertSucceeds(bobRef.update({ deletedAt: { [BOB_UID]: Date.now() } }));
  await assertFails(aliceRef.update({ clearedAt: { [BOB_UID]: Date.now() } }));
  await assertFails(aliceRef.update({ deletedAt: { [BOB_UID]: Date.now() } }));

  // Shared conversation cannot be deleted, and other member still reads messages
  await assertFails(bobRef.delete());
  await assertSucceeds(aliceRef.collection("messages").get());
  await assertSucceeds(bobRef.get());
});

test("Read receipts and mute/pin flags can only be changed for the caller", async () => {
  await seedAliceBobChat();
  const aliceRef = testEnv.authenticatedContext(ALICE_UID).firestore()
    .collection("conversations").doc("conv_alice_bob");
  const bobRef = testEnv.authenticatedContext(BOB_UID).firestore()
    .collection("conversations").doc("conv_alice_bob");

  // Own read receipt is allowed; changing someone else's is not.
  await assertSucceeds(aliceRef.set({ lastReadTimestamps: { [ALICE_UID]: 100 } }, { merge: true }));
  await assertFails(bobRef.set({ lastReadTimestamps: { [ALICE_UID]: 999 } }, { merge: true }));
  await assertSucceeds(bobRef.set({ lastReadTimestamps: { [BOB_UID]: 200 } }, { merge: true }));

  // Own mute/pin state is allowed; touching another member's entry is not.
  await assertSucceeds(bobRef.update({ mutedBy: [BOB_UID], pinnedBy: [BOB_UID] }));
  await assertFails(bobRef.update({ mutedBy: [BOB_UID, ALICE_UID] }));
  await assertFails(bobRef.update({ pinnedBy: [BOB_UID, ALICE_UID] }));
  await assertFails(aliceRef.update({ mutedBy: [] }));
  await assertFails(aliceRef.update({ pinnedBy: [] }));
  await assertSucceeds(bobRef.update({ mutedBy: [], pinnedBy: [] }));
});

test("Conversation creation validates memberNames keys and group admin membership", async () => {
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const convs = eveDb.collection("conversations");

  // Direct chat: memberNames may only contain actual members.
  await assertFails(convs.doc("conv_bad_names").set({
    id: "conv_bad_names",
    isGroup: false,
    memberUids: [EVE_UID, BOB_UID],
    visibleFor: [EVE_UID, BOB_UID],
    memberNames: { [EVE_UID]: "Eve", [BOB_UID]: "Bob", [ALICE_UID]: "Alice" }
  }));

  // Group: creator must be an admin and admins must be members.
  await assertFails(convs.doc("group_bad_admin").set({
    id: "group_bad_admin",
    isGroup: true,
    category: "Groups",
    memberUids: [EVE_UID, BOB_UID],
    visibleFor: [EVE_UID, BOB_UID],
    memberNames: { [EVE_UID]: "Eve", [BOB_UID]: "Bob" },
    groupAdminUids: [ALICE_UID]
  }));
  await assertFails(convs.doc("group_no_admin").set({
    id: "group_no_admin",
    isGroup: true,
    category: "Groups",
    memberUids: [EVE_UID, BOB_UID],
    visibleFor: [EVE_UID, BOB_UID],
    memberNames: { [EVE_UID]: "Eve", [BOB_UID]: "Bob" },
    groupAdminUids: []
  }));
  // Category "Groups" alone also counts as a group and cannot bypass the admin requirement.
  await assertFails(convs.doc("group_disguised").set({
    id: "group_disguised",
    category: "Groups",
    memberUids: [EVE_UID, BOB_UID],
    visibleFor: [EVE_UID, BOB_UID],
    memberNames: { [EVE_UID]: "Eve", [BOB_UID]: "Bob" }
  }));

  await assertSucceeds(convs.doc("group_valid").set({
    id: "group_valid",
    title: "Valid Group",
    isGroup: true,
    category: "Groups",
    memberUids: [EVE_UID, BOB_UID],
    visibleFor: [EVE_UID, BOB_UID],
    memberNames: { [EVE_UID]: "Eve", [BOB_UID]: "Bob" },
    groupAdminUids: [EVE_UID]
  }));
});

test("Sender edits are limited to text; new messages cannot be pre-hidden", async () => {
  await seedAliceBobChat();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const bobMsg = bobDb.collection("conversations").doc("conv_alice_bob")
    .collection("messages").doc("msg_1");
  const bobMessages = bobDb.collection("conversations").doc("conv_alice_bob").collection("messages");

  await assertFails(bobMsg.update({ timestamp: Date.now() + 5000 }));
  await assertFails(bobMsg.update({ senderUid: ALICE_UID }));
  await assertSucceeds(bobMsg.update({ text: "edited", isEdited: true }));

  await assertFails(bobMessages.doc("pre_hidden").set({
    senderUid: BOB_UID,
    senderName: "Bob",
    text: "hi",
    timestamp: Date.now(),
    deletedFor: [ALICE_UID]
  }));
  await assertSucceeds(bobMessages.doc("normal").set({
    senderUid: BOB_UID,
    senderName: "Bob",
    text: "hi",
    timestamp: Date.now(),
    deletedFor: []
  }));
});

test("Blocked user cannot read conversation metadata or the blocker's profile", async () => {
  await seedAliceBobChat();
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID, displayName: "Alice", isOnline: true
    });
    await db.collection("users").doc(BOB_UID).set({
      uid: BOB_UID, displayName: "Bob", isOnline: true
    });
    await db.collection("users").doc(ALICE_UID).collection("private").doc("profile").set({
      blockedUsers: [BOB_UID]
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Blocked Bob cannot read the conversation document directly.
  await assertFails(bobDb.collection("conversations").doc("conv_alice_bob").get());

  // Blocked Bob cannot read Alice's profile, but can read his own; Alice can read Bob.
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).get());
  await assertSucceeds(aliceDb.collection("users").doc(BOB_UID).get());

  // Blocker Alice can still read the conversation.
  await assertSucceeds(aliceDb.collection("conversations").doc("conv_alice_bob").get());
});

test("Blocked user's conversation list hides the chat, and cannot be restored until unblock", async () => {
  await seedAliceBobChat();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceConv = aliceDb.collection("conversations").doc("conv_alice_bob");
  const alicePrivate = aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("profile");

  // Blocker Alice removes Bob from visibleFor, then persists the private block.
  await assertSucceeds(aliceConv.update({ visibleFor: [ALICE_UID] }));
  await assertSucceeds(alicePrivate.set({ blockedUsers: [BOB_UID] }, { merge: true }));

  // Bob's list query succeeds but no longer includes the blocked conversation.
  const bobList = await assertSucceeds(
    bobDb.collection("conversations").where("visibleFor", "array-contains", BOB_UID).get()
  );
  assert.equal(bobList.size, 0);
  const aliceList = await assertSucceeds(
    aliceDb.collection("conversations").where("visibleFor", "array-contains", ALICE_UID).get()
  );
  assert.equal(aliceList.size, 1);

  // Blocked Bob still cannot fetch the conversation document directly or re-add himself.
  await assertFails(bobDb.collection("conversations").doc("conv_alice_bob").get());
  await assertFails(aliceConv.update({ visibleFor: [ALICE_UID, BOB_UID] }));
  await assertFails(bobDb.collection("conversations").doc("conv_alice_bob").update({ visibleFor: [ALICE_UID, BOB_UID] }));

  // Unblock first, then restore list visibility.
  await assertSucceeds(alicePrivate.set({ blockedUsers: [] }, { merge: true }));
  await assertSucceeds(aliceConv.update({ visibleFor: [ALICE_UID, BOB_UID] }));

  const bobListAfter = await assertSucceeds(
    bobDb.collection("conversations").where("visibleFor", "array-contains", BOB_UID).get()
  );
  assert.equal(bobListAfter.size, 1);
  await assertSucceeds(bobDb.collection("conversations").doc("conv_alice_bob").get());
});

test("Direct chat creation is denied while either user has blocked the other; groups still work", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(ALICE_UID).collection("private").doc("profile").set({
      blockedUsers: [BOB_UID]
    });
  });
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();

  // Alice blocked Bob: neither can start a new direct chat with the other.
  await assertFails(aliceDb.collection("conversations").doc("dm_alice_bob_2").set({
    memberUids: [ALICE_UID, BOB_UID],
    visibleFor: [ALICE_UID, BOB_UID],
    isGroup: false
  }));
  await assertFails(bobDb.collection("conversations").doc("dm_alice_bob_3").set({
    memberUids: [ALICE_UID, BOB_UID],
    visibleFor: [ALICE_UID, BOB_UID],
    isGroup: false
  }));

  // Unrelated direct chats still work.
  await assertSucceeds(eveDb.collection("conversations").doc("dm_bob_eve").set({
    memberUids: [EVE_UID, BOB_UID],
    visibleFor: [EVE_UID, BOB_UID],
    isGroup: false
  }));

  // Group chats are unaffected by a direct-chat block.
  await assertSucceeds(aliceDb.collection("conversations").doc("group_alice_bob_blocked").set({
    title: "Group with Bob",
    isGroup: true,
    category: "Groups",
    memberUids: [ALICE_UID, BOB_UID],
    visibleFor: [ALICE_UID, BOB_UID],
    memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
    groupAdminUids: [ALICE_UID]
  }));
});

test("Group visibleFor must match memberUids on admin changes and member leaves hide from lists", async () => {
  await seedGroupChat();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceGroup = aliceDb.collection("conversations").doc(GROUP_ID);

  // Mismatched or stale visibleFor is rejected for group membership changes.
  await assertFails(aliceGroup.update({ title: "Renamed", visibleFor: [ALICE_UID] }));
  await assertFails(aliceGroup.update({ memberUids: [ALICE_UID, EVE_UID] }));
  await assertSucceeds(aliceGroup.update({
    memberUids: [ALICE_UID, EVE_UID],
    visibleFor: [ALICE_UID, EVE_UID],
    memberNames: { [ALICE_UID]: "Alice", [EVE_UID]: "Eve" }
  }));

  // Removed Bob no longer sees the group in his list query.
  const bobList = await assertSucceeds(
    bobDb.collection("conversations").where("visibleFor", "array-contains", BOB_UID).get()
  );
  assert.equal(bobList.size, 0);
  await assertFails(bobDb.collection("conversations").doc(GROUP_ID).get());
});
