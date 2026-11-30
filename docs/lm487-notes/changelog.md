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
  Part B adds that constant). The Part C numbers (50 TP, level 30) are not pinned: that code is not on this branch.
- **`assets/legacymechanics/changelog/changelog.json` (new): seed content.** 4.8.5 (2026-11-28) and 4.8.6
  (2026-11-30) with the brief's exact ids, categories and wording; 4.8.7 (2026-11-30) with the owner's three entries
  sent by the lead mid-task (they replace the two in the conventions note): `487-changelog-ui` (HUD & Menus),
  `487-spar-first-hit-grace` (Sparring), `487-pu-mentor-tp-maxed` (Progression; Part C, built by the lead).
  `clientUpdate: true` on all three releases (15 entries).
- **`gui/ultra/UltraChangelogScreens.java` (new): the three pages on the hub screen** (no new screen id; title "What's
  new", `fitMenu()`):
  - `changelog` (What's new): header, then each release on the page: gold version, `| date | N changes | client
    update`, up to 3 gray `[Category] Title` lines (cut to one line with `...`) and "+N more in the notes"; a count
    line ("Releases 1-2 of 3, newest first."); staff get "Add entry: config/legacymechanics/changelog/entries/".
    Buttons: "Notes: <version>" for each release on the page, then one three-cell row: Category (or the active
    category, selected), Newest (dim on the first page), Older (dim on the last). A page holds at most two
    releases (one row of Notes buttons) and up to 9 release lines (8 for staff), at least one release. Filtered lists: `changelog:list:<category>[:<n>]` and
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
  (account UUID). `DifficultyEvents.onLogin`, after the `rejectWithoutClient` gate (Part D: real players only,
  keyed on the LM client with `hasNativeClient`, since DUK agents pass the gate; agents never get a notice), queues the line when the stored version is missing or older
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

1. **No em dashes.** The brief's seed text has "—" in three points (485-ff-informal, 485-dojo-rooms,
   486-board-post-logout) and the owner's 487-pu-mentor-tp-maxed has two. LM menu copy is ASCII only (the 4.8.6 guide
   precedent, `audit_no_section_sign.py`; `UltraStyle.wireText` turns "—" into "-" on the wire anyway), so they are
   written " - ". The join notice reads "Legacy Mechanics updated to 4.8.7 - see what's new". Wording otherwise exact.
2. **The 4.8.7 entries.** The conventions note gave two entries (`487-changelog`, `487-spar-first-hit-grace`); the lead
   then sent the owner's three (`487-changelog-ui`, `487-spar-first-hit-grace`, `487-pu-mentor-tp-maxed`), which are
   what ships and what the audit pins. The anti-rot check reads every manifest row (no hardcoded count), so Part C's
   row `lm-487-pu-mentor-tp-maxed` (4.8.7+) is covered by the same 4.8.7 release.
3. **Notes paging in one row.** A version's notes do not fit 300 px (4.8.6 is 37 lines), so they page (10 change lines a
   page: 4.8.7 3 pages, 4.8.6 5, 4.8.5 4). Instead of a second row, the left / right cells of the one button row step
   through the release's pages ("Previous page" / "Next page") and, at the ends, into the newer / older release
   ("Newer: 4.8.7" / "Older: 4.8.5"); "All releases" in the middle. No "<" / ">" (house rule: no leading "<").
4. **List rows.** Each release shows at most 3 change lines plus "+N more in the notes", each cut to one line with
   "..."; a list page holds at most two releases. Otherwise a page passes 300 px (the strict boot self-test caught a
   319 px Sparring filter with three releases on one page in the first rig run). Staff (one extra hint line) see 4.8.7
   alone on page 1; players see 4.8.7 and 4.8.6.
5. **Search and category filters are page ids** (`changelog:find:<words>`, `changelog:list:<category>`), covered by the
   brief's `changelog:**` item; plus `item(HUB, "changelog:categories:*", ...)` so the categories page with an active
   category keeps its title. Breadcrumbs therefore read "What's new > What's new" on a notes page (the brief's item
   title); left as specified.
6. **Staff More tile.** The brief says "next row if the row is full". With four or five recent searches the staff More
   page already has two recent-search rows and one more row is 311 px, so in that case the tile takes the free third
   cell of the last recent-search row. Players always get the free third cell of the Menu skins / HUD row.
7. **Close.** No Close button of its own: every LM menu already has the client's Close in the bottom band.
8. **`forget` for an offline player** resolves the name through Forge's `UsernameCache`.
9. **Staff subcommands** use `CommandAccess.staffLiteral`, so in game they need creative like every staff command
   (console unaffected).

## Probe results

Rig set `v487changelog` with the real client and screenshots (GUI 2, 3, 4), strict boot self-test
(`-Dlm.selftest.strict=true`): **32 PASS, 0 FAIL**
(`C:/Users/antho/DMZRig/results/v487-changelog/v487changelog/uiprobe-script.txt`, copy in
`docs/lm487-rig/changelog/uiprobe-script.txt`). Jar sha256 prefix `87f9efebc2218590` (built from this branch's source).

- BOOT: the self-test group with ChangelogData / ChangelogNotice / UltraChangelogScreens passed; built-in list: 3
  releases newest first, 15 entries, no problems.
- KEY: the key's action (`page:changelog` on hub, args `{}`) opens the list. On the real client, Controls has "Open the
  LM changelog" in "Legacy Mechanics", default unbound; bound to a free key (F13) and pressed through vanilla's
  `KeyMapping.click`, the What's new list opened (LM screen, title What's new, Notes buttons); unbound again after.
  (The first attempt bound F7, which DMZ Ultra uses for its Angel Path screen; the probe now picks a free key.)
- LIST: `/lm changelog`: 4.8.7, 4.8.6, 4.8.5 newest first across the pages with date, change count and the client update
  tag; Notes per release, Category, Newest dim on page 1, Older dim on the last page, "Release 3 of 3", Newest back.
- NOTES: `/lm changelog 4.8.6`: header "page 1 of 5", Client update badge, bold title in the system colour, category
  line, points, staff id; Next page walks all 5 pages (Previous page back), Older at the end opens 4.8.5, Newer from
  4.8.6 opens 4.8.7 (dim Newer there); `/lm changelog 9.9.9` opens nothing and says so in chat.
- SEARCH: `/lm changelog search dojo` filters (header, only dojo changes, Clear search); no match says so.
- CATEGORIES: ten categories with counts (empty ones dim), Show all (15) marked; Dojo narrows the list (Dojo selected
  in the Category cell); back on categories Dojo is marked.
- TILE / PLAYER: staff More has What's new on its own row under Staff Admin; deopped, the player's More has it in the
  third cell of the Menu skins row; the player's list shows 4.8.7 and 4.8.6 on page 1, no staff hint, no entry ids.
- NOTICE: the probe client's real (fresh) login got the line and is marked 4.8.7; a forgotten account is queued at login
  and sent after the 5 s delay (not before), one clickable chat line (click `/lm changelog`, hover), no menu packet at
  any step; the click's command opens the list; never again for 4.8.7; an account that saw 4.8.6 gets it, one that saw
  4.8.8 does not; a fake player is never queued.
- STAFF: `forget <player>` clears the record (queued at next login); `notice <player>` re-sends it (no menu); `status`
  names switch, notice, version, releases, entries and problems.
- OVERRIDE: a config file with the same id replaced 486-board-post-logout's title, `hidden` hid 485-dojo-hud (4.8.5
  shows 5 changes in the list), a 9.0.0 entry was skipped and named in status; `/lm changelog reload` picked it up
  live; removing the file and reloading brought the built-in entries back.
- FIT: 31 pages opened plus all 41 page ids built as player and staff are within 300 px (tallest 297 px). Client: GUI 3
  draws at scale 1.0 (panels 231-297 px), GUI 4 at 0.84-0.99 with no scroll; no cut label (`cut=true` count 0).

Older probe set on this jar: `v486` (combined) **128 PASS, 0 FAIL** (the 4.8.6 release count),
`C:/Users/antho/DMZRig/results/v487-changelog-v486/v486/uiprobe-script.txt`, copy
`docs/lm487-rig/changelog/v486-uiprobe-script.txt`.

Screenshots (1280x720 JPG from the 1080p shots), `docs/lm487-rig/changelog/`: `list-staff`, `list-player`,
`notes-486`, `notes-487`, `search-dojo`, `categories`, `list-dojo`, `more-staff`, `more-player` (each `-gs3`, `-gs4`),
and `key-press.jpg` (the list opening from the key press, mid fade-in).

Ultra GUI kit: `tools/ultra-gui-kit/test/fixtures/lm-specs.jsonl` gains `hub|changelog`, `hub|changelog:4.8.6`,
`hub|changelog:categories`; its `hub|more` record is replaced with this run's (with the What's new tile). Buttons
checked 80 px or wider; the kit's Java `LmCorpusTest` was not run (needs the KaiPath overlay build).

## Not verified

- The full matrix and the full crawl (owner rule: only the edited menus and flows).
- A real relog of the same account across a server restart (the probe drives `ChangelogNotice.onLogin` and the pulse
  directly; the record write and flush are the code the tutorials use).
- Clicking the chat line in the client UI (the probe runs the click's command, which is what the click sends).
- `/lm changelog` through Mohist's Bukkit command bridge (the rig is plain Forge); Mohist tab completion for the two
  player slots is wired but not exercised.
- Live reload of the four settings with `/lm admin reload` (plain `DifficultyConfig` fields, read at use).
- Part C's numbers in `487-pu-mentor-tp-maxed` (50 TP, level 30) are the owner's text, not pinned to code here.
- After merging Part B, `ConfigFieldHelp.class` needs re-baselining again (the lead's step).
