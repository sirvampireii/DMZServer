# LM 4.8.7 — part A (in-game changelog)

Branch `lm-487-changelog` (off f88ce982). Probe set `-Duiprobe.only=v487changelog` (also under `v487` and in the full
crawl right after `V484Menus.run`). Rig output: `C:/Users/antho/DMZRig/results/v487-changelog/v487changelog/`,
committed copy in `docs/lm487-rig/changelog/`.

Every player-visible LM change, in game: a What's new list on the hub, a notes page per version, a categories filter,
opened from a key, `/lm changelog`, a tile on hub More, and one clickable chat line at the first login after an
update. Built the way DUK 8.5.8's `/changelog` is (built-in JSON in the jar plus staff override files, release list /
version notes / category filter, join notice as a chat line), on LM's own native renderer.

## What changed

- **`data/ChangelogData.java` (new): the data.** One release = one LM version, one entry = one player-visible change
  (`id, version, date, title, category, clientUpdate, order, points`, plus `hidden` for overrides). Built-in list
  `assets/legacymechanics/changelog/changelog.json` in the jar; staff overrides `config/legacymechanics/changelog/
  entries/*.json` (a file holds one entry, a list, or `{"entries": [...]}`; files are read in name order, so the last
  file wins a clash). Same `id` replaces the built-in entry; `"hidden": true` (only `id` needed) hides it. A bad file
  or entry (bad JSON, no id, bad version or date, no title, a category outside the ten, a version newer than this
  server) is skipped with a WARN and listed in `/lm changelog status`; loading never throws. Releases group by
  version, sort newest first by `UltraVersion.compare`; a release's date is its newest entry's date and it is a
  client update when any entry is. `reload()` re-reads everything live. Categories: Difficulty, Sparring, Dojo,
  Prestige, Character, Rivals, Progression, HUD & Menus, Fixes, Admin.
  `selfTest()`: the built-in JSON loads with no problems; ids unique; categories valid; ASCII only; every version at
  or below `AdaptiveDifficultyMod.VERSION`; releases newest first; this version has a release; override replace and
  hidden rules on an in-memory list; a future version, an unknown category and bad JSON each give one problem; the
  numbers in the seed copy come from the code (`SparringSystem.SESSION_GRACE_PERIOD_MS`, `DojoCatalog.RANKED_GATE`,
  `BoardSpar.FF_SAVES`, `DojoWar.RING_WAIT_MS`, and `SparringSystem.FIRST_HIT_GRACE_PERIOD_MS` by reflection, since
  Part B adds that constant).
- **`assets/legacymechanics/changelog/changelog.json` (new): seed content.** 4.8.5 (2026-11-28) and 4.8.6
  (2026-11-30) with the brief's exact ids, categories and wording; 4.8.7 (2026-11-30) with `487-changelog` and
  `487-spar-first-hit-grace` (conventions wording). `clientUpdate: true` on all three releases.
