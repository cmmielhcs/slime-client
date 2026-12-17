# Slime Client

> [!IMPORTANT]
> **Slime Client is not a Minecraft copy.** It is only a client for Minecraft, like Lunar Client or other clients.
> **You need to buy Minecraft before you can use the client.**
>
> 👉 **[Buy Minecraft on the official website (minecraft.net)](https://www.minecraft.net/en-us/store/minecraft-java-bedrock-edition-pc)**

The source code of **Slime Client** – a Minecraft launcher and a client mod with modules,
cosmetics, emotes, minigames, friends, clans and more.

> **Source available, not open source.** You can read the code, build it for yourself and send
> fixes, but you may not re-upload it, release your own client from it or use it to cheat.
> See [LICENSE](LICENSE).

## What is in here

| Folder | What it is |
| --- | --- |
| `launcher/` | The Electron launcher (Windows): sign-in, versions, modpacks, Item Shop, friends, settings |
| `mods/<version>/` | The Slime Client mod for each Minecraft version (Fabric, plus Forge/NeoForge builds) |
| `mods/fml-common/` | Shared files for the Forge/NeoForge builds |

The Slime server (accounts, Slimepoints, shop, cosmetics you own) is **not** part of this
repository.

## Why changing the code gets you nothing

Everything that has value is decided on the Slime server, not in the client:

- Slimepoints, purchases, crates, the Lucky Wheel, the Battle Pass, quests, achievements and
  trades are calculated and checked by the server.
- Which cosmetics you own and wear comes from the server. A modified client can at most show
  something to *yourself* – other players only ever see what the server confirms.
- Sign-in uses your Microsoft/Minecraft account; nobody can act as another player.
- Owner and admin actions are checked on the server against the owner's account.

## Paid content is not included

Cosmetic textures, 3D models of the bundles, emote art, sounds and voice lines are not in this
repository. Builds from this source are for checking and improving the code; those items are
missing in them.

## Building

- **Launcher:** Node.js 20+, then `cd launcher`, `npm install`, `npm start`.
- **Mods:** JDK 25 (JDK 21 for `mods/1.21.1`), then `cd mods/<version>` and `./gradlew build`.

## Downloads

Only from the official Slime Client website and the launcher's built-in updater. Builds from
anywhere else are not official.

## Reporting a security problem

If you find a way to get Slimepoints or items you didn't earn, please don't use it – open an
issue titled "Security" without the details, and we will get in touch.
