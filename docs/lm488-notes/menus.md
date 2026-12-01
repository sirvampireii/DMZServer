# LM 4.8.8 Part B: Spar Board and Dojo menu cleanup (branch `lm-488-menus`)

UI only: no rule, handler or service changed (DojoService.promote / demote, BoardSpar.apply, the accept paths and
Rematch are untouched). The audit report the brief cites (`~/workspace/.scratch/lm-488-menu-audit/REPORT.md`) was not
on this machine; every citation was checked against the 4.8.7 tree. Most line numbers were 5-15 lines off; the
claims held except where noted under "Citations".

## What changed

### B1 Elite management (`gui/ultra/UltraDojoScreens.java`)
- Members (`openMembers`): the row's "Step down" (`do:dojo_demote:<uuid>`) and the non-elite row's "View" are gone.
  For the master every name (elite or not, "Name (elite)" for elites) is one button to the member page, two names a
  row; everyone else sees the names dim as before. The line reads "Tap a name to open their page. You make elites
  and step them down there."
- Member page (`openMember`): "Step down" and War rights stay. "Make elite" now opens `dojo_promote_ask:<uuid>`
  (the confirm with the rules) instead of `do:dojo_promote`; it is always live (the confirm shows the reason and a
  dim button when a rule blocks it, including two elites already).
- Promote confirm (`openPromoteAsk`): the button reads "Make elite" (was "Yes, make elite"); "View their page" is
  gone (Back is the member page); the line says "You can step them down later on their page."
- Landing rule (tap origin): `ACT_PROMOTE_LIST` success now lands on the member page (was Members); a refusal stays on
  the confirm; demote and war rights already reopened the member page. With the row buttons gone every member action
  is tapped on the member page (or its confirm), so every action lands there. `do:dojo_promote` keeps its handler for
  old links (nothing in the UI sends it).

### B2 One Members page
- Removed `UltraSparScreens.openDojo` (the roster) and `openDojoMembers` (the your-dojo / mentor's-dojo toggle) and
  their `open` switch cases. No other caller used them (grep: only the switch). `audit_ultra_actions.py` pinned the
  old pages; it now checks they are gone.
- `PageRegistry`: the `dojo_members_own`, `dojo_members_*`, `dojo_previous_members_own`, `dojo_previous_members_*`
  entries are gone, with the wrong "kept routable, not a page of its own" comment. `dojo_previous_members` is one
  searchable page ("Previous members", parent Members).
- Previous members re-pointed: `UltraDojoScreens.openPreviousMembers` lists who left the dojo the Dojo pages show
  (`DojoRankings.previousMemberLinesOf(masterUuid)`, a new public wrapper over the existing
  `previousMemberLinesForKey`), 8 rows at most, with the Your dojos row. Members' "Previous members" opens it.
- Old ids still route: `dojo_members_own`, `dojo_members_joined`, `roster` open Members;
  `dojo_previous_members_own` / `_joined` open Previous members.

### B3 Labels
- Guide replay: "How sparring works" everywhere (`GUIDE_LABEL`). On Dojo Home it is always the middle cell of the
  last row: one dojo `[ - | How sparring works | Trophies - N of 6 ]`, two dojos `[Your dojos | How sparring works |
  Trophies]`, no dojo `[Browse dojos | How sparring works | Masters & Disciples]`. Sparring Home keeps its cell (row 1
  right). Consequence: with one dojo the last row's left cell is empty.
- Founding: "Found a dojo (free)" on the no-dojo tabs (`noDojo`, was "Found a dojo") and a disciple's Home (was
  "Found your own dojo"); no-dojo Home and the empty dojo list already said it.
