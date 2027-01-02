// Not a module: it must run before the page is drawn, or dark mode starts with a white flash
(() => {
  const KEY = 'theme';
  const BAR_COLORS = { light: '#ffffff', dark: '#1c1d1f' };
  const device = matchMedia('(prefers-color-scheme: dark)');

  function currentTheme() {
    const saved = localStorage.getItem(KEY);
    if (saved === 'light' || saved === 'dark') return saved;
    return device.matches ? 'dark' : 'light';
  }

  function markButtons() {
    for (const button of document.querySelectorAll('[data-set-theme]')) {
      button.setAttribute('aria-pressed', button.dataset.setTheme === currentTheme());
    }
  }

  function applyTheme() {
    const theme = currentTheme();
    document.documentElement.dataset.theme = theme;
    document.querySelector('meta[name="theme-color"]').content = BAR_COLORS[theme];
    markButtons();
  }

  applyTheme();
  // The buttons don't exist yet on the first run
  document.addEventListener('DOMContentLoaded', markButtons);
  device.addEventListener('change', applyTheme);
  // Another tab changed the choice
  addEventListener('storage', applyTheme);
  document.addEventListener('click', ({ target }) => {
    const button = target.closest('[data-set-theme]');
    if (!button) return;
    localStorage.setItem(KEY, button.dataset.setTheme);
    applyTheme();
  });
})();
