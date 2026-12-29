/* Shared helpers for the static Meeru mockup pages: icon sprite + car mounting. */
(function () {
  'use strict';

  const SPRITE = `
<svg xmlns="http://www.w3.org/2000/svg" style="display:none" aria-hidden="true">
  <symbol id="i-home" viewBox="0 0 24 24"><path d="M3 11l9-8 9 8v9a2 2 0 0 1-2 2h-4v-6H9v6H5a2 2 0 0 1-2-2z"/></symbol>
  <symbol id="i-car" viewBox="0 0 24 24"><path d="M3.5 13.5l1.8-4.8A2.2 2.2 0 0 1 7.4 7.3h9.2a2.2 2.2 0 0 1 2.1 1.4l1.8 4.8v4.3h-2.8v-1.8H6.3v1.8H3.5z"/><path d="M6.8 15.2h.02M17.2 15.2h.02" stroke-width="2.6"/></symbol>
  <symbol id="i-diag" viewBox="0 0 24 24"><path d="M3 12h4l2.2-7 4 14 2.2-7H21"/></symbol>
  <symbol id="i-music" viewBox="0 0 24 24"><path d="M9 18V5l11-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="17" cy="16" r="3"/></symbol>
  <symbol id="i-flag" viewBox="0 0 24 24"><path d="M5 21V4m0 0h12l-2.4 4.2L17 12.5H5"/></symbol>
  <symbol id="i-settings" viewBox="0 0 24 24"><circle cx="12" cy="12" r="3.2"/><path d="M12 2.5v3M12 18.5v3M4.4 4.4l2.1 2.1M17.5 17.5l2.1 2.1M2.5 12h3M18.5 12h3M4.4 19.6l2.1-2.1M17.5 6.5l2.1-2.1"/></symbol>
  <symbol id="i-power" viewBox="0 0 24 24"><path d="M12 3v9M6.4 6.4a8 8 0 1 0 11.2 0"/></symbol>
  <symbol id="i-rpm" viewBox="0 0 24 24"><path d="M4 18a9 9 0 1 1 16 0"/><path d="M12 18l4.2-5.4"/><circle cx="12" cy="18" r="1.4" fill="currentColor" stroke="none"/></symbol>
  <symbol id="i-coolant" viewBox="0 0 24 24"><path d="M14 14.8V5a2 2 0 0 0-4 0v9.8a4 4 0 1 0 4 0z"/><path d="M12 9v7"/></symbol>
  <symbol id="i-battery" viewBox="0 0 24 24"><rect x="2.5" y="8" width="17" height="8" rx="1.6"/><path d="M22 11v2M6.5 10.5v3M10 10.5v3M13 11.5h2"/></symbol>
  <symbol id="i-fuel" viewBox="0 0 24 24"><path d="M12 3s6 6.6 6 11a6 6 0 0 1-12 0c0-4.4 6-11 6-11z"/></symbol>
  <symbol id="i-speed" viewBox="0 0 24 24"><path d="M4 18a9 9 0 1 1 16 0"/><path d="M12 18l5-6"/><circle cx="12" cy="18" r="1.4" fill="currentColor" stroke="none"/></symbol>
  <symbol id="i-sun" viewBox="0 0 24 24"><circle cx="12" cy="12" r="4"/><path d="M12 2.5v2.6M12 18.9v2.6M2.5 12h2.6M18.9 12h2.6M5.3 5.3l1.8 1.8M16.9 16.9l1.8 1.8M5.3 18.7l1.8-1.8M16.9 7.1l1.8-1.8"/></symbol>
  <symbol id="i-clock" viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3.2 2"/></symbol>
  <symbol id="i-calendar" viewBox="0 0 24 24"><rect x="3.5" y="5" width="17" height="15.5" rx="2.4"/><path d="M3.5 10h17M8 3v4M16 3v4"/></symbol>
  <symbol id="i-pin" viewBox="0 0 24 24"><path d="M12 21.5s7-6.6 7-11.3a7 7 0 1 0-14 0c0 4.7 7 11.3 7 11.3z"/><circle cx="12" cy="10" r="2.6"/></symbol>
  <symbol id="i-phone" viewBox="0 0 24 24"><path d="M5 3h4l2 5-2.5 1.5a12 12 0 0 0 6 6L16 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 5a2 2 0 0 1 2-2z"/></symbol>
  <symbol id="i-wifi" viewBox="0 0 24 24"><path d="M2.2 8.8a15 15 0 0 1 19.6 0M5.4 12.4a10 10 0 0 1 13.2 0M8.6 16a5 5 0 0 1 6.8 0"/><circle cx="12" cy="19.4" r="1.2" fill="currentColor" stroke="none"/></symbol>
  <symbol id="i-bt" viewBox="0 0 24 24"><path d="M7 7l10 10-5 4V3l5 4L7 17"/></symbol>
  <symbol id="i-check" viewBox="0 0 24 24"><path d="M4 12.5l5 5L20 6.5"/></symbol>
  <symbol id="i-play" viewBox="0 0 24 24"><path d="M7 4.5l13 7.5-13 7.5z" fill="currentColor" stroke="none"/></symbol>
  <symbol id="i-arrow" viewBox="0 0 24 24"><path d="M4 12h16M14 6l6 6-6 6"/></symbol>
  <symbol id="i-mic" viewBox="0 0 24 24"><rect x="9" y="2.5" width="6" height="11" rx="3"/><path d="M5 11a7 7 0 0 0 14 0M12 18v3.5M8.5 21.5h7"/></symbol>
  <symbol id="i-wave" viewBox="0 0 24 24"><path d="M3 10v4M7 6.5v11M11 3v18M15 7v10M19 10v4"/></symbol>
  <symbol id="i-shield" viewBox="0 0 24 24"><path d="M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z"/><path d="M8.5 12l2.5 2.5 4.5-5"/></symbol>
  <symbol id="i-key" viewBox="0 0 24 24"><circle cx="7.5" cy="15.5" r="4"/><path d="M10.5 12.5L20 3M16 7l3 3M13.5 9.5l2 2"/></symbol>
  <symbol id="i-image" viewBox="0 0 24 24"><rect x="3" y="4.5" width="18" height="15" rx="2.4"/><circle cx="8.5" cy="10" r="1.6"/><path d="M4 17l5-5 4 4 3-3 5 5"/></symbol>
  <symbol id="i-qr" viewBox="0 0 24 24"><rect x="3" y="3" width="7" height="7" rx="1"/><rect x="14" y="3" width="7" height="7" rx="1"/><rect x="3" y="14" width="7" height="7" rx="1"/><path d="M14 14h3v3h-3zM20 14v.01M14 20h3M20 17v4M17 20v.01"/></symbol>
  <symbol id="i-sparkle" viewBox="0 0 24 24"><path d="M11 3l1.8 5.2L18 10l-5.2 1.8L11 17l-1.8-5.2L4 10l5.2-1.8zM18.5 14l.9 2.6 2.6.9-2.6.9-.9 2.6-.9-2.6-2.6-.9 2.6-.9z"/></symbol>
  <symbol id="i-moon" viewBox="0 0 24 24"><path d="M20 14.5A8.5 8.5 0 1 1 9.5 4a7 7 0 0 0 10.5 10.5z"/></symbol>
  <symbol id="i-palette" viewBox="0 0 24 24"><path d="M12 3a9 9 0 1 0 0 18c1.4 0 2.2-.9 2.2-2 0-1-.6-1.6-.6-2.5 0-1.1.9-2 2-2H18a3 3 0 0 0 3-3c0-4.7-4-8.5-9-8.5z"/><circle cx="7.8" cy="11" r="1.1" fill="currentColor" stroke="none"/><circle cx="10.5" cy="7.3" r="1.1" fill="currentColor" stroke="none"/><circle cx="15" cy="7.6" r="1.1" fill="currentColor" stroke="none"/></symbol>
  <symbol id="i-gauge2" viewBox="0 0 24 24"><path d="M4 17a8.5 8.5 0 1 1 16 0"/><path d="M12 17l3-4.5M7 17h.02M17 17h.02M6 10.5l.02.02M18 10.5l.02.02M12 6.5v.02" stroke-width="2.4"/></symbol>
</svg>`;

  // Inline usage: <span class="ic" data-ic="rpm"></span>  →  <svg class="ic"><use href="#i-rpm"/></svg>
  function expandIcons(root) {
    (root || document).querySelectorAll('[data-ic]').forEach((el) => {
      const name = el.getAttribute('data-ic');
      el.innerHTML = '<svg class="ic" aria-hidden="true"><use href="#i-' + name + '"/></svg>';
      el.removeAttribute('data-ic');
      el.classList.remove('ic');
      el.classList.add('ic-wrap');
    });
  }

  function mountCars(root) {
    (root || document).querySelectorAll('[data-car]').forEach((el) => {
      const cs = getComputedStyle(el);
      const o = {
        kind: el.getAttribute('data-kind') || 'sedan',
        paint: el.getAttribute('data-paint') || '#D61F2C',
        rim: el.getAttribute('data-rim') || 'sport',
        plate: el.getAttribute('data-plate') || 'LEB-1234',
        province: el.getAttribute('data-province') || 'punjab',
        accent: el.getAttribute('data-accent') || cs.getPropertyValue('--accent').trim() || '#FF3B4E',
        accentGlow: el.getAttribute('data-glow') || cs.getPropertyValue('--glow').trim() || '#FF7A88',
        lights: el.getAttribute('data-lights') !== 'off',
        plateShow: el.getAttribute('data-plate-show') !== 'off',
        id: el.getAttribute('data-uid') || undefined
      };
      el.innerHTML = MeeruCars.svg(o);
    });
  }

  function ready() {
    if (!document.body) return;
    // ?theme=blue → switch the page's theme class before the cars are mounted, so
    // their headlight / floor glow picks up that theme's accent.
    try {
      const th = new URLSearchParams(location.search).get('theme');
      if (th && /^[a-z]+$/.test(th) && document.documentElement.classList.contains('theme-' + th)) {
        document.documentElement.className = 'theme-' + th;
      }
    } catch (e) { /* ignore */ }
    document.body.insertAdjacentHTML('afterbegin', SPRITE);
    expandIcons();
    if (window.MeeruCars) mountCars();
    document.documentElement.setAttribute('data-mock-ready', '1');
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', ready);
  else ready();
})();
