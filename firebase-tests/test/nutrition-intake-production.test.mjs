import assert from 'node:assert/strict';
import { mkdtempSync, rmSync, rmdirSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { test } from 'node:test';
import { applyVerifiedRules, confirmEmulatorReport, readEmulatorLog } from '../scripts/nutrition-intake-production.mjs';

const before = { rules: { exerciseVideos: { '.read': 'auth != null' } } };
const after = { rules: { ...before.rules, memberNutritionIntakes: {}, memberNutritionGoals: {} } };
const other = { rules: { ...before.rules, updatedByTeammate: { '.read': false } } };
const summary = [
  '# tests 4', '# pass 4', '# fail 0', '# cancelled 0', '# skipped 0', '# todo 0',
].join('\n');

test('release evidence rejects skipped or incomplete isolated tests', () => {
  confirmEmulatorReport(summary);
  confirmEmulatorReport(summary.replaceAll('#', 'ℹ'));
  assert.throws(() => confirmEmulatorReport(summary.replace('# skipped 0', '# skipped 3')));
  assert.throws(() => confirmEmulatorReport('PASS isolated Database Emulator'));
});

test('calendar release requires both suites to run without skips', () => {
  assert.throws(() => confirmEmulatorReport(summary, 8));
  const combined = summary.replace('# tests 4', '# tests 8').replace('# pass 4', '# pass 8');
  confirmEmulatorReport(combined, 8);
  assert.throws(() => confirmEmulatorReport(combined.replace('# skipped 0', '# skipped 1'), 8));
});

test('Windows PowerShell 5.1 Tee-Object UTF-16 log is accepted', () => {
  const folder = mkdtempSync(join(tmpdir(), 'kgyms-intake-test-'));
  const log = join(folder, 'emulator.log');
  try {
    writeFileSync(log, '\uFEFF' + summary.replaceAll('\n', '\r\n'), 'utf16le');
    confirmEmulatorReport(readEmulatorLog(log));
  } finally {
    rmSync(log);
    rmdirSync(folder);
  }
});

test('publish and rollback use the exact tested revision and verify full readback', async () => {
  let rules = before;
  let revision = '"one"';
  let writes = 0;
  const files = new Map();
  const transport = {
    get: async () => ({ rules, etag: revision }),
    syntaxCheck: async (next, tag) => { assert.ok(next.rules.exerciseVideos); assert.equal(tag, revision); },
    put: async (next, tag) => {
      assert.equal(tag, revision);
      rules = next;
      writes++;
      revision = '"r' + writes + '"';
    },
    record: (name, value) => files.set(name, value),
  };
  await applyVerifiedRules({ previous: before, next: after, ...transport });
  assert.deepEqual(files.get('live-before.json'), before);
  assert.deepEqual(files.get('live-after.json'), after);
  await applyVerifiedRules({ previous: after, next: before, ...transport });
  assert.deepEqual(rules, before);
  assert.equal(writes, 2);
});

test('unconditional endpoint, teammate changes, and a changed revision never trigger an overwrite', async () => {
  let writes = 0;
  let reads = 0;
  const common = {
    previous: before, next: after,
    syntaxCheck: async () => {},
    put: async () => { writes++; },
    record: () => {},
  };
  await assert.rejects(applyVerifiedRules({ ...common, get: async () => ({ rules: before, etag: null }) }), /conditional revision/);
  await assert.rejects(applyVerifiedRules({ ...common, get: async () => ({ rules: other, etag: '"two"' }) }), /earlier snapshot/);
  await assert.rejects(applyVerifiedRules({ ...common, get: async () => ({ rules: ++reads === 1 ? before : other, etag: '"two"' }) }), /changed during/);
  await assert.rejects(applyVerifiedRules({
    ...common,
    get: async () => ({ rules: before, etag: '"one"' }),
    syntaxCheck: async () => { throw Error('Rules API ignored If-Match'); },
  }), /ignored If-Match/);
  assert.equal(writes, 0);
});
