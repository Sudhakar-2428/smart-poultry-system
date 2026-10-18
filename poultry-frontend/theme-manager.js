/**
 * SmartPoultry - Centralized Theme Management Engine
 * Supports: 'light', 'dark', 'system' (prefers-color-scheme).
 * Seamlessly adapts all CSS design tokens and persists preference.
 */
(function(window) {
  'use strict';

  const STORAGE_KEY = 'smartpoultry_theme';
  let currentTheme = localStorage.getItem(STORAGE_KEY) || 'system';
  let mediaQuery = null;

  function resolveSystemTheme() {
    return (window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches) ? 'dark' : 'light';
  }

  function applyTheme(theme) {
    currentTheme = theme;
    const resolved = (theme === 'system') ? resolveSystemTheme() : theme;

    document.documentElement.setAttribute('data-theme', resolved);
    document.documentElement.setAttribute('data-color-mode', theme);

    if (document.body) {
      if (resolved === 'dark') {
        document.body.classList.add('dark-theme');
      } else {
        document.body.classList.remove('dark-theme');
      }
    }

    // Sync theme select dropdowns across pages if present
    document.querySelectorAll('select#user-theme, select.theme-select-input').forEach(select => {
      if (select && select.value !== theme) {
        select.value = theme;
      }
    });

    window.dispatchEvent(new CustomEvent('themechange', { detail: { theme, resolved } }));
  }

  function handleMediaChange(e) {
    if (currentTheme === 'system') {
      applyTheme('system');
    }
  }

  function initTheme() {
    if (window.matchMedia) {
      mediaQuery = window.matchMedia('(prefers-color-scheme: dark)');
      if (mediaQuery.addEventListener) {
        mediaQuery.addEventListener('change', handleMediaChange);
      } else if (mediaQuery.addListener) {
        mediaQuery.addListener(handleMediaChange);
      }
    }

    applyTheme(currentTheme);

    // Apply on DOMContentLoaded if body wasn't ready
    if (document.readyState === 'loading') {
      document.addEventListener('DOMContentLoaded', () => applyTheme(currentTheme));
    }
  }

  function setTheme(theme, saveBackend = false) {
    if (!['light', 'dark', 'system'].includes(theme)) {
      theme = 'system';
    }
    localStorage.setItem(STORAGE_KEY, theme);
    applyTheme(theme);

    if (saveBackend && window.Api && window.Storage && window.Storage.getToken()) {
      window.Api.put('settings/notifications', { theme })
        .catch(err => console.debug('Theme setting sync to backend skipped:', err.message));
    }
  }

  function getTheme() {
    return currentTheme;
  }

  function getResolvedTheme() {
    return (currentTheme === 'system') ? resolveSystemTheme() : currentTheme;
  }

  window.ThemeManager = {
    initTheme,
    setTheme,
    getTheme,
    getResolvedTheme
  };

  // Immediate execution for instant styling
  initTheme();
})(window);