- **`gui/ultra/UltraChangelogScreens.java` (new): the three pages on the hub screen** (no new screen id; title "What's
  new", `fitMenu()`):
  - `changelog` (What's new): header, then each release on the page: gold version, `| date | N changes | client
    update`, up to 3 gray `[Category] Title` lines (cut to one line with `...`) and "+N more in the notes"; a count
    line ("Releases 1-2 of 3, newest first."); staff get "Add entry: config/legacymechanics/changelog/entries/".
    Buttons: "Notes: <version>" for each release on the page, then one three-cell row: Category (or the active
    category, selected), Newest (dim on the first page), Older (dim on the last). Releases fill a page up to 9
    lines (8 for staff), at least one a page. Filtered lists: `changelog:list:<category>[:<n>]` and
    `changelog:find:<words>[:<n>]` (search; Clear search replaces the Category cell; "Nothing matches 'x'. Try one
    word, like dojo or spar." when empty).
  - `changelog:<version>[:<n>]` (notes): header "Version 4.8.6 | 2026-11-30 | page 1 of 4", badge "Client update -
    players needed the new mod version." (green) or "Server-side - nothing to download." (aqua); each change: bold
    title in its system's colour, gray category line (staff: `| id <id>`), `- ` points. One row: left cell Newer:
    <version> (or Previous page inside a long release), All releases, right cell Older: <version> (or Next page).
    Pages hold up to 10 change lines. Unknown version: a plain "There are no notes for version X" page.
  - `changelog:categories[:<category>]`: the ten categories with counts, two a row ("Dojo (6)"); the active one
    selected, empty ones dim; Show all (14).
  - Colours: the per-system accents the menus already use (`UltraStyle.systemAccent`): Difficulty `difficulty`,
    Sparring `spar`, Dojo `dojo`, Prestige `prestige`, Character `character`, Rivals `rival`, Progression `skills`,
    Admin `admin`; HUD & Menus and Fixes have no system accent and use the value ink. No new colours.
  - `selfTest()`: page ids round-trip; every change fits one notes page; every page id (each list page, each
    category, each notes page, categories, a search, an empty search, an unknown version) built as player and as
    staff is within the 300 px budget (`nativePanelHeight` of the built packet, footer included).
  - When `changelogEnabled` is false every changelog page says "The changelog is off on this server." and the More
    tile is hidden.
- **`UltraHubScreens`**: `open` routes `changelog` / `changelog:*` to `UltraChangelogScreens.open`. More gets a
  "What's new" `HubTile` (system `changelog`, `actionFor` -> `page:changelog`, the Menu skins mapping): players have
  it in the free third cell of the Menu skins / HUD row; staff (Staff Admin in that cell) get it on the next row, or,
  when four or five recent searches already take two rows, in the free third cell of the last recent-search row (an
  extra row there would be 311 px).
- **`PageRegistry`**: `p(HUB, "changelog", "What's new", "hub|more", ...)`, `p(HUB, "changelog:categories",
  "Categories", "hub|changelog", ...)`, `item(HUB, "changelog:categories:*", ...)`, `item(HUB, "changelog:**",
  "What's new", "hub|changelog")` (Spar Board pattern). `MUST_FIND`: changelog, what's new, update.
- **Key (`client/HudOverlay`)**: `changelogKey = new KeyMapping("Open the LM changelog", KEYSYM, GLFW_KEY_UNKNOWN,
  "Legacy Mechanics")`, registered in `onRegisterKeys` beside the HUD key, consumed in `onClientTick` (END) with
  `while (changelogKey.consumeClick())`, sending `LmNativeNetwork.sendAction("hub", "page:changelog", "{}")` when a
  player is in game. Unbound by default.
- **Command (`MechanicsCommands.changelogLiteral`, beside `hudLiteral`)**: `/lm changelog`, `/lm changelog
  <version>` (an unknown version says so in chat and opens nothing), `/lm changelog search <words>`; staff
  (`CommandAccess.staffLiteral` + `StaffAccess.denyUnlessStaff`): `reload` (counts, and the first problem if any),
  `status` (changelog on/off, join notice and delay, this version, releases, entries, override files, hidden, every
  load problem), `notice <player>` (send the line now), `forget <player>` (online player, or an offline one through
  Forge's `UsernameCache`). `/lm help` lists `/lm changelog`; Mohist tab completion knows the two player slots.
- **Join notice (`data/ChangelogNotice.java`, new)**: record key `lm_changelog_seen_version` in `LmPlayerStore`
  (account UUID). `DifficultyEvents.onLogin`, after the `rejectWithoutClient` gate (fake players never get there;
  `ChangelogNotice` also refuses a `FakePlayer`), queues the line when the stored version is missing or older
  (`UltraVersion.compare`); the 1 s server pulse in `onServerTick` sends it once `changelogNoticeDelaySeconds` have
  passed. The line: "Legacy Mechanics updated to 4.8.7 - see what's new [Open]", the whole line clickable
  (`RUN_COMMAND /lm changelog`, hover "Click to see what changed (runs /lm changelog)"). Marked seen and flushed at
  send time. Logout drops a queued line (it shows at the next login). Nothing on this path sends a menu.
- **`LmPlayerStore`**: `getString(Entity|CompoundTag, key, fallback)` and `putString(Entity, key, value)` in the
  getLong/putLong shape.
- **`DifficultyConfig`** (own group after the Momentum fields): `changelogEnabled = true`, `changelogJoinNotice =
  true`, `changelogNoticeDelaySeconds = 5` (clamped 0-600 where used), `changelogNoticeText` (default
  `DEFAULT_CHANGELOG_NOTICE`, `{version}` replaced). Help lines in `ConfigFieldHelp` after the Momentum lines;
  live with `/lm admin reload` like every setting.
- **Boot self-test** (`LmGuiNetwork`, after `SparringTutorial.selfTest()`): `ChangelogData.selfTest()`,
  `ChangelogNotice.selfTest()`, `UltraChangelogScreens.selfTest()`.
- **Audit**: block `--- § lm 4.8.7 A ---` in `sim/audit_ship_manifest.py` after the last 4.8.6 block (17 checks,
  including the anti-rot rule: every version a manifest row introduces from 4.8.5 on has a release in the built-in
  JSON, and no entry names a version newer than `AdaptiveDifficultyMod.VERSION`; verified to FAIL with the 4.8.7
  entries removed and one entry moved to 4.9.0).
- **Prestige-shop reference**: `ConfigFieldHelp.class` re-baselined (four help lines); note in `reference/README.md`.
  Part B adds a help line, so the lead re-baselines again after merging.
- **Docs**: `docs/LM_CLIENT.md` "What's new: the in-game changelog (4.8.7)" (key, command, pages, data, notice).

## Files

- `tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/data/ChangelogData.java` (new)
- `.../data/ChangelogNotice.java` (new)
- `.../gui/ultra/UltraChangelogScreens.java` (new)
- `tools/dmz-adaptive-difficulty/src/main/resources/assets/legacymechanics/changelog/changelog.json` (new)
- `.../client/HudOverlay.java`, `.../command/MechanicsCommands.java`, `.../command/LmCommandHelp.java`,
  `.../command/LmCommandSuggestions.java`, `.../config/DifficultyConfig.java`, `.../config/editor/ConfigFieldHelp.java`,
  `.../data/LmPlayerStore.java`, `.../event/DifficultyEvents.java`, `.../gui/ultra/PageRegistry.java`,
  `.../gui/ultra/UltraHubScreens.java`, `.../net/gui/LmGuiNetwork.java`
- `tools/dmz-adaptive-difficulty/reference/prestige-shop-228.1/.../ConfigFieldHelp.class`, `reference/README.md`
- `tools/dmz-adaptive-difficulty/sim/audit_ship_manifest.py` (block A)
- `tools/lm-ui-probe/src/com/dbzlegacy/uiprobe/V487Changelog.java` (new), `UiProbe.java` (sets, crawl, `uikeyrec`,
  tick wait), `UiClient.java` (`uikeypress` cue)
- `docs/LM_CLIENT.md`

## Deviations from the brief and why

RESULTS_PLACEHOLDER
