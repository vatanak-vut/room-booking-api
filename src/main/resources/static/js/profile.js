import { request } from './api.js';
import { byId, el } from './dom.js';
import { initials, roleText } from './text.js';

let latestLoad = 0;

// Asks the server each time, because an admin may have changed the name or role (A77)
export async function showProfile() {
  const load = ++latestLoad;
  const me = await request('/api/auth/me');
  if (load !== latestLoad) return;
  render(me);
  document.dispatchEvent(new CustomEvent('profile-loaded', { detail: me }));
}

export function forgetProfile() {
  latestLoad++;
  byId('profile-details').replaceChildren();
}

function render({ fullName, email, role }) {
  byId('profile-details').replaceChildren(el('section', { className: 'profile' },
    el('div', { className: 'profile-head' },
      el('span', { className: 'avatar', text: initials(fullName), hiddenFromReaders: true }),
      el('div', {}, el('h2', { text: fullName }), el('p', { text: roleText(role) }))),
    el('dl', {}, el('dt', { text: 'Email' }), el('dd', { text: email }))));
}
