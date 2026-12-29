// Text is always set as text, never as HTML, so a booking's purpose can't run code
export function el(tag, options = {}, ...children) {
  const node = document.createElement(tag);
  if (options.className) node.className = options.className;
  if (options.text !== undefined) node.textContent = options.text;
  if (options.label) node.setAttribute('aria-label', options.label);
  if (options.onClick) node.addEventListener('click', options.onClick);
  if (options.hiddenFromReaders) node.setAttribute('aria-hidden', 'true');
  node.append(...children.filter(Boolean));
  return node;
}

export function showProblem(container, message, onRetry) {
  container.classList.remove('is-loading');
  container.replaceChildren(el('div', { className: 'message' },
    el('p', { className: 'error', text: message }),
    el('button', { className: 'primary', text: 'Try again', onClick: onRetry })));
}

// The error goes in the element with the field's id + "-error"
export function showFieldError(field, message) {
  const error = byId(`${field.id}-error`);
  error.hidden = !message;
  error.textContent = message ?? '';
  field.setAttribute('aria-invalid', Boolean(message));
}

let noticeTimer;

export function showNotice(text, color = '') {
  clearTimeout(noticeTimer);
  byId('notice').className = `notice ${color}`;
  byId('notice').textContent = text;
  noticeTimer = setTimeout(() => { byId('notice').textContent = ''; }, 5000);
}

export const byId = (id) => document.getElementById(id);
