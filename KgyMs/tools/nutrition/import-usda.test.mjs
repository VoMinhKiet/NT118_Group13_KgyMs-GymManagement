import { test } from "node:test";
import assert from "node:assert/strict";
import { csvRows, nutrientAmount, selectNutrients } from "./import-usda.mjs";

test("reads BOM, CRLF, escaped quotes, quoted commas and multiline descriptions", () => {
  const input = '\uFEFFid,description,amount\r\n1,"Rice, ""white""",0\r\n2,"Line 1\r\nLine 2",';
  assert.deepEqual([...csvRows(input)], [
    ["id", "description", "amount"],
    ["1", 'Rice, "white"', "0"],
    ["2", "Line 1\r\nLine 2", ""],
  ]);
  assert.throws(() => [...csvRows('1,"unterminated')], /Unclosed/);
});

test("only an actual zero becomes zero", () => {
  assert.equal(nutrientAmount(""), undefined);
  assert.equal(nutrientAmount("  "), undefined);
  assert.equal(nutrientAmount("0.0"), 0);
  assert.throws(() => nutrientAmount("-1"), /Invalid/);
  assert.throws(() => nutrientAmount("not available"), /Invalid/);
});

test("chooses a single energy record and retains USDA nutrient units", () => {
  const values = new Map([[2047, 123], [2048, 110], [1003, 7], [1004, 2], [1005, 25], [1093, 0], [1114, .2]]);
  const units = new Map([[2047, "KCAL"], [2048, "KCAL"], [1008, "KCAL"], [1003, "G"], [1004, "G"],
    [1005, "G"], [1093, "mg"], [1114, "UG"]]);
  assert.deepEqual(selectNutrients(values, units).macros[0], { id: 2048, amount: 110 });
  assert.deepEqual(selectNutrients(values, units).extras, [["SODIUM", 0], ["VITAMIN_D", .2]]);
  values.set(1008, 125);
  assert.deepEqual(selectNutrients(values, units).macros[0], { id: 1008, amount: 125 });
  assert.throws(() => selectNutrients(values, new Map(units).set(1114, "MG")), /Unexpected unit/);
});
