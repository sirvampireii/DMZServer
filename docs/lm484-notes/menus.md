## Parts H, I, J (menus) — branch `lm-484-menus`

### H: a maxed upgrade page shows the room, not the whole map

- `DojoPictures.maxed(DojoState, upgrade)` (new): one picture, the built part alone. A room track uses
  `cu_<part>_3_<style>` (its top level, e.g. `cu_trophy_hall_3_ki`). The rings use `cu_arena_<hall tier>_<style>`,
  the same close-up the ring pages already use (a ring's look follows the hall tier). Caption "Fully built".
  Capacity returns an empty array, as `upgrade()` does.
- `UltraDojoScreens.openUpgrade`: picture clients get `maxed(...)` on a maxed page and `upgrade(...)` (Now / After /
  Where) while tiers are left. The text branch is unchanged, so text clients keep the starred map. Capacity's maxed
  page is unchanged: no picture, no map, "Fully built. Nothing more to buy here.", a dim "Fully upgraded".

### I: tap a disciple's name to promote

- Members (master view), disciple row: the name button opens `dojo_promote_ask:<uuid>`. "View" (where "Make elite"
  was) opens the member page `dojo_member:<uuid>`. The row has no other promote control. For the master, the
  explanation line now reads "Tap a name to make them an elite; you confirm first." (one line). It replaces the old
  elites/title line so the page stays within 300 px. What an elite can do and the 2-elite limit are on the confirm
  page, and the title is on each member page. Members now shows 4 a page (`MEMBERS_SHOWN` 6 -> 4): a full page of 6
  with the pager was already about 325 px before this change, over the budget, and the Recruit and Your dojos rows
  need room.
- Elite row: the name opens the member page (where war rights live). "Step down" stays on the right, unchanged.
- New confirm page `openPromoteAsk` ("Make X an elite?"): elites now (n of 2), what an elite can do, and the rule
  that blocks it in red before the click. When a rule blocks it, the confirm is dim ("Make elite - 2 already" or
  "Make elite - not yet"). The right button is "View their page". Confirm (`do:dojo_promote_list:<uuid>`) runs
  `DojoService.promote`. On success it goes back to Members with the result. On a refusal it stays on the ask page,
  and the reason shows inline.
- `DojoService.promoteProblem` (new) holds promote's existing checks unchanged: master only, must be a disciple,
  not already elite, at most 2, the 3-day minimum. `promote` calls it. The member page's own "Make elite"
  (`do:dojo_promote`, reopens the member page) is unchanged. `PageRegistry` has `dojo_promote_ask:**`
  ("Make elite", parent Members).

### J: no banner item needed

- Pick / change page (`bannerPicker`): "Design a banner here" (the editor) is first, with "Design your banner here:
  any base colour and up to 6 pattern layers. No banner item needed." The "Craft any banner (6 wool and a
  stick...)" copy and the "Check again" re-scan are gone. If the master happens to carry banners, "You can also
  copy a banner you carry. It stays yours." and the copy rows follow (owner pick: the copy list stays as a
  convenience).
- Founding step 3 (`openBanner`): "Design a banner here" (confirm style, first), then "Use a default banner for now
  (<colour>)". Carried banners appear as optional "Copy: ..." rows (`FOUNDING_COPIES_SHOWN` = 2: with 4, the page
  was 333 px, over the 300 px budget). The "You
  carry no banner" line and the "Check again" button are gone. After a design, the page shows "Your banner" and the
  editor button reads "Change your banner in the editor". A founding with no banner still flies the style default.
- The editor works while founding (`DojoBannerEditor.founding(p)`: no dojo and a draft with a name and a style).
  It starts from the draft's banner or the style colour, and the card says "Saving: free, for your new dojo" and "No
  banner item needed." "Use this banner (free)" puts the design into the founding draft (`DojoFounding.useDesign`)
  and opens the founding confirm. "Start over" goes back to where the founding design started.
- Save never reads the inventory: the editor has no `bannerAt` / `banners(` call. A master's Save still goes
  through `DojoService.setBanner` (first banner free, then 20 Dojo Points and the 12-hour lock). The founding Save
  writes the draft, and `DojoService.found` stores it. Nothing is ever consumed.