- Style: "Pick a style (free)" on the Style page (was "Choose a style (free)") and the picker heading (was "Choose a
  style"); "Change style" once a style is set.
- War view: "View the war" for the running war (was "View the bracket") and the past wars. Two past wars read "View
  the war - 1" / "View the war - 2", the numbers of their "1. A vs B" / "2. ..." lines under Past wars; one past
  war reads "View the war".
- Wars tab: "Dojos by war wins" (was "Dojo leaderboard"); the registry title of `dojo_list_wars` is "Dojos by war
  wins" too (Back labels).
- "Browse dojos" on the board's and Post a spar's no-dojo state (was "Find a dojo"); "Recruit disciples" on Masters
  & Disciples (was "Recruit"); the stats page heading "Your stats" (was "Your spar stats"). "Dojo members" left with
  the old roster page.

### B4 Board
- "Take my post down" only on the board footer; Post a spar shows a dim "Post for 15 min" and the line "You have a
  post up. Take it down on the Spar Board to post a new one."
- Wager rules once, on the Wager page. The amount pages keep the "Taken from ... up to N." line; the accept page
  keeps Kind and "You stake: X (the same as Name)".
- Challenge page: Kind | Wager | Wants in one row of three (same height as the old Kind | Wants row). Wager opens
  `board_wager:pick_challenge[:n]`; its coin / point pages carry the same suffix, and their amount taps send
  `do:board_wager_set:<step>:pick_challenge[:n]`. `UltraDojoScreens.handle` strips the suffix, applies the same
  draft action and reopens the challenge page (same page of names) with the notice "Wager for your next challenge:
  ...". The Wager page says "Your next challenge" there. Post a spar's path is unchanged (no suffix, back to Post a
  spar). Registry items for the suffixed pages, parent the challenge page.
- Dojo Home slot 0 is always "Spar Board". During a war sign-up the notice line reads "War vs X: m:ss left to join on
  the Wars tab." ("... you're signed up. Sign-up closes in m:ss." once signed); the Wars tab's sign-up card keeps
  "Join the war".
- "Your dojos" row added to Style, style pick, style ask, bonus ask, Trophies, Previous members, promote ask, war pick,
  war format, war view, the dojo list (both sorts), a dojo's profile, its join ask, the reopen ask and the close ask
  (it still renders only for 2+ dojos). Masters & Disciples and its pickers (UltraSparScreens) do not get it: they
  do not depend on the viewed dojo, so the row would do nothing there.

### Wars tab fit (found by the rig)
With "Your dojos" (2+ dojos), a running war and two past wars the Wars tab measured 308 px, and with a sign-up card
373 px (already over in 4.8.7: the row existed there; this part only changed labels). To fit 300 px:
- Past wars are one line each, from this dojo's side: "1. vs Other Hall - won 2-1" (was "1. A vs B - A won 2-1",
  two lines with real names).
- "Record: W won, L lost" keeps its "a war is a knockout tournament ..." explanation only while the page lists no
  war at all.
- The sign-up card: "vs Them - bracket. Sign-up closes in 0:50." and "Signed up: N yours, M theirs. None at all
  calls it off." (one line each; the single-bout rule stays on the declare page). With the card, one past war shows
  (was two).

### B5 Dead rows
- Watch spars: a dojo without a balcony gets no row. When every running spar is in such dojos the page says "The
  spars running now are all in dojos without a balcony. Check back soon."

### B6 Copy
All applied as written except two forced deviations:
- The em dash in two strings ("... dojo list — you ask ...", "... ranked — ranked unlocks ...") is written " - ":
  `sim/audit_no_section_sign.py` bans U+2014 in LM player text (KaiPath renders ASCII only).
- Tutorial Step 2 Kind row: the owner text "friendly or ranked — ranked unlocks after 3 friendly spars that count."
  is 76 characters with the label; a guide row must fit one 57-character line (`SparringTutorial.selfTest`), and the
  number must come from the code (4.8.6 E audit). It reads "Kind: friendly, or ranked after 3 counted friendly
  spars." (the number from `DojoCatalog.RANKED_GATE`; "counted" is the board's own word, "Ranked unlocks after 3
  counted").

