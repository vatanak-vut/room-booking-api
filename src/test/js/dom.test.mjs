import assert from 'node:assert/strict';
import { test } from 'node:test';
import { setBusy } from '../../main/resources/static/js/dom.js';

// Only the parts of a real button that setBusy uses
const button = () => ({ textContent: 'Log in', disabled: false, dataset: {} });

test('a busy button is off and says what is happening', () => {
  const logIn = button();
  setBusy(logIn, 'Logging in…');
  assert.equal(logIn.disabled, true);
  assert.equal(logIn.textContent, 'Logging in…');
});

test('after that, the button works again with its old text', () => {
  const logIn = button();
  setBusy(logIn, 'Logging in…');
  setBusy(logIn);
  assert.equal(logIn.disabled, false);
  assert.equal(logIn.textContent, 'Log in');
});

test('busy twice still brings back the first text', () => {
  const logIn = button();
  setBusy(logIn, 'Logging in…');
  setBusy(logIn, 'Still trying…');
  setBusy(logIn);
  assert.equal(logIn.textContent, 'Log in');
});
