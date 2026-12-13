import assert from 'node:assert/strict';
import { createHash, randomUUID } from 'node:crypto';
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import { join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { mergeNutritionIntakeRules } from './build-nutrition-intake-rules.mjs';
import { mergeNutritionCalendarRules } from './build-nutrition-calendar-rules.mjs';

const project = 'kgyms-72c74';
const endpoint = 'https://kgyms-72c74-default-rtdb.asia-southeast1.firebasedatabase.app/.settings/rules.json';
const parse = text => JSON.parse(text.replace(/^\uFEFF/, ''));
const read = file => parse(readFileSync(file, 'utf8'));
const hash = file => createHash('sha256').update(readFileSync(file)).digest('hex');
const save = (folder, name, value) => writeFileSync(join(folder, name), JSON.stringify(value, null, 2) + '\n', { flag: 'wx' });

export function readEmulatorLog(file) {
  const bytes = readFileSync(file);
  const encoding = bytes[0] === 0xff && bytes[1] === 0xfe ? 'utf16le' : 'utf8';
  return bytes.toString(encoding).replace(/^\uFEFF/, '').replaceAll('\r', '');
}

export function confirmEmulatorReport(log, expected = 4) {
  // Accept both TAP and Node's default reporter from the previously shipped preparation tool.
  const summary = Object.fromEntries([...log.replace(/\u001b\[[0-9;]*m/g, '')
    .matchAll(/^\s*(?:#|ℹ)\s+(tests|pass|fail|cancelled|skipped|todo)\s+(\d+)\s*$/gm)]
    .map(([, key, value]) => [key, Number(value)]));
  assert.deepEqual(summary, { tests: expected, pass: expected, fail: 0, cancelled: 0, skipped: 0, todo: 0 },
    `The isolated Emulator must actually run all ${expected} tests`);
}

function reviewedRules(folder) {
  const log = join(folder, 'firebase-emulator.log');
  const report = readFileSync(join(folder, 'report.txt'), 'utf8');
  assert.match(report, /^PASS isolated Database Emulator\s*$/m, 'Missing successful isolated Emulator step');
  const receipt = join(folder, 'emulator-validation.json');
  const validation = existsSync(receipt) ? read(receipt) : {};
  assert.ok(validation.scope === undefined || validation.scope === 'Calendar', 'Unknown Rules review scope');
  const calendar = validation.scope === 'Calendar';
  confirmEmulatorReport(readEmulatorLog(log), calendar ? 8 : 4);
  const baseline = join(folder, 'rules-review', 'rules-baseline.json');
  const candidate = join(folder, 'rules-review', 'nutrition-intake.rules.json');
  const expectedHash = readFileSync(join(folder, 'rules-review', 'baseline.sha256'), 'utf8').trim();
  assert.equal(hash(baseline), expectedHash, 'Reviewed baseline hash changed');
  const reviewed = read(candidate);
  const merge = calendar ? mergeNutritionCalendarRules : mergeNutritionIntakeRules;
  assert.deepEqual(reviewed, parse(merge(readFileSync(baseline, 'utf8'))),
    'Reviewed candidate differs from the exact Nutrition Rules addition');
  if (existsSync(receipt)) {
    assert.equal(validation.rulesSha256, hash(candidate), 'Rules changed since Emulator run');
    assert.equal(validation.baselineSha256, hash(baseline), 'Baseline changed since Emulator run');
    assert.equal(validation.emulatorLogSha256, hash(log), 'Emulator log changed since validation');
    const suite = fileURLToPath(new URL('../test/nutrition-intake-rules.test.mjs', import.meta.url));
    assert.equal(validation.suiteSha256, hash(suite), 'Current Rules test suite differs from the reviewed run');
    if (calendar) {
      const calendarSuite = fileURLToPath(new URL('../test/nutrition-calendar-rules.test.mjs', import.meta.url));
      assert.equal(validation.calendarSuiteSha256, hash(calendarSuite), 'Calendar Rules test suite differs from the reviewed run');
    }
  }
  return { before: read(baseline), after: reviewed };
}

export async function applyVerifiedRules({ previous, next, get, syntaxCheck, put, record }) {
  const first = await get();
  record('live-before.json', first.rules);
  assert.deepEqual(first.rules, previous, 'Live Rules differ from the earlier snapshot. No publish was attempted.');
  const suppliedTag = first.etag;
  assert.ok(suppliedTag && suppliedTag !== '*', 'The Rules endpoint did not yield a conditional revision. Use the reviewed Console path.');
  await syntaxCheck(next, suppliedTag);
  const latest = await get();
  assert.deepEqual(latest.rules, previous, 'Live Rules changed during preparation. No publish was attempted.');
  assert.equal(latest.etag, suppliedTag, 'Live Rules changed during preparation. No publish was attempted.');
  // A failed write or lost response is never retried automatically against a fresh Rules revision.
  let failure;
  try { await put(next, suppliedTag); } catch (error) { failure = error; }
  const verified = await get();
  record('live-after.json', verified.rules);
  if (failure && !sameJson(verified.rules, next)) throw failure;
  assert.deepEqual(verified.rules, next, 'Readback differs from the proposed Rules. Reconcile manually with the backup.');
}

function sameJson(actual, expected) {
  try { assert.deepEqual(actual, expected); return true; } catch { return false; }
}

async function transport() {
  assert.ok(!process.env.FIREBASE_DATABASE_EMULATOR_HOST && !process.env.FIREBASE_TOKEN,
    'Use a normal Firebase CLI login without emulator variables or legacy tokens');
  const require = createRequire(new URL('../package.json', import.meta.url));
  const auth = require('firebase-tools/lib/auth.js');
  const api = require('firebase-tools/lib/apiv2.js');
  const { requireAuth } = require('firebase-tools/lib/requireAuth.js');
  const account = auth.getGlobalDefaultAccount();
  assert.ok(account?.user, 'No signed-in Firebase CLI account in this Windows profile');
  await requireAuth({ project, user: account.user, tokens: account.tokens }, true);
  const token = await api.getAccessToken();
  assert.ok(token, 'Firebase CLI did not supply an OAuth token');
  return async (method, suffix, etag, rules) => {
    const headers = { Authorization: 'Bearer ' + token };
    if (method === 'GET') headers['X-Firebase-ETag'] = 'true';
    else {
      headers['Content-Type'] = 'application/json';
      headers['If-Match'] = etag;
    }
    return fetch(endpoint + suffix, {
      method, headers, body: rules && JSON.stringify(rules), redirect: 'error',
      signal: AbortSignal.timeout(20_000),
    });
  };
}

async function main() {
  const [mode, input, output] = process.argv.slice(2);
  if (mode === 'ValidateLog' && input && (!output || output === 'Calendar')) {
    confirmEmulatorReport(readEmulatorLog(input), output === 'Calendar' ? 8 : 4);
    return;
  }
  if (mode === 'ValidateReview' && input && !output) {
    reviewedRules(resolve(input));
    return;
  }
  assert.ok(['Preview', 'Publish', 'Verify', 'Rollback'].includes(mode) && input && output, 'Supply a mode, review or release folder, and new output folder');
  const folder = resolve(input), out = resolve(output);
  const pair = mode === 'Rollback'
    ? { before: read(join(folder, 'proposed.json')), after: read(join(folder, 'live-before.json')) }
    : reviewedRules(folder);
  if (mode === 'Rollback') {
    const merge = pair.before.rules.memberNutritionCalendar && !pair.after.rules.memberNutritionCalendar
      ? mergeNutritionCalendarRules : mergeNutritionIntakeRules;
    assert.deepEqual(pair.before, parse(merge(JSON.stringify(pair.after))),
      'Rollback files do not describe the verified additive Nutrition release');
    assert.deepEqual(read(join(folder, 'live-after.json')), pair.before, 'Rollback requires a verified publication');
  }
  mkdirSync(out);
  const record = (name, value) => save(out, name, value);
  record('proposed.json', pair.after);
  console.log('Release evidence: ' + out);
  const request = await transport();
  const get = async () => {
    const response = await request('GET', '', null, null);
    assert.equal(response.status, 200, 'Read of live Rules failed');
    const rules = await response.json();
    assert.deepEqual(Object.keys(rules), ['rules'], 'Unexpected Firebase Rules response');
    return { rules, etag: response.headers.get('etag') };
  };
  if (mode === 'Preview') {
    const live = await get();
    record('live-before.json', live.rules);
    assert.deepEqual(live.rules, pair.before, 'Live Rules changed. Generate and test a new additive candidate.');
    console.log('PASS read-only comparison. Rules ETag available: ' + Boolean(live.etag));
    return;
  }
  if (mode === 'Verify') {
    const live = await get();
    record('live-after.json', live.rules);
    assert.deepEqual(live.rules, pair.after, 'Live Rules differ from the reviewed candidate');
    console.log('PASS read-only verification of the deployed Nutrition Rules.');
    return;
  }
  const syntaxCheck = async (rules, etag) => {
    // The Firebase CLI uses dryRun=true to validate without releasing.
    // A failed conditional dry-run proves the endpoint honors the guard before the real write.
    const result = await request('PUT', '?dryRun=true', '"kgyms-m4-never-a-valid-revision-' + randomUUID() + '"', rules);
    assert.equal(result.status, 412, 'Rules API did not confirm conditional protection. No Rules were published.');
    const syntax = await request('PUT', '?dryRun=true', etag, rules);
    assert.equal(syntax.status, 200, 'Server declined syntax validation or the Rules revision changed');
  };
  const put = async (rules, etag) => {
    const result = await request('PUT', '', etag, rules);
    assert.equal(result.status, 200, 'Conditional Rules update failed');
  };
  await applyVerifiedRules({ previous: pair.before, next: pair.after, get, syntaxCheck, put, record });
  console.log('PASS verified ' + mode + ' readback for ' + project + '.');
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  main().catch(error => { console.error('STOP: ' + error.message); process.exitCode = 1; });
}