- Copy changes: the confirm page says "Nothing is taken from your inventory." (was "Your banner item stays in your
  inventory."). The copy-flow refusal says "That banner isn't in your inventory any more. Design one ... instead."
  `setBanner` with no base says "Design your banner in the editor first. No banner item is needed."

### Files

- `dojo/DojoPictures.java`: `maxed()`
- `dojo/DojoService.java`: `promoteProblem()`, `promote()` uses it, and the `setBanner` no-base copy
- `gui/ultra/UltraDojoScreens.java`: `openUpgrade` (H), `openMembers`, `openPromoteAsk`, routing and
  `ACT_PROMOTE_LIST` (I)
- `gui/ultra/PageRegistry.java`: `dojo_promote_ask:**`
- `gui/ultra/DojoFounding.java`: `openBanner`, `bannerPicker`, `openConfirm` copy, `useDesign` / `draftReady` /
  `draftHasBanner`
- `gui/ultra/DojoBannerEditor.java`: founding mode
- `sim/audit_ship_manifest.py`: block "§ lm 4.8.4 H I J" (6 checks). The 4.7.78 founding check now looks for "No
  banner item needed." instead of the removed "Craft any banner" copy.
- `sim/audit_ultra_actions.py`: `dojo_promote_list` known
- Probe: `tools/lm-ui-probe/src/com/dbzlegacy/uiprobe/V484Menus.java`, wired in `UiProbe` (set `v484menus`, also
  under `v484`, and in the full crawl after `v483Admin()`). `UiProbe.keepAll` keeps a part's own pages for
  screenshots. An `only` run now writes the kept pages to `uiprobe-packets.jsonl` (`packetsJsonl()`, shared with
  the crawl). The V78 founding check reads the new step 3 copy.
- Ultra GUI kit: `tools/ultra-gui-kit/test/fixtures/lm-specs.jsonl` gains the edited menu families from this run
  (see below).

### Deviations and decisions

- Elite rows: an elite has nothing to promote, so tapping an elite's name opens their member page instead of the
  promote ask. "Step down" stays on the right, unchanged. Rows have two columns, so "View" sits only on disciple
  rows (where "Make elite" was), and the elite's name serves as the View.
- Maxed rings picture: the close-up in the look the hall has now (`cu_arena_<hall tier>`), not always `_3`. A ring
  close-up follows the hall tier, so this shows what is really built (it matters once Part F moves the hall tier to
  the upgrade %).
- Founding step 3: the default banner button moved from confirm style to normal, and the editor button is the
  confirm-style primary. Carried banners read "Copy: ..." (was "Use: ...") and are capped at 4 rows.

### Part N: dojo navigation (owner addition)

- N1: `DojoService.foundProblem` refuses only when the player owns a dojo: an open one gives "You're already in a
  dojo.", a closed one gives "Your dojo is closed. Reopen it on Dojo Home...". The "in a dojo" (`dojoOf`) bar and
  the mentor-bond bar are gone. `joinProblem`, the bond rules, the mentor share and the founding grant are unchanged.
  - A disciple's Home (role DISCIPLE in the viewed dojo) has "Found your own dojo" in row 2, middle cell, which opens
    the founding flow. After founding, `DojoFounding` ACT_CONFIRM succeeds when the player now owns an open dojo
    (a disciple was already "in a dojo"). It sets the viewed dojo to the new one and lands on its Home. Your dojos
    lists both.
  - A disciple whose own dojo is closed gets "Reopen <name>" in that cell instead. It opens the new
    `dojo_reopen_ask` page, which warns that every upgrade drops one tier before the confirm. Reopen then views the
    reopened dojo.
  - `/lm admin dojo found` (foundByStaff) keeps its own checks; it is a staff tool, outside this part.
- N2: `UltraDojoScreens.yourDojosRow`: for a player in 2+ dojos, "Your dojos" (`page:dojo_mine`) sits in the left
  cell of its own row, the last row above the footer. It is the same on Home, Upgrades, an upgrade page, Members,
  a member page, Wars and Settings. Home's row-2 third cell belongs only to the free style/banner pick, so the pick
  never displaces the switcher. VIEWED stays session-only.
- N3: Members (master) has one row of three: "Recruit disciples" (confirm style, `page:pick_apprentice`, the Recruit
  page of Masters & Disciples), "Previous members", "Masters & Disciples". The non-master row is unchanged. The
  master's empty state reads "No disciples yet. Tap Recruit disciples to invite online players."
- N4: "Training bonds" becomes "Masters & Disciples" in every LM string: the mentor page title (`PageRegistry`), Home
  buttons, Members, guidance lines (DojoRankings, SparringSystem bond-invite tips, SparGuiApi, HubDashboard), and the
  retired Bukkit chest/CMI GUI copies. The audits that looked for the old words (`audit_features.py`,
  `audit_ultra_actions.py`) look for the new ones. The route `page:mentor` and MentorBond are unchanged. The text has
  no `&` colour translation, so the `&` shows as is.
- Merge note: Home edits are limited to the row-2 button cells and the call before `spec.back()`. The trophies
  branch's stat-line changes in openDojo and its arena-card hunk in openUpgrade do not overlap.

### Probe results

Rig: `-Duiprobe.only=v484menus` with screenshots, on the jar built from this branch's last code commit. Results:
`C:/Users/antho/DMZRig/results/v484-menus/v484menus/uiprobe-script.txt`, **52 PASS, 0 FAIL**. The FIT check
confirms that all 92 pages these checks opened are within the 300 px budget, measured as picture clients (the probe's
stand-ins get the probe player's LM client features).

Screenshots (picture client, GUI 2/3/4): `C:/Users/antho/DMZRig/results/v484-menus/v484menus/ui-NNN-1080p-gs*.png`.
- 000 founding step 3
- 001 founding editor
- 002 maxed trophy hall (close-up alone)
- 003 maxed rings
- 004 meditation, tier 1 of 3 (Now/After/Where)
- 005 maxed capacity
- 006 Members (name + View)
- 007 promote ask (3-day rule)
- 008 promote ask
- 009 Members with two elites
- 010 promote ask (two elites)
- 011 banner pick page
- 012 Home in two dojos (Your dojos row, Pick a banner keeps its cell)
- 013 Your dojos
- 014 Members (Recruit row, 4 a page, Your dojos)
- 015 Masters & Disciples
- 016 a disciple's Home (Found your own dojo)

Only-set runs with screenshots now skip the crawl's final phase (`UiProbe.finalTick`). It expects spar and war state
that only the full crawl makes, and it printed "DOJO final ... FAIL" lines.

Probe lines:

    V484 BANNER founding step 3 with an empty inventory offers Design a banner here and the default: PASS
    V484 BANNER founding step 3 has no carry-a-banner copy and no Check again: PASS
    V484 BANNER the editor opens while founding (no dojo yet) with a free Use this banner: PASS
    V484 BANNER founding design: base + 6 layers, a 7th refused: PASS
    V484 BANNER Use this banner goes to the founding confirm with the design (no item read): PASS
    V484 BANNER founded dojo record carries the designed banner; nothing was ever held or taken: PASS
    V484 BANNER the founded hall flies the designed banner on every spot: PASS
    V484 BANNER Dojo Home shows the designed banner: PASS
    V484 MAXED the probe player's client takes pictures: PASS
    V484 MAXED a maxed room shows its max-tier close-up alone, not the hall map: PASS
    V484 MAXED six rings: the ring close-up in the hall's look, alone: PASS
    V484 MAXED a track with tiers left keeps Now / After / Where: PASS
    V484 MAXED maxed capacity is unchanged: no picture, no map, Fully built: PASS
    V484 MAXED a text client keeps the map on the maxed page: PASS
    V484 PROMOTE a disciple's name asks to make them an elite; View opens their page: PASS
    V484 PROMOTE no Make elite side button and no promote action on the list: PASS
    V484 PROMOTE the 3-day rule shows on the page before the click, confirm dim: PASS
    V484 PROMOTE a refused promote stays on the page with the reason inline: PASS
    V484 PROMOTE the confirm page says what an elite can do and asks first: PASS
    V484 PROMOTE confirming makes them an elite and returns to Members with the result: PASS
    V484 PROMOTE an elite's row: name opens their page, Step down stays: PASS
    V484 PROMOTE with two elites the page says so and the confirm is dim: PASS
    V484 PROMOTE a third elite is refused: PASS
    V484 PROMOTE only the master promotes (page and action): PASS
    V484 PROMOTE View opens the member page; its own Make elite stays: PASS
    V484 PROMOTE an elite's member page keeps war rights: PASS
    V484 PROMOTE Step down still works: PASS
    V484 PROMOTE a full Members page (4 rows and the pager) keeps name + View rows: PASS
    V484 BANNER pick page with an empty inventory: Design a banner here, no carry copy, no Check again: PASS
    V484 BANNER editor Save from the pick page writes base + 6 layers, first banner free: PASS
    V484 BANNER the hall flies the saved banner on every spot: PASS
    V484 BANNER the dojo record's banner icon is the editor design: PASS
    V484 BANNER a carried banner is still offered as a copy below the editor: PASS
    V484 BANNER founding step 3 lists at most 2 carried banners under the editor and the default: PASS
    V484 NAV a disciple's Home offers Found your own dojo: PASS
    V484 NAV founding as a disciple works: 1 ring and the grant, the bond stays: PASS
    V484 NAV after founding they land on their own dojo's Home: PASS
    V484 NAV Your dojos lists both (Master and Disciple): PASS
    V484 NAV owning an open dojo still refuses a second founding: PASS
    V484 NAV no Found your own dojo once they own one: PASS
    V484 NAV Your dojos sits in the same place on Home, Upgrades, an upgrade, Members, a member, Wars, Settings: PASS
    V484 NAV a master with no style yet keeps Pick a style and still sees Your dojos: PASS
    V484 NAV View switches the dojo the pages show and act on: PASS
    V484 NAV View back to their own dojo: PASS
    V484 NAV a closed own dojo: founding refused with the reopen reason, Home offers reopen: PASS
    V484 NAV the reopen page warns before the click: PASS
    V484 NAV reopen opens it again and shows it: PASS
    V484 NAV Members (master) has Recruit disciples: PASS
    V484 NAV it opens the Recruit page with the unchanged invite flow: PASS
    V484 NAV a disciple's Members has no Recruit disciples: PASS
    V484 NAV Masters & Disciples on Home, Members and its own page; page:mentor resolves: PASS
    V484 FIT every edited page these checks opened fits the 300 px height budget: PASS

Ultra GUI kit: `tools/ultra-gui-kit/test/fixtures/lm-specs.jsonl` now carries these dojo families from this run:
`dojo_up`, `dojo_members`, `dojo_promote_ask`, `dojo_banner`, `found_banner`, `dojo_banner_edit`, `home`,
`dojo_mine`, `mentor`. Three older recorded families (hub main, pick_mentor, pending) had "Training bonds" in their
copy; it is renamed in place to match LM's wire. LmCorpusTest was not run here (it needs the KaiPath overlay build).

Not verified: anything beyond the probe's block check for the in-world banner (all 59 banner spots flew the design),
and the live server (nothing was deployed). Other Dojo pages were not re-checked (owner rule).

Dojo Home with the switcher is 260 px for the probe player. The trophies branch adds Home lines; recheck Home's
height after the merge.

### After the merge: Home and the trophy hall page in 300 px

The combined run (`v484-all`) failed FIT: Dojo Home was 355-416 px with the trophies part's header and six lines plus
the Hall % line and the N2 row, and `dojo_up:trophy_hall` was 327 px for a text client with the two-floor map.
Fixes on `lm-484-menus`:

- **Trophies page (`dojo_trophies`, registry item under Dojo Home).** It holds the full list from
  `DojoTrophies.homeLines` (the header with the count, all six earned with the day or locked with the condition and
  progress, and the build-the-trophy-hall hint). Home no longer prints those lines. Instead, Home's last row has
  "Your dojos" on the left (only in 2+ dojos, the N2 place) and "Trophies - N of 6" on the right; this row is always
  there. Back from the Trophies page follows the trail (to Dojo Home).
- **Founding notice** is now one or two lines ("You founded X: one ring and 15 Dojo Points to start."), so the landing
  Home with Your dojos fits. The old 4.7.84 audit check now looks for `": one ring"`.
- **Maxed upgrade page, text clients:** nothing is left to build, so there is no star and no "Map: the starred part"
  line, only the floor the part is on (`floorOf`: the upper floor for the balcony, else the ground floor).
- **Audit and probes:**
  - Audit: the trophies check "A: Trophies page (one tap from Dojo Home) lists all six..." requires the page and the
    Home button, and no trophy lines in `openDojo`. The N2 count is 6 helper calls plus Home's inline cell.
  - V484Trophies reads the list from `dojo_trophies` and checks the Home button count, 0 of 6 and 6 of 6. Its shot
    script adds `trophies4-trophies-page`.
  - V484Menus checks the Home last row and the Trophies page, and adds a screenshot of it. The switcher check allows
    the Trophies cell on its row.
- **Short title:** the mentor page has the short title "Masters". "Back to Masters & Disciples" (138 px) is wider than
  a footer label (134 px), and the Trophies page reached from there read "Back to previous page".
- **Result:** combined `-Duiprobe.only=v484` run on this branch (the integration merge plus these fixes):
  `C:/Users/antho/DMZRig/results/v484-all-menus/v484/uiprobe-script.txt`, **151 PASS, 0 FAIL**. FIT passes over 95
  pages. Screenshots are in the same folder (012 Home with "Your dojos" and "Trophies - 0 of 6", 016 the Trophies
  page). The kit corpus has the `dojo_trophies` family and refreshed dojo pages from this run.
