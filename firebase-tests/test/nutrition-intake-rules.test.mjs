import assert from 'node:assert/strict';
import { after, before, test } from 'node:test';
import { assertFails, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { mergeNutritionIntakeRules, nutritionIntakeRules } from '../scripts/build-nutrition-intake-rules.mjs';

const project = 'demo-kgyms-nutrition-intake';
const address = '127.0.0.1:9016';
const configured = process.env.FIREBASE_DATABASE_EMULATOR_HOST;
const connected = configured === address;
if (configured) assert.equal(configured, address, 'Refuse a different database endpoint');

test('merge adds only the intake and goal nodes and refuses stale or privileged input', () => {
  const base = { rules: {
    users: { '.read': false }, memberNutritionPlans: { '.read': false }, exerciseVideos: { '.read': false },
    nutritionImageCatalog: { '.read': 'auth != null' }, exerciseImageCatalog: { '.read': 'auth != null' },
    unrelated: { '$owner': { '.write': 'auth.uid == $owner' } },
  } };
  const result = mergeNutritionIntakeRules(JSON.stringify(base, null, 2));
  assert.deepEqual(JSON.parse(result).rules, { ...base.rules, ...nutritionIntakeRules });
  assert.throws(() => mergeNutritionIntakeRules(result), /already exists/);
  assert.throws(() => mergeNutritionIntakeRules(JSON.stringify({ rules: { ...base.rules, '.write': true } })), /root permissions/);
  delete base.rules.exerciseImageCatalog;
  assert.throws(() => mergeNutritionIntakeRules(JSON.stringify(base)), /missing exerciseImageCatalog/);
});

let env;
const date = '2026-12-11';
const diary = owner => 'memberNutritionIntakes/' + owner + '/days/' + date;
const goal = owner => 'memberNutritionGoals/' + owner;
const database = context => context.database('http://' + address + '/?ns=' + project + '-default-rtdb');
const user = uid => database(env.authenticatedContext(uid));
const row = (writeId = 'add', revision = 1) => ({
  schemaVersion: 1, revision, writeId, deleted: false, foodId: 'fdc:171477',
  vi: 'Ức gà', en: 'Chicken', slot: 'LUNCH', portion: 'GRAMS', quantity: 100, referenceQuantity: 100,
  amounts: { ENERGY: 165, PROTEIN: 31, SODIUM: 0 },
});
const goalRow = (kcal = 2100, revision = 1) => ({ schemaVersion: 1, revision, writeId: 'goal-' + revision, cleared: false, kcal });

before(async () => {
  if (!connected) return;
  env = await initializeTestEnvironment({ projectId: project, database: { host: '127.0.0.1', port: 9016 } });
  await env.withSecurityRulesDisabled(context => database(context).ref('users').set({
    a: { role: 'user', status: 'active' },
    b: { role: 'user', status: 'active' },
    admin: { role: 'admin', status: 'active' },
    locked: { role: 'user', status: 'locked' },
  }));
});
after(async () => env?.cleanup());

const suite = { skip: !connected && 'Requires isolated Firebase Database Emulator at ' + address };

test('only the active owner can read a requested day and write entries or goals', suite, async () => {
  const a = user('a');
  await a.ref(diary('a') + '/owner').set(row());
  await a.ref(goal('a')).set(goalRow());
  assert.equal((await a.ref(diary('a')).get()).child('owner/quantity').val(), 100);
  assert.equal((await a.ref(goal('a')).get()).child('kcal').val(), 2100);
  await assertFails(a.ref('memberNutritionIntakes/a').get());
  await assertFails(a.ref('memberNutritionIntakes/a/days').get());
  for (const other of [user('b'), user('admin'), user('locked'), database(env.unauthenticatedContext())]) {
    await assertFails(other.ref(diary('a')).get());
    await assertFails(other.ref(diary('a') + '/foreign').set(row()));
    await assertFails(other.ref(goal('a')).get());
    await assertFails(other.ref(goal('a')).set(goalRow()));
  }
  await assertFails(user('locked').ref(diary('locked') + '/blocked').set(row()));
});

test('entry revisions, immutable snapshot and tombstones prevent stale edits and resurrection', suite, async () => {
  const ref = user('a').ref(diary('a') + '/lifecycle');
  await ref.set(row());
  await assertFails(ref.set({ ...row('bad', 2), amounts: { ENERGY: 999 } }));
  await assertFails(ref.set({ ...row('bad', 3), quantity: 175 }));
  await assertFails(ref.set({ ...row('add', 2), quantity: 175 }));
  await ref.set({ ...row('edit', 2), quantity: 175 });
  assert.equal((await ref.get()).child('amounts/PROTEIN').val(), 31);
  await assertFails(ref.remove());
  await ref.set({ schemaVersion: 1, revision: 3, writeId: 'delete', deleted: true });
  assert.equal((await ref.get()).child('deleted').val(), true);
  await assertFails(ref.set(row('stale', 4)));
  await assertFails(ref.remove());
  await assertFails(user('a').ref('memberNutritionIntakes/a/days/2026-13-11/wrong-day').set(row()));
  await assertFails(user('a').ref(diary('a') + '/bad id').set(row()));
});

test('goal clear, unknown nutrient and unsupported values are validated', suite, async () => {
  const b = user('b');
  await assertFails(b.ref(goal('b')).set(goalRow(0)));
  await assertFails(b.ref(goal('b')).set(goalRow(20001)));
  await assertFails(b.ref(goal('b')).set({ ...goalRow(), extra: true }));
  await b.ref(goal('b')).set(goalRow());
  await b.ref(goal('b')).set({ schemaVersion: 1, revision: 2, writeId: 'clear', cleared: true });
  assert.equal((await b.ref(goal('b')).get()).child('cleared').val(), true);
  await assertFails(b.ref(goal('b')).remove());
  const ref = b.ref(diary('b') + '/food');
  await assertFails(ref.set({ ...row(), quantity: '100' }));
  await assertFails(ref.set({ ...row(), quantity: 100001 }));
  await assertFails(ref.set({ ...row(), amounts: { NOVEL: 1 } }));
  await assertFails(ref.set({ ...row(), amounts: { ENERGY: -1 } }));
  await ref.set({ ...row(), amounts: null });
  assert.equal((await ref.get()).child('amounts').exists(), false);
});
