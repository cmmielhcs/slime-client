// Which launcher this is: the normal one (with the Slime server: shop, friends, quests, gifts, world hosting, updates)
// or the offline edition – no Slime server at all, every cosmetic unlocked and owner rights for this PC (nothing can
// be given to anyone, there is no one to give it to). Set by src/edition.json at build time (build-offline.ps1);
// SLIME_OFFLINE=1 tries it in a dev run.
let offline = false;
try {
  offline = require('../edition.json').offline === true;
} catch {
  // no edition file: the normal launcher
}
if (process.env.SLIME_OFFLINE === '1') offline = true;

module.exports = { offline };
