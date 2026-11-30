# LM 4.8.6 build notes

LM client required with no toggle, dojo upgrades warn before destroying the master's builds, room boosts by tier,
challenge Kind and Wants with PU spars that need no damage and a ranked gate of 3, the Sparring & Dojo guide, and posts
that leave every open Spar Board.

| | |
|---|---|
| Branch | `lm-486` (off `main` at a4b5b760) |
| Manifest rows | `lm-486-client-required`, `lm-486-dojo-build-warning`, `lm-486-room-boost-tiers`, `lm-486-spar-challenge-kind-pu`, `lm-486-spar-dojo-tutorial`, `lm-486-board-post-logout`; checks in the `§ lm 4.8.6` blocks of `sim/audit_ship_manifest.py` |
| Probes | `V486Client`, `V486BuildWarn`, `V486RoomsBoard`, `V486Challenge`, `V486Guide`; all with `-Duiprobe.only=v486`, each alone with `v486client`, `v486buildwarn`, `v486roomsboard`, `v486challenge`, `v486guide` |
| Part notes | `docs/lm486-notes/` (`client.md` A, `buildwarn.md` B, `roomsboard.md` C F, `challenge.md` D, `guide.md` E) |
| Concept doc lines | `docs/lm486-notes/concept-doc-updates.md` (the concept docs are not in this repo) |
| Rig results (committed) | `docs/lm486-rig/` (one folder per part, `all/` the combined run) |

Built in five parts on their own branches and merged here. The version and the six manifest rows were done on this
branch directly.

## What shipped

- **A. Client required, no toggle.** `requireLmClient` is gone (field and help line). The login gate always turns
  away a player whose connection lacks LM; that is also what stops server-side fake players, which never handshake.
  A new hello check disconnects a client whose LM version differs from the server's, naming both versions. mods.toml
  `displayTest` is `MATCH_VERSION`. The boot line says the client is required with no toggle.
- **B. Build warning.** `DojoBuildRisk` works out the cells a purchase rebuilds and counts world blocks there that the
  generated hall would not place (air, blocks the rebuild puts back the same, the barrier shell, plinths, banner spots
  and blocks that change by themselves do not count). The upgrade page, the style pages and the banner picker/editor
  show a gold Notice line only when something is at risk, with the part and about how many blocks. Buy, style change
  and banner save re-check and refuse once when the builds changed since the page opened, reopening it with the fresh
  warning. Cached per dojo, built signature and purchase; dropped when the master places or breaks a block in the plot.
  Admin rebuild logs the count.
- **C. Room boosts by tier.** Meditation mastery 1.25x / 1.5x / 2x and training hall TP 1.5x / 2x / 3x at tiers
  1 / 2 / 3 (training on from tier 1). The BOOST pill names the multiplier really on the player, under the 4.8.5 E1
  rule. The upgrade lines say the next level's multiplier.
- **D. Challenge page and PU spars.** The challenge page has the Kind and Wants buttons (re-rendering the challenge
  page), names kind, want and wager, and carries the PU note. The challenge notice names the want. A session where
  either fighter trains Potential Unlock no longer fails for lack of damage; distance still ends it. Ranked gate 3.
- **E. Sparring & Dojo guide.** `SparringTutorial`: four steps, one mark per account (`lm_sparring_tutorial`), Skip or
  "Got it" marks it done, Sparring Home and Dojo Home open Step 1 until done; nothing else is ever rerouted. Replay:
  "How sparring works" on Sparring Home and "How sparring and dojos work" on Dojo Home.
- **F. Posts leave open boards.** `BoardRefresh` re-sends the Spar Board, once on the next tick, to everyone viewing it
  when a post leaves (logout, expiry, accept, unpost, staff removal), keeping their page (clamped).

## Deviations and things to know

