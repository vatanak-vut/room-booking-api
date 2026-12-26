import { request } from './api.js';
import { byId, showNotice } from './dom.js';

const form = byId('password-form');

function showError(message) {
  byId('password-error').hidden = !message;
  byId('password-error').textContent = message ?? '';
}

function showPasswords(visible) {
  form.currentPassword.type = form.newPassword.type = visible ? 'text' : 'password';
}

byId('change-password').addEventListener('click', () => {
  form.reset();
  showPasswords(false);
  showError();
  byId('password-dialog').showModal();
});
byId('password-close').addEventListener('click', () => byId('password-dialog').close());
// Clear on every way of closing, so a password never stays in the page
byId('password-dialog').addEventListener('close', () => form.reset());
form.show.addEventListener('change', () => showPasswords(form.show.checked));

form.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (!form.currentPassword.value || !form.newPassword.value) {
    showError('Fill in both passwords.');
    return;
  }
  const button = form.querySelector('[type=submit]');
  button.disabled = true;
  showError();
  try {
    await request('/api/auth/me/password', {
      method: 'PUT',
      body: { currentPassword: form.currentPassword.value, newPassword: form.newPassword.value },
    });
    byId('password-dialog').close();
    showNotice('Password changed');
  } catch (error) {
    showError(error.message);
  } finally {
    button.disabled = false;
  }
});
