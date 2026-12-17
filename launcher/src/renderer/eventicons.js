/* Slime Client – 2.19: the icons of the rare events (server extras.js EVENTS[id].icon), 24x24 stroke SVG paths.
   Used by the launcher (live.js) and by tools/event-banners (the Discord banners). */
window.EVENT_ICONS = {
  xp: '<path d="M4 7l5 10M9 7 4 17"/><path d="M13 17V7h4a3 3 0 0 1 0 6h-4"/>',
  coin: '<circle cx="12" cy="12" r="8.5"/><path d="M14.8 9.2A3.2 3.2 0 0 0 12 8c-1.7 0-3 .9-3 2s1.3 1.6 3 2 3 .9 3 2-1.3 2-3 2a3.2 3.2 0 0 1-2.8-1.2M12 6.5V8M12 16v1.5"/>',
  crate: '<path d="M3.5 8 12 4l8.5 4v8L12 20l-8.5-4z"/><path d="M3.5 8 12 12l8.5-4M12 12v8M7.8 6l8.5 4"/>',
  tag: '<path d="M3 12V4h8l10 10-8 8z"/><circle cx="7.5" cy="8.5" r="1.6"/><path d="M11 15l4-4"/>',
  gift: '<path d="M4 11h16v9a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1zM3 7h18v4H3zM12 7v14M12 7S10.5 3 8 3a2 2 0 0 0 0 4M12 7s1.5-4 4-4a2 2 0 0 1 0 4"/>',
  quest: '<path d="M8 4h8v5a4 4 0 0 1-8 0z"/><path d="M16 5h3v2a3 3 0 0 1-3 3M8 5H5v2a3 3 0 0 0 3 3"/><path d="M12 13v4M8.5 20h7l-1-3h-5z"/>',
  game: '<rect x="2.5" y="7" width="19" height="11" rx="5.5"/><path d="M7.5 10.5v4M5.5 12.5h4"/><circle cx="15.5" cy="11.5" r="1"/><circle cx="18" cy="13.5" r="1"/>',
  clock: '<circle cx="12" cy="13" r="8"/><path d="M12 9v4l2.5 2M9 2h6"/>',
  shop: '<path d="M5 8h14l-1.2 11.1a2 2 0 0 1-2 1.9H8.2a2 2 0 0 1-2-1.9z"/><path d="M9 8V6.5a3 3 0 0 1 6 0V8"/>',
  bundle: '<rect x="3" y="3" width="7.5" height="7.5" rx="1.5"/><rect x="13.5" y="3" width="7.5" height="7.5" rx="1.5"/><rect x="3" y="13.5" width="7.5" height="7.5" rx="1.5"/><rect x="13.5" y="13.5" width="7.5" height="7.5" rx="1.5"/>',
  apex: '<path d="M12 2.5 21 9l-9 12.5L3 9z"/><path d="M3 9h18M8.5 9 12 21.5 15.5 9M8.5 9 12 2.5 15.5 9"/>',
  flame: '<path d="M12 21c-4 0-7-2.8-7-6.7C5 10 9 8 9 3.5c2.8 1.6 4.4 4.2 4.4 6.6.9-.7 1.5-1.8 1.6-3.2 2.3 1.9 4 4.7 4 7.4 0 3.9-3 6.7-7 6.7z"/><path d="M12 21c-1.7 0-3-1.2-3-3 0-2 2-3 2.3-5 1.6 1 3.7 2.8 3.7 5 0 1.8-1.3 3-3 3z"/>',
  mystery: '<path d="M3.5 8 12 4l8.5 4v8L12 20l-8.5-4z"/><path d="M10 9.5a2 2 0 1 1 2.8 1.9c-.5.2-.8.7-.8 1.2v.6M12 15.5v.5"/>',
  crown: '<path d="M3 8l4.5 4L12 5l4.5 7L21 8l-2 11H5z"/><path d="M5 19h14"/>',
  bolt: '<path d="M13 2 4 14h7l-1 8 9-12h-7z"/>',
};
window.eventIcon = (name, cls = '') => `<svg class="${cls}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${window.EVENT_ICONS[name] || window.EVENT_ICONS.bolt}</svg>`;
