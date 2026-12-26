import { isLoggedIn, logIn, logOut, request } from './api.js';
import { forgetDay, refresh, showDay, showNextDay, showPreviousDay, showProblem } from './day.js';
import { byId } from './dom.js';

const REFRESH_EVERY_MS = 60_000;
const LOGGED_OUT_CODES = ['UNAUTHORIZED', 'USER_INACTIVE'];

function openLogin(message) {
  logOut();
  forgetDay();
  byId('day-view').hidden = true;
  byId('login-view').hidden = false;
  showLoginError(message);
}

function showLoginError(message) {
  byId('login-error').hidden = !message;
  byId('login-error').textContent = message ?? '';
}

async function openDay() {
  byId('login-view').hidden = true;
  byId('day-view').hidden = false;
  await run(async () => {
    const [me] = await Promise.all([request('/api/auth/me'), showDay()]);
    byId('my-name').textContent = me.fullName;
  });
}

// Shows the problem, or goes back to the login screen if the login has ended
async function run(action, retry = action) {
  try {
    await action();
  } catch (error) {
    if (error.code === 'USER_INACTIVE') openLogin('Your account is switched off. Ask an admin for help.');
    else if (LOGGED_OUT_CODES.includes(error.code)) openLogin('Your login has ended. Log in again.');
    else showProblem(error.message, () => run(retry));
  }
}

byId('login-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = event.target;
  const button = form.querySelector('button');
  button.disabled = true;
  showLoginError();
  try {
    await logIn(form.email.value, form.password.value);
    form.reset();
    await openDay();
  } catch (error) {
    showLoginError(error.message);
  } finally {
    button.disabled = false;
  }
});

byId('log-out').addEventListener('click', () => openLogin());
byId('next-day').addEventListener('click', () => run(showNextDay, refresh));
byId('previous-day').addEventListener('click', () => run(showPreviousDay, refresh));

// Keep the page fresh while someone looks at it, and when they come back to it
function refreshIfVisible() {
  if (isLoggedIn() && !document.hidden && !byId('day-view').hidden) run(refresh);
}
setInterval(refreshIfVisible, REFRESH_EVERY_MS);
document.addEventListener('visibilitychange', refreshIfVisible);

if (isLoggedIn()) openDay();
else openLogin();