## Citations that did not match
- Line numbers drifted throughout (e.g. Members row Step down :1654 was :1654, but post page unpost :465 was :458,
  wager rules :490-494 were :488-494, accept :586-588 were :588-592, challenge Kind/Wants :688-691 were :679-686,
  Request-master empty state :782 was :794, "Recruit" :500 was :491, Your spar stats :275 was :274).
- `UltraSparScreens.openDojo` was reachable through the bare `roster` id (the `dojo` id is caught earlier by
  `UltraDojoScreens.open`); it now opens Members.
- Founding labels: the empty dojo list (:2104) and no-dojo Home already said "Found a dojo (free)"; only `noDojo`
  and the disciple Home cell changed.

## Audit and pins
- New block `--- § lm 4.8.8 B ---` in `sim/audit_ship_manifest.py` (right after `§ lm 4.8.7 D`).
- Old pins re-pointed (intentional changes): 4.8.4 I (Members row, "Make elite" confirm, member page Make elite via
  the confirm), 4.8.4 N1 ("Found a dojo (free)" on a disciple's Home), N2 (`yourDojosRow` count >= 6; the Home
  last-row cell is now `col3`), 4.8.6 E (guide label and cell), 4.8.6 D (locked Kind is now the dim col3 cell),
  4.7.81 ("View the war"), 4.7.80 and 4.7.68 ("Browse dojos"), 4.7.77 ("Dojos by war wins"), 4.7.44 (Previous members
  on the Dojo screen). `audit_ultra_actions.py`: the old roster / members checks now check they are gone.
- No Java self-test pinned the changed strings.
- Probes updated where they checked the old behaviour: `V484Menus` (PROMOTE: name opens the member page, no row Step
  down, confirm lands on the member page, Make elite via the confirm; NAV: "Found a dojo (free)", `switcherSpot`
  allows the guide in the last row), `V486Guide` (label and cell), `UiProbe` crawl lines ("Browse dojos", "Dojos by
  war wins", accept page without the rules).

## Rig results (final jar, LegacyMechanics-4.8.8.jar from this branch)

Real LM client, staff probe player, records in `docs/lm488-rig/menus/`.

| Set | Mode | Result |
|---|---|---|
| `v488menus` | screenshots (GUI 2, 3, 4) | **43 PASS, 0 FAIL** (`uiprobe-script.txt`) |
| `v488menus` | `-Duiprobe.norender` | 43 / 0 (`v488menus-norender-uiprobe-script.txt`) |
| `v488` (combined; Part B only until the lead merges A) | norender | 43 / 0 (`v488-uiprobe-script.txt`) |
| `v486` | norender | 128 / 0 (`older-sets/v486-uiprobe-script.txt`) |
| `v484` | norender | 151 / 0 (`older-sets/v484-uiprobe-script.txt`) |

Earlier runs of `v488menus` on this branch failed and drove fixes: the probe's own setup (a coin wager by a stand-in
with no coins; the dim Kind cell has no action id; the tab row counted as Home's first row), and the Wars tab over
300 px (308 px, and 373 px with a sign-up card), fixed as described above.

Height budget: 70 pages opened by the probe, the tallest 299 px (Dojo Home during a war sign-up with two dojos), all
within 300 px; the narrowest button 129 px. `analyze_layout.py` on the screenshot run (`layout-analyze.txt`): 48
kept pages, GUI 3 all at native size (scale 1.0), GUI 4 (270 px of screen at 1080p) 28 native and 20 scaled to fit
(minimum 0.836), no page scrolls at either scale, no layout problems, no cut label. Screenshots (`*-gs3.jpg`,
`*-gs4.jpg`, 2/3 size) of every edited page: Members, member page (elite / not), promote confirm, Previous members,
Sparring Home, Dojo Home (two dojos; war sign-up), style pick, Wars tab (and with sign-up), Masters & Disciples, board
and Post a spar with a post up, Wager, coin wager, accept ask, challenge page, dojo list with Your dojos, Watch spars,
Your dojos, guide Step 2, Request a master (empty), Upgrades.
