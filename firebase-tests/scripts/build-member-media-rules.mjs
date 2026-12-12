import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const adminWrite = "auth != null && root.child('users').child(auth.uid).child('role').val() == 'admin' && root.child('users').child(auth.uid).child('status').val() == 'active'";
const urlPrefix = String.raw`https:\/\/res\.cloudinary\.com\/lmt9bi0c\/image\/upload\/v[1-9][0-9]{0,18}\/`;
const extensions = ['jpg', 'jpeg', 'png', 'webp'];
const validRow = "newData.hasChildren(['url', 'publicId', 'sha256', 'width', 'height', 'bytes', 'updatedAt'])";
const positiveInteger = limit => ({ '.validate': `newData.isNumber() && newData.val() > 0 && newData.val() <= ${limit} && newData.val() % 1 == 0` });

function catalogRules(keyPattern, publicIdExpression, pathPattern) {
  const suffix = extensions.map(ext => `newData.val().endsWith('/' + newData.parent().child('publicId').val() + '.${ext}')`).join(' || ');
  return {
    '.read': 'auth != null',
    $id: {
      '.write': adminWrite,
      '.validate': `$id.matches(/${keyPattern}/) && ${validRow}`,
      url: { '.validate': String.raw`newData.isString() && newData.val().matches(/^${urlPrefix}${pathPattern}\.(jpg|jpeg|png|webp)$/) && (${suffix})` },
      publicId: { '.validate': `newData.isString() && newData.val() == ${publicIdExpression}` },
      sha256: { '.validate': 'newData.isString() && newData.val().matches(/^[a-f0-9]{64}$/)' },
      width: positiveInteger(2048),
      height: positiveInteger(2048),
      bytes: positiveInteger(2 * 1024 * 1024),
      updatedAt: { '.validate': 'newData.isNumber() && newData.val() > 0 && newData.val() % 1 == 0 && newData.val() <= now + 300000' },
      $other: { '.validate': false },
    },
  };
}

export const memberMediaRules = {
  nutritionImageCatalog: catalogRules(
    '^(fdc:[1-9][0-9]{0,9}|meal:[a-z0-9_]{1,80})$',
    "'nutrition/' + $id.replace(':', '_')",
    String.raw`nutrition\/(fdc_[1-9][0-9]{0,9}|meal_[a-z0-9_]{1,80})`,
  ),
  exerciseImageCatalog: catalogRules(
    '^[a-z0-9-]{1,80}$',
    "'exercise-images/' + $id",
    String.raw`exercise-images\/[a-z0-9-]{1,80}`,
  ),
};

export function mergeMemberMediaRules(source) {
  const original = JSON.parse(source.replace(/^\uFEFF/, ''));
  assert.deepEqual(Object.keys(original), ['rules'], 'Expected a Realtime Database Rules export');
  const rules = original.rules;
  assert.ok(rules && typeof rules === 'object' && !Array.isArray(rules) && rules.users && rules.exerciseVideos);
  for (const privilege of ['.read', '.write']) {
    assert.ok(!Object.hasOwn(rules, privilege) || rules[privilege] === false || rules[privilege] === 'false', 'Review inherited access before merging');
  }
  for (const key of Object.keys(memberMediaRules)) {
    assert.ok(!Object.hasOwn(rules, key), `Review existing ${key} Rules before merging`);
  }
  const rootClose = source.lastIndexOf('}');
  const insertion = source.slice(0, source.lastIndexOf('}', rootClose - 1)).trimEnd().length;
  const newline = source.includes('\r\n') ? '\r\n' : '\n';
  const additions = JSON.stringify(memberMediaRules, null, 2).split('\n').slice(1, -1).map(line => '  ' + line).join(newline);
  const merged = source.slice(0, insertion) + ',' + newline + additions + source.slice(insertion);
  assert.deepEqual(JSON.parse(merged.replace(/^\uFEFF/, '')).rules, { ...rules, ...memberMediaRules });
  return merged;
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const [file, output, ...other] = process.argv.slice(2);
  assert.ok(file && output && !other.length, 'Usage: node build-member-media-rules.mjs <rules-export.json> <new-output-dir>');
  const baseline = readFileSync(file);
  const merged = mergeMemberMediaRules(baseline.toString('utf8'));
  const folder = resolve(output);
  mkdirSync(folder);
  const write = (name, value) => writeFileSync(resolve(folder, name), value, { flag: 'wx' });
  const writeJson = (name, value) => write(name, JSON.stringify(value, null, 2) + '\n');
  write('rules-baseline.json', baseline);
  write('member-media.rules.json', merged);
  writeJson('member-media.rules.additions.json', { rules: memberMediaRules });
  write('baseline.sha256', createHash('sha256').update(baseline).digest('hex') + '\n');
  writeJson('firebase.json', {
    database: { rules: 'member-media.rules.json' },
    emulators: { database: { host: '127.0.0.1', port: 9015 }, ui: { enabled: false } },
  });
  console.log(`Verified an additive merge of two catalog nodes into ${folder}`);
}
