import { allowedPage, isAdmin } from './access.js';
import { forgetAllBookings, showAllBookings } from './all-bookings.js';
import { isLoggedIn, logIn, logOut, requestOnce } from './api.js';
import { forgetBookingForm } from './booking-form.js';
import './change-password.js';
import { forgetDay, keepOldRooms, refresh, showDay, showNextDay, showPreviousDay } from './day.js';
import { byId, showFieldError, showProblem } from './dom.js';
import { forgetMyBookings, showMyBookings } from './my-bookings.js';
import { forgetProfile, showProfile } from './profile.js';
import { initials, roleText } from './text.js';

const REFRESH_EVERY_MS = 60_000;
const VIEWS = ['login-view', 'day-view', 'my-view', 'all-view', 'profile-view'];
const PAGES = {
  '#': { view: 'day-view', list: 'rooms', show: refresh },
  '#my-bookings': { view: 'my-view', list: 'my-list', show: showMyBookings },
  '#all-bookings': { view: 'all-view', list: 'all-list', show: showAllBookings },
  '#profile': { view: 'profile-view', list: 'profile-details', show: showProfile },
};

let me; // empty until the profile is loaded

function showView(shown) {
  for (const view of VIEWS) byId(view).hidden = view !== shown;
}

function openLogin(message) {
  logOut();
  forgetDay();
  forgetMyBookings();
  forgetAllBookings();
  forgetProfile();
  forgetBookingForm();
  showMe();
  document.querySelectorAll('dialog[open]').forEach((dialog) => dialog.close());
  showPassword(false);
  showView('login-view');
  showLoginError(message);
}

function showLoginError(message) {
  byId('login-error').hidden = !message;
  byId('login-error').textContent = message ?? '';
}

function showPassword(visible) {
  const form = byId('login-form');
  form.show.checked = visible;
  form.password.type = visible ? 'text' : 'password';
}

// The page is in the address (#my-bookings), so the phone's back button works
const currentPage = () => allowedPage(location.hash, me);

function markTab() {
  const current = currentPage();
  for (const link of document.querySelectorAll('.side a')) {
    if (link.getAttribute('href') === current) link.setAttribute('aria-current', 'page');
    else link.removeAttribute('aria-current');
  }
}

async function openPage() {
  if (!isLoggedIn()) {
    openLogin();
    return;
  }
  // Only an admin may open this page, so wait for the role
  if (location.hash === '#all-bookings' && !me) {
    await loadMe();
    if (!isLoggedIn()) return;
  }
  // The address must match the page that shows
  if (location.hash === '#all-bookings' && currentPage() === '#') history.replaceState(null, '', '/');
  showView(PAGES[currentPage()].view);
  markTab();
  scrollTo(0, 0);
  await reload();
}

const reload = () => run(PAGES[currentPage()].show);
const reloadInPlace = () => run(() => PAGES[currentPage()].show({ keepOrder: true }));

function showMe(profile) {
  me = profile;
  const setText = (selector, text) => document.querySelectorAll(selector).forEach((place) => { place.textContent = text; });
  // Without the profile, the links must still say where they go
  setText('.my-name', me?.fullName ?? 'Profile');
  setText('.my-role', me ? roleText(me.role) : '');
  setText('.my-initials', me ? initials(me.fullName) : '');
  byId('all-tab').hidden = !isAdmin(me);
}

async function loadMe() {
  if (me) return;
  try {
    const profile = await requestOnce('/api/auth/me');
    if (isLoggedIn()) showMe(profile);
  } catch {
    // The page works without the profile; the next refresh tries again
  }
}

// If the login has ended, the login screen is already open and there is nothing to show here
async function run(action, retry = action) {
  const page = currentPage();
  loadMe();
  try {
    await action();
  } catch (error) {
    if (!isLoggedIn() || (page === '#' && keepOldRooms())) return;
    showProblem(byId(PAGES[page].list), error.message, () => run(retry));
  }
}

byId('login-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = event.target;
  const button = form.querySelector('button');
  button.disabled = true;
  showLoginError();
  showFieldError(form.email);
  try {
    await logIn(form.email.value, form.password.value);
    form.reset();
    await openPage();
  } catch (error) {
    if (error.code === 'EMAIL_DOMAIN_NOT_ALLOWED') {
      showFieldError(form.email, error.message);
      form.email.focus();
    } else {
      showLoginError(error.message);
    }
  } finally {
    button.disabled = false;
  }
});

byId('login-form').show.addEventListener('change', ({ target }) => showPassword(target.checked));
byId('email').addEventListener('input', ({ target }) => showFieldError(target));
document.addEventListener('login-ended', (event) => openLogin(event.detail));
document.addEventListener('profile-loaded', ({ detail }) => showMe(detail));
document.addEventListener('bookings-changed', ({ detail }) => (detail?.keepOrder ? reloadInPlace() : reload()));
document.addEventListener('day-picked', ({ detail }) => run(() => showDay(detail), refresh));
window.addEventListener('hashchange', openPage);
byId('log-out').addEventListener('click', () => {
  // The next person starts on the day view
  history.replaceState(null, '', '/');
  openLogin();
});
byId('next-day').addEventListener('click', () => run(showNextDay, refresh));
byId('previous-day').addEventListener('click', () => run(showPreviousDay, refresh));
byId('refresh-again').addEventListener('click', async ({ target }) => {
  target.textContent = 'Trying…';
  await reload();
  target.textContent = 'Try again';
});

// Keep the page fresh while someone looks at it, and when they come back to it
const canReload = () => isLoggedIn() && !document.hidden;
setInterval(() => canReload() && reloadInPlace(), REFRESH_EVERY_MS);
document.addEventListener('visibilitychange', () => canReload() && reload());

openPage();
