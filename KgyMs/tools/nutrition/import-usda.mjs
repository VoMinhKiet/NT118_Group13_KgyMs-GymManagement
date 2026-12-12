import { readFileSync, writeFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const datasets = {
  Foundation: { folder: "Foundation-2026", type: "foundation_food", release: "2026-10" },
  SrLegacy: { folder: "SR-Legacy-2018", type: "sr_legacy_food", release: "2018-04" },
};

// USDA kcal when present, then food-specific Atwater kcal, then general Atwater kcal.
const required = [[1008, 2048, 2047], [1003], [1005], [1004]];
const additional = [
  ["FIBER", "G", 1079],
  ["SUGAR", "G", 2000, 1063],
  ["SODIUM", "MG", 1093],
  ["SATURATED_FAT", "G", 1258],
  ["CHOLESTEROL", "MG", 1253],
  ["CALCIUM", "MG", 1087], ["POTASSIUM", "MG", 1092],
  ["IRON", "MG", 1089], ["MAGNESIUM", "MG", 1090],
  ["VITAMIN_A", "UG", 1106], ["VITAMIN_C", "MG", 1162], ["VITAMIN_D", "UG", 1114],
  ["THIAMIN", "MG", 1165], ["RIBOFLAVIN", "MG", 1166], ["NIACIN", "MG", 1167],
  ["VITAMIN_B6", "MG", 1175], ["FOLATE", "UG", 1190], ["VITAMIN_B12", "UG", 1178],
];

export function* csvRows(text) {
  const input = text.replace(/^\uFEFF/, "");
  let row = [];
  let field = "";
  let quoted = false;
  let closed = false;
  for (let i = 0; i < input.length; i++) {
    const character = input[i];
    if (quoted) {
      if (character !== '"') field += character;
      else if (input[i + 1] === '"') {
        field += '"';
        i++;
      } else {
        quoted = false;
        closed = true;
      }
    } else if (character === '"' && !closed && field.length === 0) {
      quoted = true;
    } else if (character === ",") {
      row.push(field);
      field = "";
      closed = false;
    } else if (character === "\r" || character === "\n") {
      if (character === "\r" && input[i + 1] === "\n") i++;
      row.push(field);
      if (row.length > 1 || field.length > 0) yield row;
      row = [];
      field = "";
      closed = false;
    } else {
      if (closed || character === '"') throw new Error("Unexpected character in CSV field");
      field += character;
    }
  }
  if (quoted) throw new Error("Unclosed CSV field");
  if (row.length > 0 || field.length > 0 || closed) yield [...row, field];
}

function* csvRecords(input, columns) {
  const rows = csvRows(input);
  const header = rows.next().value ?? [];
  const indexes = columns.map(column => header.indexOf(column));
  if (indexes.includes(-1)) throw new Error("Unexpected CSV columns: " + columns.join(", "));
  for (const row of rows) {
    if (row.length !== header.length) throw new Error("Inconsistent CSV row width");
    yield indexes.map(index => row[index]);
  }
}

export function nutrientAmount(raw) {
  if (raw.trim() === "") return undefined;
  const value = Number(raw);
  if (!Number.isFinite(value) || value < 0) throw new Error("Invalid nutrient amount: " + raw);
  return value;
}

export function selectNutrients(amounts, unitOf) {
  const from = (ids, unit) => {
    for (const id of ids) {
      if (!amounts.has(id)) continue;
      if (unitOf.get(id)?.toUpperCase() !== unit) throw new Error("Unexpected unit for USDA nutrient " + id);
      return { id, amount: amounts.get(id) };
    }
    return undefined;
  };
  const macros = required.map((ids, i) => from(ids, i === 0 ? "KCAL" : "G"));
  if (macros.some(value => value === undefined)) throw new Error("Missing energy or macro");
  const extras = additional.flatMap(([name, unit, ...ids]) => {
    const value = from(ids, unit);
    return value === undefined ? [] : [[name, value.amount]];
  });
  return { macros, extras };
}

function readSubset(root, datasetName, picks) {
  const dataset = datasets[datasetName];
  const csv = file => readFileSync(join(root, dataset.folder, file), "utf8");
  const idSet = new Set(picks.map(pick => pick.id));
  const sourceFoods = new Map();
  let releaseMatches = false;
  let srCount = 0;
  for (const [id, type, description, date] of csvRecords(csv("food.csv"),
    ["fdc_id", "data_type", "description", "publication_date"])) {
    if (type !== dataset.type) continue;
    if (date.startsWith(dataset.release)) releaseMatches = true;
    srCount++;
    if (idSet.has(Number(id))) sourceFoods.set(Number(id), description);
  }
  // SR Legacy was finalized in April 2018 and published to FDC in April 2019.
  if (datasetName === "SrLegacy" ? srCount !== 7793 : !releaseMatches) {
    throw new Error("Unexpected USDA release in " + dataset.folder);
  }
  const unitOf = new Map([...csvRecords(csv("nutrient.csv"), ["id", "unit_name"])]
    .map(([id, unit]) => [Number(id), unit]));
  const wanted = new Set([...required.flat(), ...additional.flatMap(([, , ...ids]) => ids)]);
  const amounts = new Map(picks.map(pick => [pick.id, new Map()]));
  for (const [foodId, nutrientId, raw] of csvRecords(csv("food_nutrient.csv"), ["fdc_id", "nutrient_id", "amount"])) {
    const food = amounts.get(Number(foodId));
    const nutrient = Number(nutrientId);
    if (!food || !wanted.has(nutrient)) continue;
    const value = nutrientAmount(raw);
    if (value === undefined) continue;
    if (food.has(nutrient) && food.get(nutrient) !== value) {
      throw new Error("Conflicting rows for FDC " + foodId + ", nutrient " + nutrientId);
    }
    food.set(nutrient, value);
  }

  return picks.map(pick => {
    const description = sourceFoods.get(pick.id);
    if (!description) throw new Error("Food " + pick.id + " not found in " + dataset.folder);
    try {
      return { ...pick, description, ...selectNutrients(amounts.get(pick.id), unitOf) };
    } catch (error) {
      throw new Error("FDC " + pick.id + ": " + error.message);
    }
  });
}

const kotlinString = value => JSON.stringify(value).replaceAll("$", "\\$");
const kotlinDouble = n => n.toString().includes(".") || n.toString().includes("e") ? n.toString() : n + ".0";

function kotlinSource(records) {
  const lines = [
    "package com.kgyms.app.data.model", "",
    "// Generated from selected USDA rows by tools/nutrition/import-usda.mjs.",
    "internal object UsdaNutritionFoods {",
  ];
  for (const row of records) {
    lines.push(
      "    val " + row.key + " = NutritionIngredient(",
      "        vi = " + kotlinString(row.vi) + ", en = " + kotlinString(row.en) + ",",
      "        grams = 100.0, fdcId = " + row.id + ",",
      "        usdaDescription = " + kotlinString(row.description) + ",",
      "        per100g = NutritionValues(" + row.macros.map(nutrient => kotlinDouble(nutrient.amount)).join(", ") + "),",
      "        dataset = UsdaDataset." + row.dataset + ", state = IngredientState." + row.state + ", energyNutrientId = " + row.macros[0].id + ",",
    );
    if (row.libraryId !== undefined) {
      lines.push("        libraryId = " + row.libraryId + ", libraryGroup = FoodGroup." + row.libraryGroup + ",");
    }
    if (row.extras.length > 0) {
      lines.push("        additionalPer100g = FoodNutrition(mapOf(");
      for (const [name, amount] of row.extras) {
        lines.push("            FoodNutrient." + name + " to " + kotlinDouble(amount) + ",");
      }
      lines.push("        )),");
    }
    lines.push("    )", "");
  }
  lines.push("    val libraryFoods = listOf(");
  const library = records.filter(row => row.libraryId !== undefined).map(row => row.key);
  while (library.length) lines.push("        " + library.splice(0, 8).join(", ") + ",");
  lines.push("    )", "}", "");
  return lines.join("\n");
}

if (fileURLToPath(import.meta.url) === resolve(process.argv[1] ?? "")) {
  const root = process.argv[2];
  const mode = process.argv[3];
  if (!root || !["--write", "--check"].includes(mode)) {
    throw new Error("Usage: node tools/nutrition/import-usda.mjs <dataset-root> --write|--check");
  }
  const picks = JSON.parse(readFileSync(join(here, "foods.json"), "utf8"));
  if (new Set(picks.map(pick => pick.key)).size !== picks.length) throw new Error("Duplicate food key");
  if (picks.some(pick => !Object.hasOwn(datasets, pick.dataset))) throw new Error("Unknown USDA dataset");
  const library = picks.filter(pick => pick.libraryId !== undefined);
  if (new Set(library.map(pick => pick.libraryId)).size !== library.length) throw new Error("Duplicate library ID");
  if (picks.some(pick => (pick.libraryId === undefined) !== (pick.libraryGroup === undefined))) {
    throw new Error("Library IDs and groups must be defined together");
  }
  const byKey = new Map(Object.keys(datasets).flatMap(dataset =>
    readSubset(root, dataset, picks.filter(pick => pick.dataset === dataset))).map(row => [row.key, row]));
  const records = picks.map(pick => byKey.get(pick.key));
  const output = join(here, "../../app/src/main/java/com/kgyms/app/data/model/UsdaNutritionFoods.kt");
  const source = kotlinSource(records);
  if (mode === "--write") writeFileSync(output, source, "utf8");
  else if (readFileSync(output, "utf8").replace(/\r\n/g, "\n") !== source) throw new Error("Generated data differs");
  for (const dataset of Object.keys(datasets)) {
    console.log(dataset + " " + datasets[dataset].release + ": " + records.filter(row => row.dataset === dataset).length + " verified foods");
  }
  for (const row of records) {
    const present = new Set(row.extras.map(([name]) => name));
    const missing = ["FIBER", "SUGAR", "SODIUM"].filter(name => !present.has(name));
    if (missing.length) console.log("FDC " + row.id + " (" + row.key + ") missing " + missing.join(", "));
  }
}
