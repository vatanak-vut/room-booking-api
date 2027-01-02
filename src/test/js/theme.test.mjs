import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import vm from 'node:vm';

const file = new URL('../../main/resources/static/js/theme.js', import.meta.url);

// A small fake page, because theme.js is a normal script and can't be imported
function openPage({ saved, deviceIsDark }) {
  const store = new Map(saved ? [['theme', saved]] : []);
  const listeners = {};
  const listen = (type, action) => { listeners[type] = action; };
  const device = { matches: deviceIsDark, addEventListener: (type, action) => listen('device', action) };
  const root = { dataset: {} };
  const bar = {};
  const buttons = ['light', 'dark'].map((theme) => ({
    dataset: { setTheme: theme },
    setAttribute(name, value) { this[name] = String(value); },
  }));
  vm.runInNewContext(readFileSync(file, 'utf8'), {
    localStorage: { getItem: (key) => store.get(key) ?? null, setItem: (key, value) => store.set(key, value) },
    matchMedia: () => device,
    addEventListener: listen,
    document: { documentElement: root, querySelector: () => bar, querySelectorAll: () => buttons, addEventListener: listen },
  });
  return {
    theme: () => root.dataset.theme,
    barColor: () => bar.content,
    saved: () => store.get('theme'),
    pressed: () => buttons.filter((button) => button['aria-pressed'] === 'true').map((button) => button.dataset.setTheme),
    finishLoading: () => listeners.DOMContentLoaded(),
    tap: (theme) => listeners.click({ target: { closest: () => buttons.find((button) => button.dataset.setTheme === theme) ?? null } }),
    changeDevice: (isDark) => { device.matches = isDark; listeners.device(); },
  };
}

test('nothing saved: a dark device gives a dark page', () => {
  const page = openPage({ deviceIsDark: true });
  assert.equal(page.theme(), 'dark');
  assert.equal(page.barColor(), '#1c1d1f');
});

test('nothing saved: a light device gives a light page', () => {
  const page = openPage({ deviceIsDark: false });
  assert.equal(page.theme(), 'light');
  assert.equal(page.barColor(), '#ffffff');
});

test('a saved choice wins over the device', () => {
  assert.equal(openPage({ saved: 'light', deviceIsDark: true }).theme(), 'light');
});

test('a saved value that makes no sense is ignored', () => {
  assert.equal(openPage({ saved: 'purple', deviceIsDark: true }).theme(), 'dark');
});

test('the moon gives dark and the sun gives light, and the choice is saved', () => {
  const page = openPage({ deviceIsDark: false });
  page.tap('dark');
  assert.equal(page.theme(), 'dark');
  assert.equal(page.saved(), 'dark');
  page.tap('light');
  assert.equal(page.theme(), 'light');
  assert.equal(page.saved(), 'light');
});

test('a tap outside the two buttons changes nothing', () => {
  const page = openPage({ deviceIsDark: false });
  page.tap();
  assert.equal(page.theme(), 'light');
  assert.equal(page.saved(), undefined);
});

test('a tap on the mode that is already on keeps it and saves it', () => {
  const page = openPage({ deviceIsDark: true });
  page.tap('dark');
  assert.equal(page.theme(), 'dark');
  assert.equal(page.saved(), 'dark');
});

test('only the chosen button is marked as pressed', () => {
  const page = openPage({ deviceIsDark: true });
  page.finishLoading();
  assert.deepEqual(page.pressed(), ['dark']);
  page.tap('light');
  assert.deepEqual(page.pressed(), ['light']);
});

test('the page follows a device change only when nothing is saved', () => {
  const follows = openPage({ deviceIsDark: false });
  follows.changeDevice(true);
  assert.equal(follows.theme(), 'dark');

  const chosen = openPage({ saved: 'light', deviceIsDark: false });
  chosen.changeDevice(true);
  assert.equal(chosen.theme(), 'light');
});
