// Text is always set as text, never as HTML, so a booking's purpose can't run code
export function el(tag, options = {}, ...children) {
  const node = document.createElement(tag);
  if (options.className) node.className = options.className;
  if (options.text !== undefined) node.textContent = options.text;
  if (options.onClick) node.addEventListener('click', options.onClick);
  if (options.hiddenFromReaders) node.setAttribute('aria-hidden', 'true');
  node.append(...children.filter(Boolean));
  return node;
}

export const byId = (id) => document.getElementById(id);
