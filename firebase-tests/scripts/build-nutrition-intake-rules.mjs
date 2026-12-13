import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const owner = "auth != null && auth.uid == $uid && root.child('users').child($uid).child('status').val() == 'active'";
const day = '$date.matches(/^[0-9]{4}-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$/)';
const entryId = '$id.matches(/^[A-Za-z0-9_-]{1,80}$/)';
const next = "(!data.exists() || newData.child('writeId').val() != data.child('writeId').val()) && ((!data.exists() && newData.child('revision').val() == 1) || (data.exists() && newData.child('revision').val() == data.child('revision').val() + 1))";
const checked = expression => ({ '.validate': expression });
const number = (min, max, integer = false) => checked('newData.isNumber() && newData.val() ' + min + ' && newData.val() <= ' + max + (integer ? ' && newData.val() % 1 == 0' : ''));
const wireFields = {
  schemaVersion: checked('newData.isNumber() && newData.val() == 1'),
  revision: number('> 0', 2147483647, true),
  writeId: checked('newData.isString() && newData.val().matches(/^[A-Za-z0-9_-]{1,80}$/)'),
};
const nutrients = [
  'ENERGY', 'PROTEIN', 'CARB', 'FAT', 'FIBER', 'SUGAR', 'SODIUM', 'SATURATED_FAT',
  'CHOLESTEROL', 'CALCIUM', 'POTASSIUM', 'IRON', 'MAGNESIUM', 'VITAMIN_A', 'VITAMIN_C',
  'VITAMIN_D', 'THIAMIN', 'RIBOFLAVIN', 'NIACIN', 'VITAMIN_B6', 'FOLATE', 'VITAMIN_B12',
];
const snapshot = {
  foodId: checked('newData.isString() && newData.val().matches(/^[A-Za-z0-9_:-]{1,120}$/)'),
  vi: checked('newData.isString() && newData.val().length > 0 && newData.val().length <= 200'),
  en: checked('newData.isString() && newData.val().length > 0 && newData.val().length <= 200'),
  slot: checked('newData.isString() && newData.val().matches(/^(BREAKFAST|LUNCH|DINNER|SNACK)$/)'),
  portion: checked('newData.isString() && newData.val().matches(/^(GRAMS|SERVINGS)$/)'),
  quantity: number('> 0', 100000),
  referenceQuantity: number('> 0', 100000),
};
const entryFields = Object.keys(snapshot).map(key => "'" + key + "'").join(', ');
const noEntry = Object.keys(snapshot).concat('amounts').map(key => "!newData.child('" + key + "').exists()").join(' && ');
const unchanged = [
  ...Object.keys(snapshot).filter(key => key !== 'quantity'),
  ...nutrients.map(key => 'amounts/' + key),
].map(key => "data.child('" + key + "').val() == newData.child('" + key + "').val()").join(' && ');

export const nutritionIntakeRules = {
  memberNutritionIntakes: {
    $uid: {
      days: {
        $date: {
          '.read': owner + ' && ' + day,
          $id: {
            '.write': owner + ' && ' + day + ' && ' + entryId + " && newData.exists() && data.child('deleted').val() != true",
            '.validate': "newData.hasChildren(['schemaVersion', 'revision', 'writeId', 'deleted']) && " + next +
              " && ((newData.child('deleted').val() == true && " + noEntry + ") || (newData.child('deleted').val() == false && newData.hasChildren([" +
              entryFields + ']) && (!data.exists() || (' + unchanged + '))))',
            ...wireFields,
            deleted: checked('newData.isBoolean()'),
            ...snapshot,
            amounts: {
              ...Object.fromEntries(nutrients.map(nutrient => [nutrient, number('>= 0', 10000000)])),
              $other: checked(false),
            },
            $other: checked(false),
          },
        },
      },
    },
  },
  memberNutritionGoals: {
    $uid: {
      '.read': owner,
      '.write': owner + ' && newData.exists()',
      '.validate': "newData.hasChildren(['schemaVersion', 'revision', 'writeId', 'cleared']) && " + next +
        " && ((newData.child('cleared').val() == true && !newData.child('kcal').exists()) || (newData.child('cleared').val() == false && newData.child('kcal').exists()))",
      ...wireFields,
      cleared: checked('newData.isBoolean()'),
      kcal: number('> 0', 20000, true),
      $other: checked(false),
    },
  },
};

export function mergeNutritionIntakeRules(source) {
  return mergeNutritionBranches(source, nutritionIntakeRules,
    ['users', 'memberNutritionPlans', 'exerciseVideos', 'nutritionImageCatalog', 'exerciseImageCatalog']);
}

export function mergeNutritionBranches(source, additions, required) {
  const parse = value => JSON.parse(value.replace(/^\uFEFF/, ''));
  const parsed = parse(source);
  assert.deepEqual(Object.keys(parsed), ['rules'], 'Expected a Realtime Database Rules export');
  const existing = parsed.rules;
  for (const key of required) {
    assert.ok(existing?.[key], 'Live export is missing ' + key);
  }
  for (const permission of ['.read', '.write']) {
    assert.ok(!Object.hasOwn(existing, permission) || existing[permission] === false || existing[permission] === 'false',
      'Review inherited root permissions before merging');
  }
  for (const key of Object.keys(additions)) {
    assert.ok(!Object.hasOwn(existing, key), 'Intake branch already exists. Review instead of replacing ' + key);
  }
  const rootClose = source.lastIndexOf('}');
  const insertion = source.slice(0, source.lastIndexOf('}', rootClose - 1)).trimEnd().length;
  const newline = source.includes('\r\n') ? '\r\n' : '\n';
  const added = JSON.stringify(additions, null, 2).split('\n').slice(1, -1).map(line => '  ' + line).join(newline);
  const merged = source.slice(0, insertion) + ',' + newline + added + source.slice(insertion);
  assert.deepEqual(parse(merged).rules, { ...existing, ...additions });
  return merged;
}

export function writeNutritionReview(file, output, merge, additions) {
  const baseline = readFileSync(file);
  const merged = merge(baseline.toString('utf8'));
  const folder = resolve(output);
  mkdirSync(folder);
  const write = (name, value) => writeFileSync(resolve(folder, name), value, { flag: 'wx' });
  const writeJson = (name, value) => write(name, JSON.stringify(value, null, 2) + '\n');
  write('rules-baseline.json', baseline);
  write('nutrition-intake.rules.json', merged);
  writeJson('nutrition-intake.rules.additions.json', { rules: additions });
  write('baseline.sha256', createHash('sha256').update(baseline).digest('hex') + '\n');
  writeJson('firebase.json', {
    database: { rules: 'nutrition-intake.rules.json' },
    emulators: { database: { host: '127.0.0.1', port: 9016 }, ui: { enabled: false } },
  });
  console.log('Verified additive Rules and every existing Rule in ' + folder);
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const [file, output, ...other] = process.argv.slice(2);
  assert.ok(file && output && other.length === 0, 'Usage: node build-nutrition-intake-rules.mjs <latest-rules.json> <new-output-dir>');
  writeNutritionReview(file, output, mergeNutritionIntakeRules, nutritionIntakeRules);
}
