import { request } from './api.js';
import { byId, showFieldError } from './dom.js';

const form = byId('register-form');

function showError(message) {
  byId('register-error').hidden = !message;
  byId('register-error').textContent = message ?? '';
}

function showPassword(visible) {
  form.password.type = visible ? 'text' : 'password';
}

export function forgetRegister() {
  form.reset();
  showPassword(false);
  showError();
  showFieldError(form.email);
}

form.show.addEventListener('change', () => showPassword(form.show.checked));
form.email.addEventListener('input', () => showFieldError(form.email));
form.addEventListener('submit', async (event) => {
  event.preventDefault();
  const button = form.querySelector('[type=submit]');
  button.disabled = true;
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
    button.disabled = false;
  }
});
