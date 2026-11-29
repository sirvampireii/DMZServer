## Part A: LM client required, no toggle (branch `lm-486-client`)

### What changed

- **`requireLmClient` is gone.** The field (`DifficultyConfig`) and its help line (`ConfigFieldHelp`) are removed, with
  no replacement key and no migration. Gson ignores the stale `"requireLmClient": false` line in live
  `legacymechanics.json` (proved on the rig, see below); the lead removes it at deploy.
- **The login gate stays and is unconditional.** `DifficultyEvents.onLogin` calls
  `LmNativeNetwork.rejectWithoutClient(player)` (one argument now). It rejects whenever the Forge login handshake
  lacks the `legacymechanics` mod and the `legacymechanics:native_ui` channel; the decision is the pure
  `mustReject(hasLmClient)` so the self-test can pin it. This is what stops server-side fake players (no handshake).
  The disconnect text is still `requiredClientMessage()`. Log line: `LM client required: turning away <name> (no LM
  client)`.
- **Hello version check.** `onServerHello` compares the hello's `clientVersion` with `AdaptiveDifficultyMod.VERSION`
  (`helloVersionMismatch`: non-blank and different). On a mismatch it disconnects on the main thread with
  `versionMismatchMessage`: "Your Legacy Mechanics client is version X, but this server runs version Y. Add
  LegacyMechanics-Y.jar to your mods folder (remove the old one), then join again." The rest of the hello handling
  (prefs, HUD, model sync) is skipped for that player. Log line: `LM client version mismatch: turning away ...`.
- **mods.toml:** `displayTest = "MATCH_VERSION"` for `legacymechanics` (was `IGNORE_SERVER_VERSION`). Nothing else in
  the file changed. **Read the deviation below: this setting does not enforce anything in Forge 47.**
- **Reworded "requireLmClient off" text:** `LmNativeNetwork` class doc, `Route.NO_CLIENT` doc, `decide` doc;
  `LmGuiNetwork.logClientGuiCapability` (doc + warn, now "the login gate was bypassed"), the `sendOpen` comment; `LmHud`
  class doc and `whenClientKnown` doc. The boot line now reads `LM menus ready on legacymechanics:native_ui protocol=1:
  the Legacy Mechanics client 4.8.6 is required (no toggle; other versions are turned away); the KaiPath bridge is
  gone.`
- **Self-test (`LmNativeSelfTest`):** the "requireLmClient must default to true" pin became: the field is gone
  (reflection); `rejectWithoutClient(ServerPlayer)` is the only shape and `mustReject` rejects without a client;
  `helloVersionMismatch` true for another version, false for the same / blank / null; the mismatch message names both
  versions and the install line; the shipped mods.toml's legacymechanics entry has `displayTest = "MATCH_VERSION"`
  (read from the mod file).
- **Audit:** the 4.8.2 checks that pinned `requireLmClient = true` (p58 "ships ON", E "defaults to true", E self-test
  pins, E rig `REQUIRE= REJECT=1`) were reworded to the no-toggle shape; new block `--- § lm 4.8.6 A ---` (11 checks).
- **Prestige-shop reference:** `ConfigFieldHelp.class` re-baselined (the help line is gone); note in
  `reference/README.md`.
- **Rig / probe:** `run.sh` loses `REQUIRE=1/0` (the off path it drove no longer exists); new `STALE_REQUIRE=1` writes
  the live file's stale line; `REJECT=1` waits for either turn-away line. `matrix.sh` reject stage uses
  `STALE_REQUIRE=1`, and a new optional **mismatch** stage runs with `OLD_LM_JAR=<older LM jar>`; `report.py` has a row
  for it. New probe `V486Client` (sets `v486client` and `v486`, also in the full crawl after V485Design).
- **Docs:** `docs/LM_CLIENT.md` (table + new "Client required (no toggle)" section), `docs/DEPLOY.md` (escape hatch
  removed), `tools/dmz-adaptive-difficulty/README.md`, `tools/lm-ui-probe/README.md`, and the one-line
  `requireLmClient` mention in the four `docs/KAIPATH_*.md` banners.

### Deviation: `displayTest = "MATCH_VERSION"` does not reject anything at the handshake

The brief assumes MATCH_VERSION makes Forge reject a client without LM or with another LM version at the login
handshake, like Legacy Textures. Checked in the Forge 47.4.10 jars on this machine:

