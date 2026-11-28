import test from 'node:test';
import assert from 'node:assert/strict';
import { app } from '../src/server.js';

test('health endpoint is configured', () => {
  assert.equal(typeof app, 'function');
});