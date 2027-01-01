import { isLoggedIn, logIn, logOut, requestOnce } from './api.js';
import { forgetBookingForm } from './booking-form.js';
import './change-password.js';
import { forgetDay, keepOldRooms, refresh, showDay, showNextDay, showPreviousDay } from './day.js';
import { byId, showFieldError, showProblem } from './dom.js';
import { forgetMyBookings, showMyBookings } from './my-bookings.js';

const REFRESH_EVERY_MS = 60_000;
const VIEWS = ['login-view', 'day-view', 'my-view'];

function showView(shown) {
  for (const view of VIEWS) byId(view).hidden = view !== shown;
}

function openLogin(message) {
  logOut();
  forgetDay();
  forgetMyBookings();
  forgetBookingForm();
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
const onMyBookings = () => location.hash === '#my-bookings';

function markTab() {
  const current = onMyBookings() ? '#my-bookings' : '#';
  for (const link of byId('tabs').querySelectorAll('a')) {
    if (link.getAttribute('href') === current) link.setAttribute('aria-current', 'page');
    else link.removeAttribute('aria-current');
  }
}

async function openPage() {
  if (!isLoggedIn()) {
    openLogin();
    return;
  }
  showView(onMyBookings() ? 'my-view' : 'day-view');
  markTab();
  scrollTo(0, 0);
  await reload();
}

const reload = () => run(onMyBookings() ? showMyBookings : loadDay);
const reloadInPlace = () => run(onMyBookings() ? showMyBookings : () => loadDay({ keepOrder: true }));

async function loadDay(options) {
  const [me] = await Promise.all([requestOnce('/api/auth/me'), refresh(options)]);
  byId('my-name').textContent = me.fullName;
}

// If the login has ended, the login screen is already open and there is nothing to show here
async function run(action, retry = action) {
  const onDay = !onMyBookings();
  try {
    await action();
  } catch (error) {
    if (!isLoggedIn() || (onDay && keepOldRooms())) return;
    showProblem(byId(onDay ? 'rooms' : 'my-list'), error.message, () => run(retry));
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