- `HandshakeHandler.handleClientModListOnServer` only calls `NetworkRegistry.validateServerChannels(channels)`; the
  "Terminating connection with client, mismatched mod list" error fires only on a **channel** mismatch. The client's
  mod list is stored, never compared.
- `IExtensionPoint.DisplayTest` is read only by `ServerStatusPing` and `ForgeHooksClient` (the server-list ping / red
  X), nowhere in the login path.
- Legacy Textures' rejections come from its channel: `LtNetwork.PROTOCOL = LegacyTextures.VERSION` with
  `PROTOCOL::equals` on both sides. LM's `native_ui` channel is `acceptMissingOr("1")` (left alone, as the brief says).
- `AdaptiveDifficultyMod`'s constructor registers its own DisplayTest (`IGNORESERVERONLY`, accept anything), which
  replaces the mods.toml value at runtime anyway. I did not change that file (forbidden).

So in 4.8.6 the enforcement is the login gate (no LM) and the hello check (other LM version, disconnected a moment
after login rather than at the handshake). The rig mismatch stage below shows this. If the owner wants the true
handshake rejection, the way is LT's: register `native_ui` with a strict version predicate (e.g. protocol string =
`AdaptiveDifficultyMod.VERSION`, `::equals` on both sides). That changes the client side too (an LM client could no
longer join a server without the same LM) and goes against the brief's "leave the channel alone", so it is the lead's /
owner's call. The manifest row `lm-486-client-required` (lead-owned) says "Forge turns away at the handshake"; it should
be reworded to match what ships.

### Rig results

Rig: `C:\Users\antho\DMZRig\results\v486-client\` (Forge 47.4.10 test server, not Mohist). Committed copies in
`docs/lm486-rig/client/` (`uiprobe-script.txt`, plus server-log excerpts for the reject and mismatch stages). Three
stages, run by `run.sh` with the 4.8.6 Part A jar on the server:

- **join** (`v486client`, the same LM jar on the client, `STALE_REQUIRE=1`): **8 PASS / 0 FAIL.** A matching client
  joins and stays (handshake lists LM, hello 4.8.6 = server 4.8.6). A Forge fake player is turned away by
  `rejectWithoutClient`, and LM's `onLogin` called with its login event stops at the gate (no first-login bookkeeping,
  "LM client required: turning away V486Jin2" logged). Hello mismatch logic and message. The toggle field is gone and
  the stale `"requireLmClient": false` line (written by run.sh) loaded without error; LM's re-save drops it. Boot line:
  `the Legacy Mechanics client 4.8.6 is required (no toggle; other versions are turned away)`. Boot self-test OK.
- **reject** (KaiPath only, no LM client, stale line written): every join attempt was turned away:
  `LM client required: turning away LTProbe (no LM client)`, then `lost connection: This server needs the Legacy
  Mechanics client mod. Add LegacyMechanics-4.8.6.jar to your mods folder, then join again.` **PASS.**
- **mismatch** (the real `LegacyMechanics-4.8.5.jar` as the client): the Forge handshake let it in (no "mismatched mod
  list" line, as expected from the source reading above); its hello said 4.8.5 and the server disconnected it within a
  second: `lost connection: Your Legacy Mechanics client is version 4.8.5, but this server runs version 4.8.6. Add
  LegacyMechanics-4.8.6.jar to your mods folder (remove the old one), then join again.` **PASS for the hello check;
  the brief's "rejected at the handshake with the Forge mismatched-mod-list error" does not happen (see deviation).**

First join run: the fake-player login check posted the event on the whole Forge bus. Another mod's login listener
threw on the fake player's missing netty channel, and UiProbe's own login listener took the fake as the probe player,
so the client never got `uiquit` (I stopped it by hand). The probe now calls LM's `onLogin` directly with the same event;
the rerun above is the result that counts.

Not verified: a real DUK fake player (jin, VampireIII, ...) logging in. The rig has no DUK, so a Forge `FakePlayer`
stands in (no handshake data, the same thing the gate keys on). Not run on Mohist. The server-list red X from
MATCH_VERSION was not checked; it would not show anyway, because the constructor's DisplayTest overrides it.

### Concept doc updates

None (Part A touches no dojo/spar concept text).
