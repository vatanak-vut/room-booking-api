import { allowedPage, isAdmin, needsAdmin } from './access.js';
import { forgetAllBookings, showAllBookings } from './all-bookings.js';
import { isLoggedIn, logIn, logOut, requestOnce } from './api.js';
import { forgetBookingForm } from './booking-form.js';
import { forgetCalendar, showCalendar } from './calendar.js';
import './change-password.js';
import { forgetDay, keepOldRooms, refresh, showDay, showNextDay, showPreviousDay } from './day.js';
import { byId, showFieldError, showProblem } from './dom.js';
import { forgetHome, showHome } from './home.js';
import { forgetMyBookings, showMyBookings } from './my-bookings.js';
import { forgetProfile, showProfile } from './profile.js';
import { forgetRegister } from './register.js';
import { initials, roleText } from './text.js';
import { forgetUsers, showUsers, updateWaitingCount } from './users.js';

const REFRESH_EVERY_MS = 60_000;
const VIEWS = ['login-view', 'register-view', 'home-view', 'day-view', 'my-view', 'all-view', 'profile-view', 'users-view', 'calendar-view'];
const PAGES = {
  '#': { view: 'home-view', list: 'home', show: showHome },
  '#rooms': { view: 'day-view', list: 'room-list', show: refresh },
  '#my-bookings': { view: 'my-view', list: 'my-list', show: showMyBookings },
  '#all-bookings': { view: 'all-view', list: 'all-list', show: showAllBookings },
  '#calendar': { view: 'calendar-view', list: 'calendar-days', show: showCalendar },
  '#profile': { view: 'profile-view', list: 'profile-details', show: showProfile },
  '#users': { view: 'users-view', list: 'users-list', show: showUsers },
};

let me; // empty until the profile is loaded

function showView(shown) {
  for (const view of VIEWS) byId(view).hidden = view !== shown;
}

function openLogin(message) {
  logOut();
  forgetHome();
  forgetDay();
  forgetMyBookings();
  forgetAllBookings();
  forgetProfile();
  forgetUsers();
  forgetCalendar();
  forgetRegister();
  forgetBookingForm();
  showMe();
  document.querySelectorAll('dialog[open]').forEach((dialog) => dialog.close());
  showPassword(false);
  showView('login-view');
  showLoginError(message);
  showLoginNote();
}

function showLoginNote(message) {
  byId('login-note').textContent = message ?? '';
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
    // On a phone, these open from Profile (A78, A79, A80)
    const isInProfile = link.id === 'profile-tab' && ['#all-bookings', '#users', '#calendar'].includes(current);
    const isCurrent = link.getAttribute('href') === current || isInProfile;
    if (isCurrent) link.setAttribute('aria-current', 'page');
    else link.removeAttribute('aria-current');
  }
}

async function openPage() {
  if (!isLoggedIn()) {
    openLogin();
    if (location.hash === '#register') showView('register-view');
    return;
  }
  // Only an admin may open these pages, so wait for the role
  if (needsAdmin(location.hash) && !me) {
    await loadMe();
    if (!isLoggedIn()) return;
  }
  // The address must match the page that shows
  if (location.hash && currentPage() === '#') history.replaceState(null, '', '/');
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
  for (const link of document.querySelectorAll('.admin-link')) link.hidden = !isAdmin(me);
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
  loadMe().then(() => isAdmin(me) && page !== '#users' && updateWaitingCount());
  try {
    await action();
  } catch (error) {
    if (!isLoggedIn() || (page === '#rooms' && keepOldRooms())) return;
    showProblem(byId(PAGES[page].list), error.message, () => run(retry));
  }
}

byId('login-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = event.target;
  const button = form.querySelector('button');
  button.disabled = true;
  showLoginError();
  showLoginNote();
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
document.addEventListener('calendar-day', ({ detail }) => {
  // A new address, so the back button returns to the last page
  history.pushState(null, '', '/#rooms');
  showView('day-view');
  markTab();
  scrollTo(0, 0);
  run(() => showDay(detail), refresh);
});
document.addEventListener('users-changed', () => reload());
document.addEventListener('registered', () => {
  history.replaceState(null, '', '/');
  openLogin();
  showLoginNote('Request sent. Ask an admin to approve your account, then log in here.');
});
document.addEventListener('profile-loaded', ({ detail }) => showMe(detail));
document.addEventListener('bookings-changed', ({ detail }) => (detail?.keepOrder ? reloadInPlace() : reload()));
document.addEventListener('day-picked', ({ detail }) => run(() => showDay(detail), refresh));
window.addEventListener('hashchange', openPage);
byId('log-out').addEventListener('click', () => {
  // The next person starts on Home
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
