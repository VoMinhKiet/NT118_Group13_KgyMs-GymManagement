import assert from 'node:assert/strict';
import { fileURLToPath } from 'node:url';
import { mergeNutritionBranches, writeNutritionReview } from './build-nutrition-intake-rules.mjs';
import { catalog } from './build-nutrition-rules.mjs';

const owner = "auth != null && auth.uid == $uid && root.child('users').child($uid).child('status').val() == 'active'";
const dated = '$date.matches(/^[0-9]{4}-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$/)';
const limited = 'query.orderByKey && query.startAt != null && query.endAt != null && query.limitToFirst != null && query.limitToFirst <= 7';
const slots = ['BREAKFAST', 'LUNCH', 'DINNER', 'SNACK'];
const choices = list => list.map(x => "newData.val() == '" + x + "'").join(' || ');
const field = list => ({ '.validate': 'newData.isString() && (' + choices(list) + ')' });
const valueFields = ['mealId', 'goal', 'activity', 'diet'];
const absentValues = valueFields.map(key => "!newData.child('" + key + "').exists()").join(' && ');
const hasValues = 'newData.hasChildren(' + JSON.stringify(valueFields) + ')';
const validMeal = slots.map(slot => "($slot == '" + slot + "' && (" +
  choices(catalog.filter(entry => entry.slot === slot).map(entry => entry.id)) + '))').join(' || ');
const next = "(!data.exists() || newData.child('writeId').val() != data.child('writeId').val()) && " +
  "((!data.exists() && newData.child('revision').val() == 1) || (data.exists() && newData.child('revision').val() == data.child('revision').val() + 1))";

export const nutritionCalendarRules = {
  memberNutritionCalendar: { $uid: { days: {
    '.read': owner + ' && ' + limited,
    $date: {
      '.read': owner + ' && ' + dated,
      $slot: {
        '.write': owner + ' && ' + dated + ' && $slot.matches(/^(BREAKFAST|LUNCH|DINNER|SNACK)$/) && newData.exists()',
        '.validate': "newData.hasChildren(['schemaVersion','revision','writeId','deleted']) && " + next +
          " && ((newData.child('deleted').val() == true && " + absentValues + ") || (newData.child('deleted').val() == false && " + hasValues + '))',
        schemaVersion: { '.validate': 'newData.isNumber() && newData.val() == 1' },
        revision: { '.validate': 'newData.isNumber() && newData.val() >= 1 && newData.val() <= 2147483647 && newData.val() % 1 == 0' },
        writeId: { '.validate': 'newData.isString() && newData.val().matches(/^[A-Za-z0-9_-]{1,80}$/)' },
        deleted: { '.validate': 'newData.isBoolean()' },
        mealId: { '.validate': 'newData.isString() && (' + validMeal + ')' },
        goal: field(['FAT_LOSS', 'MUSCLE_GAIN', 'MAINTAIN']),
        activity: field(['LOW', 'MODERATE', 'HIGH']),
        diet: field(['REGULAR', 'VEGETARIAN']),
        $other: { '.validate': false },
      },
    },
  } } },
};

export function mergeNutritionCalendarRules(source) {
  return mergeNutritionBranches(source, nutritionCalendarRules, [
    'users', 'memberNutritionPlans', 'memberNutritionIntakes', 'memberNutritionGoals', 'exerciseVideos',
    'nutritionImageCatalog', 'exerciseImageCatalog',
  ]);
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const [file, output, ...other] = process.argv.slice(2);
  assert.ok(file && output && other.length === 0, 'Usage: node build-nutrition-calendar-rules.mjs <latest-rules.json> <new-output-dir>');
  writeNutritionReview(file, output, mergeNutritionCalendarRules, nutritionCalendarRules);
}