- **A: `MATCH_VERSION` does not reject anyone at the Forge 47 handshake.** The handshake only compares network channel
  versions (that is where Legacy Textures' rejections come from); `displayTest` feeds the server-list ping, and LM's
  constructor registers its own accept-anything display test anyway. A client on another LM version gets in and is
  disconnected about a second later by the hello check. To reject at the handshake instead, the `native_ui` channel
  would need the LM version as its protocol with an exact match on both sides (the brief said to leave the channel
  alone, so it was not done). The manifest row says what ships.
- **A:** `ConfigFieldHelp.class` re-baselined in `reference/prestige-shop-228.1/` (it lost the help line).
- **B: a purchase now rebuilds only its part.** Since 4.7.68 `DojoService.buy` cleared `builtSignature`, which forced a
  whole-plot rebuild on every purchase, contradicting the 4.7.68 row ("a purchase rebuilds only its part") and this
  brief. That line is removed: a room upgrade rebuilds its room; the whole plot still rebuilds when the hall tier,
  style or banner changes. The buy goes ahead when the risk now is a subset of what the page showed. Elites read "the
  master's builds". The refusal text says the page now shows the fresh warning (it reopens by itself).
- **C: menu re-sends are guarded on the client.** Re-sent pages carry `"refreshOnly": true` and `LmClient` draws them
  only over the same page, so a refresh never pops the board open on someone who closed it (`net/gui/MenuRefresh`,
  documented in `docs/KAIPATH_GUI_PROTOCOL.md`, mirrored in the Ultra GUI kit). Every menu goes to the LM client since
  4.8.2, so nothing else renders these packets.
- **F:** the 15-minute expiry is swept once a second by `BoardSpar.pulse` (it ran only on board opens before, so an
  expired post never left an open board). The 15 minutes are unchanged.
- **D:** the movement check still runs only once both fighters have a recent hit, as before; running it alone would end
  a no-damage PU bout after ~6 s, against the brief's rig case. The challenge page shows 6 names when its text takes
  more than 4 rows (8 otherwise) to stay within 300 px.
- **E: copy trimmed to one line per row** (body text wraps at 57 characters; 23 of 24 rows were longer). Labels and
  facts kept; final copy in `docs/lm486-notes/guide.md`. Menus ban "teleport" (TP means training points): "sent to the
  poster's ring", "Warp away". Every number comes from a constant (`RANKED_GATE`, `SIGNUP_MS`, `FF_SAVES`,
  `FOUNDING_GRANT`, `BOUT_TIMEOUT_MS`).
- **E (lead fix at merge): Dojo Home with 2+ dojos.** The guide replay first took a row of its own there, which put
  Dojo Home at 308-321 px and moved "Your dojos" (caught by the 4.8.4 checks). It now takes the free third cell of the
  middle row with a short label ("How sparring works" when the full one does not fit). A master in 2+ dojos whose free
  style or banner pick still holds that cell has no replay button on Dojo Home until the pick is made; Sparring Home
  always has it.
- **Probes (lead):** `V486Challenge` starts after `V486RoomsBoard`'s steps in the combined set and the crawl (that
  probe ends by staff-cancelling the probe player's bout). Older probes adjusted for 4.8.6: the 4.8.4/4.8.5 stand-ins
  have seen the guide; the 4.8.4 and 4.8.5 ranked-gate checks read `RANKED_GATE` instead of 5.

## Verification

Per the owner's rule, only the edited menus and the changed flows were checked.

- build.sh: every audit passes, including the five `§ lm 4.8.6` blocks.
- Each part alone: client 8/0 (plus a no-client reject and a 4.8.5-client mismatch run), buildwarn 23/0,
  roomsboard 42/0, challenge 26/0, guide 28/0 (results and screenshots in `docs/lm486-rig/<part>/`).
- See the end of this file for the combined runs on the final jar.
- Not verified: a real DUK fake player (a Forge fake player stood in), Mohist, a real 5-minute PU bout (the clock was
  moved), a real race change or DMZ reset for the guide mark, the client dropping a refresh for a closed menu in game
  (boot self-test only), the real block place/break events dropping the build-risk cache.

## Deploy (when the owner asks)

Upload the 4.8.6 jar to the server `mods/` and the modpack together (clients must match exactly), remove the stale
`"requireLmClient": false` line from live `config/legacymechanics.json` (harmless if left), full restart, then confirm
the boot line and one no-client join attempt. After this, the server-side fake players (jin, Cylin, Zorbo, ...) that
joined without the client on 4.8.5 are turned away at login, as intended.

## Combined runs on the final jar

Jar `LegacyMechanics-4.8.6.jar`, SHA-256 `57c33787a2e9414f66d6e5014d3364c980e9e5e4da0df563aab2ecce0dd2a10d`.
Version 4.8.6 in `AdaptiveDifficultyMod.VERSION`, mods.toml, MANIFEST.MF and plugin.yml.

- `-Duiprobe.only=v486` (all five parts, no client rendering): **128 PASS / 0 FAIL** (`docs/lm486-rig/all/`).
- `v486guide` after the Dojo Home fix: **29 PASS / 0 FAIL** (`docs/lm486-rig/guide/uiprobe-script-final.txt`).
- Older sets on the 4.8.6 jar (the buy rebuild, room tiers, gate 3 and the guide touch their flows):
  `v484` **151 / 0**, `v485` **98 / 0** (`docs/lm486-rig/older-sets/`).
