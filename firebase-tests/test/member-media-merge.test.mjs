import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { memberMediaRules, mergeMemberMediaRules } from '../scripts/build-member-media-rules.mjs';

const root = new URL('../../', import.meta.url);
const inventory = JSON.parse(readFileSync(new URL('KgyMs/tools/member-media/assets.json', root), 'utf8'));

const hash = bytes => createHash('sha256').update(bytes).digest('hex');

function jpegSize(data) {
  assert.equal(data.readUInt16BE(0), 0xffd8);
  let pos = 2;
  while (pos < data.length) {
    assert.equal(data[pos++], 0xff);
    while (data[pos] === 0xff) pos++;
    const marker = data[pos++];
    if (marker === 0xd9 || marker === 0xda) break;
    const length = data.readUInt16BE(pos);
    assert.ok(length >= 2 && pos + length <= data.length);
    if (marker === 0xc0 || marker === 0xc2) {
      assert.ok(length >= 8);
      return [data.readUInt16BE(pos + 5), data.readUInt16BE(pos + 3)];
    }
    pos += length;
  }
  assert.fail('JPEG frame not found');
}

test('the 104 CDN originals remain recoverable and APK fallbacks match their inventory', () => {
  const { assets, localOnlyHeroes, cloudName, originalRevision } = inventory;
  assert.equal(cloudName, 'lmt9bi0c');
  assert.match(originalRevision, /^[a-f0-9]{40}$/);
  assert.deepEqual(assets.reduce((counts, item) => {
    counts[item.kind] = (counts[item.kind] ?? 0) + 1;
    return counts;
  }, {}), { food: 47, meal: 31, exercise: 26 });
  assert.equal(localOnlyHeroes.length, 4);
  assert.equal(new Set(assets.map(asset => asset.publicId)).size, 104);
  assert.equal(new Set(assets.map(asset => asset.sha256)).size, 104);
  assert.equal(new Set([...assets, ...localOnlyHeroes].map(asset => asset.file)).size, 108);
  assert.equal(new Set(assets.map(asset => asset.fallback.sha256)).size, 104);
  for (const asset of assets) {
    const folder = asset.kind === 'exercise' ? 'exercise-images/' : asset.kind === 'food' ? 'nutrition/fdc_' : 'nutrition/meal_';
    assert.equal(asset.publicId, folder + asset.id);
    assert.equal(asset.width * 3, asset.height * 4);
    const original = execFileSync('git', ['show', `${originalRevision}:${asset.file}`], { cwd: fileURLToPath(root) });
    assert.equal(original.length, asset.bytes, asset.file);
    assert.equal(hash(original), asset.sha256, asset.file);
    assert.deepEqual(jpegSize(original), [asset.width, asset.height], asset.file);
    const fallback = readFileSync(new URL(asset.file, root));
    assert.equal(fallback.length, asset.fallback.bytes, asset.file);
    assert.ok(fallback.length < original.length, asset.file);
    assert.equal(hash(fallback), asset.fallback.sha256, asset.file);
    assert.deepEqual([asset.fallback.width, asset.fallback.height], [320, 240], asset.file);
    assert.deepEqual(jpegSize(fallback), [320, 240], asset.file);
  }
  for (const hero of localOnlyHeroes) {
    const current = readFileSync(new URL(hero.file, root));
    assert.equal(current.length, hero.bytes, hero.file);
    assert.equal(hash(current), hero.sha256, hero.file);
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
