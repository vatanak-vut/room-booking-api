// The eye in a password box: closed means hidden, open means the password shows (A72)
function setVisible(box, visible) {
  box.querySelector('input').type = visible ? 'text' : 'password';
  box.querySelector('.eye').setAttribute('aria-pressed', visible);
}

export function hidePasswords(form) {
  for (const box of form.querySelectorAll('.password')) setVisible(box, false);
}

for (const box of document.querySelectorAll('.password')) {
  const eye = box.querySelector('.eye');
  // The cursor stays in the box, so the phone's keyboard stays open
  eye.addEventListener('mousedown', (event) => event.preventDefault());
  eye.addEventListener('click', () => setVisible(box, eye.getAttribute('aria-pressed') !== 'true'));
}
