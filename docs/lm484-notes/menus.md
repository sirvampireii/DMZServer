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

RESULTS_PLACEHOLDER
