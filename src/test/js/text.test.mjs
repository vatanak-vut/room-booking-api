import assert from 'node:assert/strict';
import { test } from 'node:test';
import { initials, roleText } from '../../main/resources/static/js/text.js';

test('shows a role as a normal word', () => {
  assert.equal(roleText('MEMBER'), 'Member');
  assert.equal(roleText('ADMIN'), 'Admin');
});

test('initials are the first letters of the first and last word', () => {
  assert.equal(initials('Vut Vatanak'), 'VV');
  assert.equal(initials('Dara Mean Sok'), 'DS');
});

test('a name with one word gives one letter', () => {
  assert.equal(initials('dara'), 'D');
});

test('initials ignore extra spaces and work with Khmer names', () => {
  assert.equal(initials('  Dara   Sok '), 'DS');
  assert.equal(initials('វុធ វឌ្ឍនៈ'), 'វវ');
});
