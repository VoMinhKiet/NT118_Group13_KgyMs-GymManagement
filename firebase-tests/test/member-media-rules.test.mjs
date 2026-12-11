import assert from 'node:assert/strict';
import { after, before, test } from 'node:test';
import { assertFails, initializeTestEnvironment } from '@firebase/rules-unit-testing';

const projectId = 'demo-kgyms-member-media';
const address = '127.0.0.1:9015';
assert.equal(process.env.FIREBASE_DATABASE_EMULATOR_HOST, address, 'Launch with the isolated media configuration');
const database = context => context.database(`http://${address}/?ns=${projectId}-default-rtdb`);
const user = uid => database(env.authenticatedContext(uid));

const metadata = publicId => ({
  publicId, url: `https://res.cloudinary.com/lmt9bi0c/image/upload/v123/${publicId}.jpg`,
  sha256: 'a'.repeat(64), width: 800, height: 600, bytes: 45000, updatedAt: Date.now(),
});

let env;
before(async () => {
  env = await initializeTestEnvironment({ projectId, database: { host: '127.0.0.1', port: 9015 } });
  await env.withSecurityRulesDisabled(context => database(context).ref('users').set({
    member: { role: 'user', status: 'active' },
    admin: { role: 'admin', status: 'active' },
    locked: { role: 'admin', status: 'locked' },
  }));
});
after(async () => env?.cleanup());

test('authenticated users can read a catalog and only active admins can publish metadata', async () => {
  const food = 'nutritionImageCatalog/fdc:171477';
  const value = metadata('nutrition/fdc_171477');
  await assertFails(database(env.unauthenticatedContext()).ref(food).get());
  await assertFails(user('member').ref(food).set(value));
  await assertFails(user('locked').ref(food).set(value));
  await user('admin').ref(food).set(value);
  assert.deepEqual((await user('member').ref('nutritionImageCatalog').get()).val()['fdc:171477'], value);
  await assertFails(user('member').ref(food).remove());
});

test('exercise and meal metadata reject wrong cloud, ID, path, and invalid field types', async () => {
  const admin = user('admin');
  const path = 'exerciseImageCatalog/squat';
  const value = metadata('exercise-images/squat');
  const badRows = [
    { ...value, url: value.url.replace('lmt9bi0c', 'other-cloud') },
    { ...value, url: value.url.replace('squat.jpg', 'plank.jpg') },
    { ...value, url: value.url + '?token=fixture' },
    { ...value, url: value.url.replace('https:', 'http:') },
    { ...value, publicId: 'exercise-images/plank' },
    { ...value, width: '800' },
    { ...value, height: 600.5 },
    { ...value, sha256: 'missing' },
    { ...value, bytes: null },
    { ...value, unknown: true },
    metadata('nutrition/meal_bf_oats'),
  ];
  for (const bad of badRows) await assertFails(admin.ref(path).set(bad));
  await assertFails(admin.ref('nutritionImageCatalog/meal:bf_oats').set(metadata('nutrition/fdc_171477')));
  await admin.ref('nutritionImageCatalog/meal:bf_oats').set(metadata('nutrition/meal_bf_oats'));
  await admin.ref(path).set(value);
  assert.equal((await user('member').ref(path).get()).val().url, value.url);
  await admin.ref(path).remove();
  assert.equal((await user('member').ref(path).get()).exists(), false);
});
