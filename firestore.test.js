import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} from '@firebase/rules-unit-testing';
import {
  doc,
  getDoc,
  getDocs,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  query,
  where,
  orderBy,
  limit,
  serverTimestamp,
  Timestamp,
} from 'firebase/firestore';

const DATABASE_ID = 'ai-studio-android-roll-a1f30459-8503-4cc8-80db-5935fe39cd03';

function validEntry(uid, locationId = 'pamir', overrides = {}) {
  return {
    userId: uid,
    displayName: 'Alex',
    locationId,
    distanceMeters: 420,
    maxCombo: 6,
    comboBonusPoints: 380,
    crystalsEarned: 14,
    ballId: 'pearl',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

let testEnv;

test.before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: 'gen-lang-client-0226592353',
    firestore: {
      rules: fs.readFileSync('firestore.rules', 'utf8'),
      databaseId: DATABASE_ID,
    },
  });
});

test.after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

test.afterEach(async () => {
  await testEnv.clearFirestore();
});

test('unauthenticated users cannot read or write leaderboard', async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(getDoc(doc(unauth, 'leaderboard', 'alice_pamir')));
  await assertFails(getDocs(collection(unauth, 'leaderboard')));
  await assertFails(setDoc(doc(unauth, 'leaderboard', 'alice_pamir'), validEntry('alice')));
});

test('signed-in users can create, query, improve, and delete their own entry', async () => {
  const aliceCtx = testEnv.authenticatedContext('alice');
  const bobCtx = testEnv.authenticatedContext('bob');
  const aliceDb = aliceCtx.firestore();
  const bobDb = bobCtx.firestore();

  const aliceRef = doc(aliceDb, 'leaderboard', 'alice_pamir');
  await assertSucceeds(setDoc(aliceRef, validEntry('alice', 'pamir')));

  // Bob can read leaderboard rankings and run ordered queries
  await assertSucceeds(getDoc(doc(bobDb, 'leaderboard', 'alice_pamir')));
  await assertSucceeds(
    getDocs(
      query(
        collection(bobDb, 'leaderboard'),
        where('locationId', '==', 'pamir'),
        orderBy('distanceMeters', 'desc'),
        limit(25),
      ),
    ),
  );
  await assertSucceeds(
    getDocs(
      query(
        collection(bobDb, 'leaderboard'),
        orderBy('maxCombo', 'desc'),
        limit(25),
      ),
    ),
  );

  // Alice can monotonically improve score and combo streak
  await assertSucceeds(
    updateDoc(aliceRef, {
      distanceMeters: 610,
      maxCombo: 9,
      comboBonusPoints: 720,
      crystalsEarned: 22,
      updatedAt: serverTimestamp(),
    }),
  );

  // Alice can delete her own entry
  await assertSucceeds(deleteDoc(aliceRef));
});

test('rules reject cross-user writes, wrong document IDs, downgrades, and invalid fields', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  const bobDb = testEnv.authenticatedContext('bob').firestore();

  // Mismatched document ID
  await assertFails(
    setDoc(doc(aliceDb, 'leaderboard', 'bob_pamir'), validEntry('alice', 'pamir')),
  );

  // Invalid locationId
  await assertFails(
    setDoc(doc(aliceDb, 'leaderboard', 'alice_mars'), validEntry('alice', 'mars')),
  );

  // Extra unexpected field (e.g., PII email)
  await assertFails(
    setDoc(
      doc(aliceDb, 'leaderboard', 'alice_pamir'),
      validEntry('alice', 'pamir', { email: 'alice@example.com' }),
    ),
  );

  // Valid seed doc for Alice
  const aliceRef = doc(aliceDb, 'leaderboard', 'alice_pamir');
  await assertSucceeds(setDoc(aliceRef, validEntry('alice', 'pamir')));

  // Bob cannot update or delete Alice's doc
  await assertFails(
    updateDoc(doc(bobDb, 'leaderboard', 'alice_pamir'), {
      distanceMeters: 999,
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(deleteDoc(doc(bobDb, 'leaderboard', 'alice_pamir')));

  // Alice cannot downgrade distance or combo or tamper with createdAt
  await assertFails(
    updateDoc(aliceRef, {
      distanceMeters: 100,
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(
    updateDoc(aliceRef, {
      maxCombo: 2,
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(
    updateDoc(aliceRef, {
      createdAt: Timestamp.fromMillis(1000),
      updatedAt: serverTimestamp(),
    }),
  );
});

test('default deny blocks arbitrary collections', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  await assertFails(getDoc(doc(aliceDb, 'users', 'alice')));
  await assertFails(setDoc(doc(aliceDb, 'users', 'alice'), { name: 'Alice' }));
});
