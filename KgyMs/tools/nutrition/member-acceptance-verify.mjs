import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const files = process.argv.slice(2);
assert.equal(files.length, 3, 'Expected the tested candidate and both Verify artifacts');
const [candidate, deployed, proposed] = files.map(file =>
  JSON.parse(readFileSync(file, 'utf8').replace(/^\uFEFF/, '')));
assert.deepEqual(deployed, candidate, 'Deployed readback differs from the tested candidate');
assert.deepEqual(proposed, candidate, 'Verify proposed Rules differ from the tested candidate');
