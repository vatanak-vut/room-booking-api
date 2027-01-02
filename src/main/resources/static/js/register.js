import { request } from './api.js';
import { byId, setBusy, showFieldError } from './dom.js';
import { hidePasswords } from './password-eye.js';

const form = byId('register-form');

function showError(message) {
  byId('register-error').hidden = !message;
  byId('register-error').textContent = message ?? '';
}

export function forgetRegister() {
  form.reset();
  hidePasswords(form);
  showError();
  showFieldError(form.email);
}

form.email.addEventListener('input', () => showFieldError(form.email));
form.addEventListener('submit', async (event) => {
  event.preventDefault();
  const button = form.querySelector('[type=submit]');
  setBusy(button, 'Sending…');
  showError();
  try {
    const body = { fullName: form.fullName.value, email: form.email.value, password: form.password.value };
    await request('/api/auth/register', { method: 'POST', body });
    document.dispatchEvent(new CustomEvent('registered'));
  } catch (error) {
    if (error.code === 'EMAIL_DOMAIN_NOT_ALLOWED') {
      showFieldError(form.email, error.message);
      form.email.focus();
    } else {
      showError(error.message);
    }
  } finally {
    setBusy(button);
    // A button that is off loses the keyboard's place
    if (document.activeElement === document.body) button.focus();
  }
});
