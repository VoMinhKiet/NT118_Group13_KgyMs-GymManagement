import assert from 'node:assert/strict';
import { after, before, test } from 'node:test';
import { assertFails, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { mergeNutritionCalendarRules, nutritionCalendarRules } from '../scripts/build-nutrition-calendar-rules.mjs';

const address = '127.0.0.1:9016';
const project = 'demo-kgyms-nutrition-intake';
const configured = process.env.FIREBASE_DATABASE_EMULATOR_HOST;
if (configured) assert.equal(configured, address);
const controlled = { skip: !configured && 'Requires isolated Database Emulator' };

test('merge adds one calendar branch without modifying intake, goals, or other fields', () => {
  const branches = ['users', 'memberNutritionPlans', 'memberNutritionIntakes', 'memberNutritionGoals',
    'exerciseVideos', 'nutritionImageCatalog', 'exerciseImageCatalog', 'other'];
  const root = Object.fromEntries(branches.map(name => [name, { '.write': false }]));
  const input = JSON.stringify({ rules: root }, null, 2);
  const merged = mergeNutritionCalendarRules(input);
  assert.deepEqual(JSON.parse(merged).rules, { ...root, ...nutritionCalendarRules });
  assert.throws(() => mergeNutritionCalendarRules(merged), /already exists/);
  assert.throws(() => mergeNutritionCalendarRules(JSON.stringify({ rules: { ...root, '.read': true } })), /root permissions/);
});

let env;
const database = context => context.database('http://' + address + '/?ns=' + project + '-default-rtdb');
const owner = 'calendar-owner';
const days = uid => 'memberNutritionCalendar/' + uid + '/days';
const date = '2026-12-11';
const key = (uid = owner, when = date, slot = 'LUNCH') => days(uid) + '/' + when + '/' + slot;
const row = (revision = 1, id = 'lu_tofu') => ({
  schemaVersion: 1, revision, writeId: 'write-' + revision, deleted: false,
  mealId: id, goal: 'MAINTAIN', activity: 'MODERATE', diet: 'VEGETARIAN',
});
const tombstone = revision => ({ schemaVersion: 1, revision, writeId: 'remove-' + revision, deleted: true });
const user = uid => database(env.authenticatedContext(uid));
const week = d => d.ref(days(owner)).orderByKey().startAt('2026-12-07').endAt('2026-12-13').limitToFirst(7);

before(async () => {
  if (!configured) return;
  env = await initializeTestEnvironment({ projectId: project, database: { host: '127.0.0.1', port: 9016 } });
  await env.withSecurityRulesDisabled(context => database(context).ref('users').update({
    [owner]: { role: 'user', status: 'active' },
    'calendar-other': { role: 'user', status: 'active' },
    'calendar-locked': { role: 'user', status: 'locked' },
  }));
});
after(async () => env?.cleanup());

test('calendar admits bounded week reads and exact day reads only for the active owner', controlled, async () => {
  const db = user(owner);
  await db.ref(key()).set(row());
  await db.ref(key(owner, '2026-12-14')).set(row());
  assert.deepEqual(Object.keys((await week(db).get()).val()), [date]);
  assert.equal((await db.ref(key()).get()).child('mealId').val(), 'lu_tofu');
  await assertFails(db.ref(days(owner)).get());
  await assertFails(db.ref(days(owner)).orderByKey().startAt(date).endAt('2026-12-31').limitToFirst(8).get());
  for (const other of [user('calendar-other'), user('calendar-locked'), database(env.unauthenticatedContext())]) {
    await assertFails(week(other).get());
    await assertFails(other.ref(key()).get());
    await assertFails(other.ref(key()).set(row(2)));
  }
  await assertFails(user('calendar-locked').ref(key('calendar-locked')).set(row()));
});

test('calendar revisions protect tombstones, stale writes and strict meal slots', controlled, async () => {
  const db = user(owner);
  const ref = db.ref(key(owner, '2026-12-12'));
  await assertFails(ref.set(row(1, 'bf_oats')));
  await assertFails(ref.set({ ...row(), extra: true }));
  await assertFails(db.ref(key(owner, '2026-13-12')).set(row()));
  await assertFails(db.ref(key(owner, '2026-12-12', 'UNKNOWN')).set(row()));
  await ref.set(row());
  await assertFails(ref.set(row(1, 'lu_chicken')));
  await assertFails(ref.set({ ...row(2), writeId: 'write-1' }));
  await ref.set(tombstone(2));
  await assertFails(ref.remove());
  await assertFails(ref.set(row(2)));
  await assertFails(ref.set({ ...tombstone(3), mealId: 'lu_tofu' }));
  await ref.set(row(3));
  assert.equal((await ref.get()).child('revision').val(), 3);
});

test('one-click intake keys still use the existing immutable M4 contract', controlled, async () => {
  const db = user(owner);
  const path = 'memberNutritionIntakes/' + owner + '/days/' + date + '/plan_LUNCH_lu_tofu_';
  const record = (writeId, revision = 1) => ({
    schemaVersion: 1, revision, writeId, deleted: false, foodId: 'meal:lu_tofu', vi: 'Đậu hũ', en: 'Tofu',
    slot: 'LUNCH', portion: 'SERVINGS', quantity: 1, referenceQuantity: 1, amounts: { ENERGY: 320 },
  });
  await db.ref(path + '0').set(record('log-a'));
  await assertFails(db.ref(path + '0').set(record('log-b')));
  await db.ref(path + '0').set(tombstone(2));
  await assertFails(db.ref(path + '0').set(record('stale', 3)));
  await db.ref(path + '1').set(record('relog'));
  assert.equal((await db.ref(path + '1').get()).child('amounts/ENERGY').val(), 320);
});
