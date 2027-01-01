const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");

const RULES = fs.readFileSync("firestore.rules", "utf8");
const PROJECT_ID = "pooks-rules-test";

function validBookPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    title: "The Odyssey",
    author: "Homer",
    isbn: "9780140268867",
    contentHash: "abc123",
    googleBooksId: "gb1",
    openLibraryKey: "/works/OL1W",
    publishedYear: "1996",
    pageCount: 541,
    language: "en",
    coverUrl: "https://covers.openlibrary.org/b/id/1-M.jpg",
    format: "EPUB",
    source: "GUTENBERG",
    shelfOrder: 0,
    progressPercent: 12.5,
    lastLocatorJson: "{}",
    lastReadAtMs: Date.now() - 1000,
    addedAtMs: Date.now() - 2000,
    updatedAtMs: Date.now() - 1000,
    onShelf: true,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Pooks Firestore security rules enforce per-user isolation and schema", async (t) => {
  const testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: RULES,
    },
  });
  t.after(async () => {
    await testEnv.cleanup();
  });

  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  const bobDb = testEnv.authenticatedContext("bob").firestore();
  const anonDb = testEnv.unauthenticatedContext().firestore();

  await t.test("unauthenticated read/write is denied", async () => {
    await assertFails(anonDb.collection("users").doc("alice").collection("books").get());
    await assertFails(
      anonDb.collection("users").doc("alice").collection("books").doc("b1").set(validBookPayload("alice"))
    );
  });

  await t.test("owner can create and read valid book metadata", async () => {
    await assertSucceeds(
      aliceDb.collection("users").doc("alice").collection("books").doc("b1").set(validBookPayload("alice"))
    );
    await assertSucceeds(aliceDb.collection("users").doc("alice").collection("books").get());
  });

  await t.test("cross-user access is denied", async () => {
    await assertFails(bobDb.collection("users").doc("alice").collection("books").doc("b1").get());
    await assertFails(
      bobDb.collection("users").doc("alice").collection("books").doc("b2").set(validBookPayload("bob"))
    );
  });

  await t.test("invalid ghost field and invalid progress are denied", async () => {
    await assertFails(
      aliceDb
        .collection("users")
        .doc("alice")
        .collection("books")
        .doc("bad1")
        .set(validBookPayload("alice", { extraHackField: true }))
    );
    await assertFails(
      aliceDb
        .collection("users")
        .doc("alice")
        .collection("books")
        .doc("bad2")
        .set(validBookPayload("alice", { progressPercent: 150 }))
    );
  });

  await t.test("owner can create annotation and cross-user cannot", async () => {
    const now = new Date(Date.now() - 1000);
    await assertSucceeds(
      aliceDb.collection("users").doc("alice").collection("annotations").doc("bm1").set({
        userId: "alice",
        bookId: "b1",
        title: "Chapter 1",
        locatorJson: "{}",
        progressPercent: 10,
        selectedText: "",
        note: "",
        colorHex: "#A7C7E7",
        kind: "bookmark",
        updatedAtMs: Date.now() - 1000,
        createdAt: now,
        updatedAt: now,
      })
    );
    await assertFails(bobDb.collection("users").doc("alice").collection("annotations").doc("bm1").get());
  });
});
