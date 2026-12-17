// Keeps ads out of the Skindex window. Ad networks change all the time, so instead of a list of what to block
// this only lets through what the site itself needs: anything else from another host never loads.
const ALLOWED = /^(?:[\w-]+\.)*minecraftskins\.com$|^(?:challenges|cdnjs)\.cloudflare\.com$|^fonts\.(?:gstatic|googleapis)\.com$/;

// the empty boxes the blocked ads leave behind
const AD_CSS = `
  .ads, .antiblock-wrapper, .top-ads, .bottom-ads, .content-ads, .download_ads, .download_ads_title, .cmp_ads, ins.adsbygoogle,
  #vm-takeover, #venatus-video-container, .qc-cmp-cleanslate, [id^="google_ads"], [class*="vm-placement"],
  [id^="vm-av"], [data-ad-slot] { display: none !important; }
`;

function allowed(url) {
  try {
    const u = new URL(url);
    return !/^(?:https?|wss?):$/.test(u.protocol) || ALLOWED.test(u.hostname);
  } catch {
    return false;
  }
}

function blockAds(session, onBlocked) {
  session.webRequest.onBeforeRequest((details, callback) => {
    const ok = allowed(details.url);
    if (!ok && onBlocked) onBlocked(details.url);
    callback({ cancel: !ok });
  });
}

module.exports = { blockAds, allowed, AD_CSS };
