import { request, requestOnce } from './api.js';
import { byId, el, showNotice } from './dom.js';
import { roleText } from './text.js';

let latestLoad = 0;
let latestCount = 0;
let confirmed; // what to do after a yes

export async function showUsers() {
  const load = ++latestLoad;
  const [waiting, users, me] = await Promise.all([
    request('/api/users/waiting?size=100'),
    request('/api/users?size=100'),
    requestOnce('/api/auth/me'),
  ]);
  if (load !== latestLoad) return;
  showCount(waiting.totalElements);
  byId('users-list').replaceChildren(
    card('Waiting for approval', waiting.content.map(renderWaiting), 'Nobody is waiting.'),
    card('Users', users.content.map((user) => renderUser(user, me))));
}

export function forgetUsers() {
  latestLoad++;
  showCount(0);
  byId('users-list').replaceChildren();
}

// The number in the menu, so an admin notices a new request (A78)
export async function updateWaitingCount() {
  const load = ++latestCount;
  const page = await request('/api/users/waiting?size=1').catch(() => null);
  if (page && load === latestCount) showCount(page.totalElements);
}

function showCount(count) {
  latestCount++;
  for (const place of document.querySelectorAll('.waiting')) {
    place.hidden = count === 0;
    place.querySelector('.badge').textContent = count;
  }
}

const card = (title, rows, empty) => el('section', { className: 'my-day' },
  el('h3', { text: title }),
  rows.length > 0 ? el('ul', {}, ...rows) : el('p', { className: 'no-users', text: empty }));

const row = (user, details, ...actions) => el('li', { className: 'user' },
  el('div', { className: 'user-text' }, el('p', { className: 'user-name', text: user.fullName }), el('p', { text: details })),
  el('div', { className: 'user-actions' }, ...actions));

const renderWaiting = (user) => row(user, user.email,
  el('button', { className: 'approve', text: 'Approve', label: `Approve ${user.fullName}`, onClick: (event) => approve(user, event.target) }),
  el('button', {
    className: 'cancel', text: 'Reject', label: `Reject ${user.fullName}`, onClick: () => ask({
      title: 'Reject this request?',
      what: `${user.fullName}, ${user.email}. The request is deleted. They can ask again later.`,
      yes: 'Reject',
      action: () => request(`/api/users/${user.id}`, { method: 'DELETE' }),
      done: `Rejected: ${user.fullName}`,
    }),
  }));

function renderUser(user, me) {
  const details = `${user.email}, ${roleText(user.role)}`;
  // Nobody should lock themselves out by mistake
  if (user.id === me.id) return row(user, `${details} (you)`);
  if (!user.active) {
    return row(user, `${details}, switched off`, el('button', {
      className: 'edit', text: 'Switch on', label: `Switch on ${user.fullName}`, onClick: () => ask({
        title: 'Switch on this account?',
        what: `${user.fullName} will be able to log in again.`,
        yes: 'Switch on',
        action: () => setActive(user, true),
        done: `Switched on: ${user.fullName}`,
      }),
    }));
  }
  return row(user, details, el('button', {
    className: 'cancel', text: 'Switch off', label: `Switch off ${user.fullName}`, onClick: () => ask({
      title: 'Switch off this account?',
      what: `${user.fullName} can’t use the app until you switch it on again. Their bookings stay.`,
      yes: 'Switch off',
      action: () => setActive(user, false),
      done: `Switched off: ${user.fullName}`,
    }),
  }));
}

const setActive = (user, active) => request(`/api/users/${user.id}`, { method: 'PATCH', body: { active } });
const reload = () => document.dispatchEvent(new CustomEvent('users-changed'));

async function approve(user, button) {
  button.disabled = true;
  try {
    await setActive(user, true);
    showNotice(`Approved: ${user.fullName} can log in now`, 'is-free');
  } catch (error) {
    showNotice(error.message);
  } finally {
    button.disabled = false;
    reload();
  }
}

function ask({ title, what, yes, action, done }) {
  confirmed = { action, done };
  showError();
  byId('user-title').textContent = title;
  byId('user-what').textContent = what;
  const button = byId('user-form').querySelector('[type=submit]');
  button.textContent = yes;
  button.classList.toggle('is-danger', yes !== 'Switch on');
  byId('user-dialog').showModal();
}

function showError(message) {
  byId('user-error').hidden = !message;
  byId('user-error').textContent = message ?? '';
}

byId('user-keep').addEventListener('click', () => byId('user-dialog').close());
byId('user-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const { action, done } = confirmed;
  const button = event.target.querySelector('[type=submit]');
  button.disabled = true;
  showError();
  try {
    await action();
    byId('user-dialog').close();
    showNotice(done);
  } catch (error) {
    showError(error.message);
  } finally {
    button.disabled = false;
    reload();
  }
});
