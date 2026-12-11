import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { memberMediaRules, mergeMemberMediaRules } from '../scripts/build-member-media-rules.mjs';

const root = new URL('../../', import.meta.url);
const inventory = JSON.parse(readFileSync(new URL('KgyMs/tools/member-media/assets.json', root), 'utf8'));

test('all inventory mappings use distinct resources, stable public IDs and frozen hashes', () => {
  const { assets, localOnlyHeroes, cloudName } = inventory;
  assert.equal(cloudName, 'lmt9bi0c');
  assert.deepEqual(assets.reduce((counts, item) => {
    counts[item.kind] = (counts[item.kind] ?? 0) + 1;
    return counts;
  }, {}), { food: 47, meal: 31, exercise: 26 });
  assert.equal(localOnlyHeroes.length, 4);
  assert.equal(new Set(assets.map(asset => asset.publicId)).size, 104);
  assert.equal(new Set(assets.map(asset => asset.sha256)).size, 104);
  assert.equal(new Set([...assets, ...localOnlyHeroes].map(asset => asset.file)).size, 108);
  for (const asset of [...assets, ...localOnlyHeroes]) {
    const bytes = readFileSync(new URL(asset.file, root));
    assert.equal(bytes.readUInt16BE(0), 0xffd8, asset.file);
    assert.equal(bytes.length, asset.bytes, asset.file);
    assert.equal(createHash('sha256').update(bytes).digest('hex'), asset.sha256, asset.file);
    if (asset.kind) {
      const folder = asset.kind === 'exercise' ? 'exercise-images/' : asset.kind === 'food' ? 'nutrition/fdc_' : 'nutrition/meal_';
      assert.equal(asset.publicId, folder + asset.id);
      assert.equal(asset.width * 3, asset.height * 4);
    }
  }
});

test('upload inventory matches the application resource mappings for all three content kinds', () => {
  const source = 'KgyMs/app/src/main/java/com/kgyms/app/ui/member/';
  const files = {
    food: 'nutrition/NutritionTrackingVisuals.kt',
    meal: 'nutrition/NutritionImages.kt',
    exercise: 'workout/WorkoutVisuals.kt',
  };
  for (const [kind, sourceFile] of Object.entries(files)) {
    const code = readFileSync(new URL(source + sourceFile, root), 'utf8');
    const appMapping = [...code.matchAll(/^\s*(?:"([a-z0-9_-]+)"|(\d+)) -> R\.drawable\.((?:food|meal|exercise)_[a-z0-9_]+)\s*$/gm)]
      .map(([, text, numeric, resource]) => [text ?? numeric, resource]);
    const uploads = inventory.assets.filter(asset => asset.kind === kind)
      .map(asset => [asset.id, asset.file.split('/').at(-1).replace(/\.jpg$/, '')]);
    assert.deepEqual(uploads.sort(), appMapping.sort(), kind);
  }
});

test('merge preserves every existing rule and adds just the two catalog branches', () => {
  const source = { rules: { users: { $uid: { '.write': 'false' } }, exerciseVideos: { '.read': 'auth != null' }, memberNutritionPlans: {} } };
  const text = JSON.stringify(source, null, 2).replaceAll('\n', '\r\n');
  const merged = mergeMemberMediaRules(text);
  assert.deepEqual(JSON.parse(merged).rules, { ...source.rules, ...memberMediaRules });
  assert.ok(merged.startsWith(text.slice(0, text.lastIndexOf('  }')).trimEnd()));
  assert.throws(() => mergeMemberMediaRules(merged), /Review existing nutritionImageCatalog/);
  source.rules['.write'] = 'auth != null';
  assert.throws(() => mergeMemberMediaRules(JSON.stringify(source)), /inherited access/);
});
