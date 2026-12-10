# LM 4.8.11 build notes

Dojo and sparring navigation flattened to the two-tap rule. Branch `lm-4811`, off main 46354807 (the 4.8.10 merge).

## Part A: the hall and rooms (no change)

Every Part A item already shipped in LM 4.8.5 Part D (`docs/lm485-notes/design.md`, manifest `lm-485-dojo-ff-rooms-hud`,
probe `V485Design`, checks `CHECKS485` in `tools/fx/DojoKit.java`):

| Brief item | Shipped as |
|---|---|
| 1 Meditation centrepiece, scrolls, lanterns, bamboo at t2 | D1: sunk stone water basin, floor lanterns, cushion ring, wall scrolls, bamboo at refined |
| 2 Master quarters rug and plant at t1, structural t2 | D2: rug and plant at basic, a seating nook at refined |
| 3 Balcony lanterns at t1, banner row at t2 | D3 |
| 4 Training target wall at t1, mats at t1-t2 | D4: target wall on the west wall, mat rows at basic and refined; dummies untouched |
| 5 Trophy hall poles and plaques, lit vs unlit plinth | D5: banner poles at basic, Hall of Fame plaques at refined; `DojoTrophies.place` sets a lit plinth (earned) or an unlit one with a "Not earned yet" plaque |
| 6 Lofts thickened at t1 | D6: tea loft rug, a plant by each elite desk |
| 7 Hall shell shape per tier | D7: low hip roof and plain porch at basic, ring eave at refined, steeper roof and hip-roofed porch at masterwork |
| 8 Garden pond and bench at t1 | D10 |
| 9 Ring corner dressing outside RING_OUT_HALF | D9 |
| 10 Unbuilt-room marker | D8: smooth stone outline and a rope across the front |

So this release changes no structure piece, no `index.json` box, no plinth position and no menu picture. Nothing needed
re-exporting or re-rendering.

## Part B: navigation and labels

Navigation and labels only. `BoardSpar`, `DojoService`, `DojoWar`, `DojoStore` and every `do:` action keep their rules.

### Tabs on every page

`UltraScreenSpec.underTab(tab)`: a page below a tab draws its system's tab row (that tab lit). Back still goes to where
the player came from, and the page never becomes a tab entry in the trail, so Back from a sub-page never jumps to the main
menu. Every Dojo page (`dojoSub`, with its tab from `tabOf`) and every Sparring page (board pages under Spar Board; your
stats, fight reports and rankings under Leaderboard; Spar TP chat, staff tools, practice and weights under Home) carries
the tabs. The Sparring & Dojo guide steps keep their own footer (Back / Skip guide) and no tabs.

### Section rows

Each tab's other destinations sit in one row just above the footer, the open one lit:

| Tab | Sections |
|---|---|
| Dojo Home | Members, Trophies, Dojo settings |
| Dojo Upgrades | Sparring rings, Disciple capacity, Style and bonus |
| Dojo Wars | Declare a war, Dojos by war wins |
| Spar Board | Challenge a player, Watch spars, Last fight |
| (Wager page) | Ancient Coins, Dojo Points |

### Six buttons a page

Counted: every content button. Not counted: the tab row, the section row, Previous / Next, the Your dojos switcher and
the footer. The banner tool's colour and pattern grids are exempt (a picker of 16 colours).

| Page | Now |
|---|---|
| Dojo Home | Spar Board, Masters & Disciples, Visit dojo; Browse dojos, How sparring works, the one free pick / Found / Reopen |
| Upgrades | the six room tracks |
| Style and bonus | three bonuses a page, the three other styles (no separate style picker) |
| Wars | the sign-up card, open wars, past wars, up to six |
| Members | four names, Recruit disciples, Previous members |
| Masters & Disciples | one bond invite a page (Accept / Decline or Withdraw), Recruit disciples, Request a master, Release an apprentice, Leave your master |
| Pickers | six names a page |
| Spar Board | up to four Accepts, Post a spar or Take my post down |
| Wager | the amounts of one kind, No wager |
| Challenge a player | Kind, Wager, Wants, three names a page |
| Watch spars | five dojos, Stop watching |

### Pages removed

Bond invites and its invite page (answered on Masters & Disciples), the style picker (on Style and bonus), the wager kind
page (the Wager page has both kinds). The old ids open the page that replaced them.

### Landings

- A bond invite answered or withdrawn: Masters & Disciples.
- A pick confirmed on its confirm page: the picker that opened it.
- A war declared on the format page: the page that opened it (Declare a war, or the dojo's profile). A refused one stays
  on the format page with the reason.
- A style or bonus bought on its ask: Style and bonus.
- Member actions: as 4.8.8 (the member page).
- Closing a dojo lands on Home, because the dojo it was launched from is gone.

### Labels

Each section and Home link reads as its page's title: Browse dojos, Recruit disciples, Request a master, Release an
apprentice, Leave your master, Dojos by war wins, Style and bonus.

## Tools

- Probe `V4811Nav` (set `v4811`, also in the full crawl): crawls both systems from Home through the real click path and
  counts taps; on every page it checks the tabs, the six-button limit, 80 px buttons and the 300 px height; then walks
  the mentor, wager, style, war and member flows and their landings.
- `docs/KAIPATH_GUI_PROTOCOL.md`: sub-pages may carry a tab row (wire unchanged).
- Audit `§ lm 4.8.11`; older checks that pinned the 4.8.4-4.8.8 layouts now pin the 4.8.11 rule (each marked 4.8.11).

## Part C: the Spar Board rebuild (amendment, same release)

Presentation and navigation, plus the join-request wait. `BoardSpar` and `DojoWar` are untouched; posts, drafts,
wagers, the accept paths, the ranked gate and payouts work as before.

- **Cards.** Two posts a page, two lines each: "1. Name Lv 12 - Dragon Hall (master Bob)" (or "master of Dragon Hall")
  and "Ki Masters, friendly, 5 Dojo Points, +/- 25 Lv, wants TP". The heading carries the one status (no dojo, your post)
  except the ranked gate, which keeps its own line ("N done, M to go").
- **Per card:** Accept (direct for a plain post, the stake ask for a wagered one) and Challenge (the challenge page
  with that poster first, the same Kind / Wager / Wants). A player without a dojo gets Ask to join on the poster's dojo
  (the join ask) with Accept dim; a player in a dojo sees the dojo but no join action.
- **Show:** cycles All, Friendly, Ranked, Wagered, No wager (`sparboard_f:<f>`); display only. A filtered board
  refreshes live with its filter (BoardRefresh).
- **Practice spar** on the board beside Post a spar; still on Sparring Home (the same page).
- **Ask to join while the master is offline.** `DojoService.joinProblem` no longer refuses an offline master. Online: the
  live bond invite, as before. Offline: the request is stored on the dojo (`Dojo.joinRequestAt` / `joinRequestName`,
  `DojoJoinRequests`), waits up to 7 days, shows first on the master's Masters & Disciples with Accept / Decline, and the
  master hears of it at login. Accept runs the live invite's checks (no master already, the leave cooldown, capacity,
  not in a dojo) and makes the same bond (`SparringSystem.bindMentorByUuid`, the same records as `bindMentor`).
- **Upgrades.** The six rooms as half-width buttons with tier and next cost ("Training hall 1/3 - 60") or "maxed".
  How to earn points is the tab's section (the ledger unchanged). Style and bonus moved to Dojo settings (two taps from
  Home); Home's free first pick opens the same page.

Probe `V4811Nav` part C: cards and their facts, the filters, Accept / Challenge per card, Challenge's page, Ask to join
without a dojo, an offline master's request recorded, shown and accepted (the asker becomes a disciple), Practice spar
from both places, the Upgrades labels, ledger and no Style and bonus.

## Addendum 2: upgrade detail pages

- No upgrade detail page carries the section row any more. Sparring rings and Disciple capacity now match the room
  pages (name, Now / After, Cost, You have, Buy or Fully upgraded, Visit dojo, Back) and none links How to earn points.
  The row stays on the Upgrades tab page and on How to earn points.
- The short-of-points button "How points are earned" (`UltraStyle.getMoreAction(DOJO_POINTS)`) opens
  `go:dojo|dojo_earn` (the ledger), not the Upgrades list. Its label and the shortfall line are unchanged.
- Probe `V4811Nav` C7 checks both. Final jar sha256 `7766784f485b0d42b3037e6572ca7534c73f2f65651aaba0bd1e785f1e405402`.

## Addendum 4: How to earn points carries no section row

`openEarn` is the ledger and nothing else (header, balance, the five ledger lines, Your dojos, Back). The section row is on
the Upgrades tab page only. Probe C8, audit C8.

## Addendum 3: trophy bonus and the dressing pass

- **Trophy bonus.** `TrophyBonus`: each trophy the player's open dojo holds is +0.02, added as one more share in
  DragonMineZ's gain sums: `StatsDataTrophyTpMixin` adds it to `StatsData.getTpPotionEffectMultiplier` (the TP sources
  add their shares above 1x), `PotionEffectHelperTrophyMasteryMixin` adds `amount x share` to
  `applyMasteryGainMultiplier`, and the Living World meditation mixin adds it beside the effect multiplier. A bought 2x
  with six trophies reads 2.12, never below 2. None while the dojo is closed; gone when it is disbanded. The Trophies
  page heading says the total and "+2% each"; each held trophy's line ends ", +2%".
- **Dressing.** DojoKit adds, from basic: a flush inlay round each ring's ring-out square, lanterns on the column lines,
  west-wall planters and war banners on the side walls; ring braziers on the column lines and seats on the side walls
  (outside every ring-out half); training mats round every dummy and a weapon rack; meditation's full cushion ring, a
  floor border, incense and scrolls on every wall; the trophy runner along the plinths, a light over each plinth and the
  plaques from basic; the quarters' seating nook from basic, a second rug with a tea table and cups, shelves, a weapon
  stand, scrolls and plants; balcony cushions, plants, scrolls and rail pots; garden stone edging, flower beds, bushes,
  two more trees and stepping stones into the pond.
- **Pipeline.** `make.sh` re-exported every structure piece, `index.json` (hallVersion 4, the `x11_*` check spots) and
  every menu picture, and re-rendered `docs/dojo-visuals`. The export lint passed (pieces inside their boxes, plinths
  and the landing point clear). BuildLint: no sealed pocket at basic or refined; one per masterwork plot (22 cells under
  the north-west corner cherry), down from two in 4.8.5.
- **Rebuild.** HALL_VERSION 4: every dojo rebuilds once into the new look on its next build check (no member data
  touched); V485Design checks a shape-2 dojo rebuilds once to the current shape and reads every `x11_*` spot back.
- Final jar sha256 `af447043413f35206b3ac1a1e7edfb1cdb081c3655d74c77948688432c7f3153`.

## Addenda 5 and 6: dojo styles, Combo Kits, the changelog history

### Part A: named dojo styles, taught by sparring

- **Data.** `Dojo.taughtStyles` (`DojoStore.TaughtStyle`: id unique across dojos, name unique in the dojo, creator,
  createdAt, source `loadout` or `style:<id>`, the "based on" text, `lineage` of `{style, place, teacher, kind}`, and
  `combos` variation to strike list). `Dojo.style` (the KI / MELEE / STRIKE / EVASION focus) is not touched. Progress is
  on the dojo player record (`PlayerRecord.dojoStyles`: tiers learned, tiers slotted, the UTC day and steps that day, last
  learn). Closing keeps both; `DojoService.disband` calls `DojoStyles.forgetDojo` (its styles and everyone's progress).
- **DUK, checked on the live 10.3.3 jar (javap, 2026-12-09):** `StrikeBook.combo(ServerPlayer, String weapon, String
  variation)`, `teach(UUID, String) -> boolean` (adds a learnable strike, no daily learn count), `set(ServerPlayer, String
  weapon, String variation, List<String>) -> List<String>` errors. DUK's own mentor bridge passes the weapon `"unarmed"`;
  so does `DukBridge`. All reflection, cached, fail-closed (`dojo/DukBridge.java`); LM has no DUK import.
- **Tiers.** The 10.3.3 jar's `mentor_styles.json` groups, minus stance and passive. Its variations group has seven
  entries (`fwd_light, back_light, air_light, air_heavy, kick, fwd_heavy, back_heavy`); the brief listed five. The jar is
  the source, so all seven are used. An empty group is skipped.
- **Teaching.** `BoardSpar.settle`: when the spar counted, `DojoStyles.onCountedSpar` tries each direction. Teacher = the
  style's creator while master or elite of the learner's dojo; learner = a disciple of that dojo through their bond.
  Chance 0.06, one step a spar (oldest style first), two a day per style, ten minutes after a success (DUK 10.3.3
  `yami/settings.json`: learnChance 0.06, learnPerSpar 1, learnPerDay 2, learnCooldownMinutes 10).
- **Slotting.** For each unlocked tier: `teach` every strike in it, then `set` each of its variations (unarmed). Chat:
  "You picked up Tiger Fist's basics from Bob - slotted into your moves." Set errors are named in the line and logged.
  Without DUK: progress kept, one WARN, the player told once; the tier slots at their next login with DUK back. An
  offline learner (not possible at a counted end today) slots at login too.
- **Menus.** Dojo styles is the Home tab's fourth section (the row takes four cells, each widened past 80 px): the list
  (four styles a page, each "Name - teacher - 2 of 3 learned" or "on hold", Create a style for master and elites), one
  style (teacher, history or "Founded by X in Y", the four tiers with the viewer's state, today's steps and the wait, or
  for the creator the students per tier), and the create form (name, From: your moves or a learned style, Based on:
  nothing / a learned style / a typed mentor style). A typed mentor style is matched to DUK's
  `config/dmzultimatekey/yami/mentor_styles.json` when it can be (style name and mentor), else kept as typed.

### Part B: the dojo lookup and the Combo Kits button

- `api/LmDojoApi` (VERSION 1): `dojoAt(ServerPlayer)` by plot location (`DojoWorld.inDojoWorld`, `plotIndexAt`,
  `dojoOnPlot`; never membership), `owner`, `canManage` (DojoService.canManage), `name`, `exists`. Every name is as the brief
  gave it. A dojo id is the master's UUID string.
- Dojo Home: standing in a dojo plot with `dmzultimatekey` loaded, the right cell of the second row is Combo Kits ("Combo
  Kits (3)" once `DukKits.count` answers). Outside a plot the cell is its usual pick again (free picks are also on Dojo
  settings). The no-dojo Home gets its own Combo Kits row. Pressing calls `DukKits.open(player, dojoId)`; without
  DukKits (it is not in 10.3.3) the Home opens with "Combo Kits unavailable". No log line per press.
- Disband calls `DukKits.dojoChanged(dojoId)` and logs one line either way.
- Self-test pin: `DukBridge.selfTest()` (class names, fail-closed, and with DUK loaded the StrikeBook calls resolve; the
  boot log line says which), `LmDojoApi.selfTest()`, `DojoStyles.selfTest()`.

### Part C: the changelog

- C1: 139 entries for 4.7.0 to 4.8.4, written from git history (each version's bump commit to the next, merge dates as
  ship dates), every point traced to commits. Versions with nothing a player sees have no release: 4.7.1, 4.7.5 (shipped
  as 4.7.7), 4.7.8, 4.7.39 / 4.7.69 / 4.7.70 (never existed), 4.7.58 and 4.7.59 (shipped inside 4.7.60), 4.7.79, 4.7.83,
  4.8.0 (renumbered 4.7.88), 4.8.1 (CNPC script text only). clientUpdate is false before 4.7.58 (no client package).
  The 4.8.5 to 4.8.10 entries are unchanged.
- C2: staff get Add entry under the list (a button row; the staff budget is two lines). The form (version, Category
  cycle, title, three points) writes `config/legacymechanics/changelog/entries/staff-<version>-<time>.json` after the
  same checks an override file gets, reloads, and opens that version's notes.
- C3: the list header ends "| 12 of 98 releases", counting the filtered releases.
- C4: entries 4811-dojo-styles (numbers pinned in the changelog self-test), 4811-combo-kits, 4811-changelog-history.

### Tools

- Probe `V4811Styles` (set `v4811styles`, also in `v4811` and the full crawl): S1 to S8, K1, C1. DUK 10.3.3 on the rig
  server only (`RIG_SERVER_ONLY`) for the slotting lines; without it those lines say what the player is told.
- Audit `§ lm 4.8.11` A5 / A6 checks; older pins moved: the 4.8.7 changelog page pin (Add entry is a button), the 4.8.7 D
  no-DUK-reference rule (DukBridge's two class-name constants), the 4.8.11 B no-rule-change check (the teaching hook,
  the disband cleanup and the style records).

### Rig

Final jar sha256 `e817fab4ec59dd6b1c1aa665340431891a9730cf08df4d891a189331968c9814`: v4811 87/0, v4811styles 40/0 (DUK
10.3.3 needs FTB Teams, FTB Library and Architectury, and registers items, so the rig loads all four on both sides),
v4810 18/0. The jar before the last change (the create form's name and Create share a row; it was 315 px): v484 151/0,
v485 98/0, v486 128/0, v487 53/0, v488 77/0, v489practice 24/0. Results in `docs/lm4811-rig/`.

## Addendum 7: dojo + sparring menu cleanup

From the 2026-12-09 dojo + sparring menu audit (branch top `12e6fa2e`). Same version, branch and changelog release.
Manifest row `lm-4811-menu-cleanup`; audit section `A7-*`; changelog `4811-menu-cleanup`, `4811-board-tp-preview`.

1. **Practice spar, one button.** Sparring Home lost its Practice spar button (`PracticeSparScreen.HOME_BUTTON`
   deleted); Training weights stands alone on that row. The board's middle cell is the one button
   (`UltraDojoScreens.BOARD_PRACTICE`, pinned by `PracticeSparScreen.selfTest`).
2. **Upgrades tab.** All eight tracks are buttons with `upgradeCell` labels (tier/cost or maxed): the six rooms in
   `DojoCatalog.UPGRADES` order, then Sparring rings and Disciple capacity (`UPGRADE_BUTTONS`). The brief says both
   "UPGRADES order" and "rooms first"; `UPGRADES` starts with the rings, so rooms-first wins and rings/capacity close
   the list. How to earn points is a full-width button under them. `UPGRADE_SECTIONS` is deleted (and gone from
   `isSection`). The plan is 4 rows (`UPGRADES_PLAN_ROWS`, was 5): one more button row than before. Stale `openStyle`
   comment fixed.
3. **Home's waiting cell.** Free style pick, free banner pick, Reopen, Found a dojo (free), then Combo Kits only when
   nothing is waiting. Same cell, no new row; the no-dojo Home kits row is unchanged.
4. **Show:** names the next filter (`showLabel`, `nextFilter`); the tap still opens that filter.
5. **Taught styles.** Section label, `PageRegistry` titles and the list headers; page id `dojo_styles` and routing
   unchanged. The 4811-dojo-styles changelog entry follows the new name (same unreleased release).
6. **Create form** says "It keeps your moves exactly as they are now."
7. **Board cards.** A ranked card's line 2 ends "about X TP a hit". `SparCombat.combatTpAmount` is the per-hit sum
   split out of `awardCombatTp` (which now calls it, then pays, logs, queues and shares exactly as before);
   `previewMeleeTp(viewer, poster)` runs it with no runtime (momentum, session and style at 1, as a bout's first hit)
   for a melee hit of reference damage (`BASE_TP_PER_HIT * MELEE_EFF`, damage quality 1.0). Real hits scale with
   their damage, so the line says "about". Friendly cards have no preview. An ASCII dash line divides the two cards.
   **Fit (owner picks, 2026-12-10).** A body line holds 57 characters, so the preview did not fit on line 2 as an
   extra clause, and the divider made a gated board 304 px. The owner chose: on a ranked card the preview takes the
   place of "wants" (a ranked spar pays TP) on an unindented line 2 with "any Lv"; if that is still wider than one line
   ("Strike Moves" cards), line 2 is as before and the preview is a third line. Two cards a page only when the heading,
   the ranked-gate line, two two-line cards and the divider fit `BOARD_BODY_LINES` (6); otherwise one card a page. So a
   player still under the ranked gate, or seeing a three-line ranked card, pages one card at a time; the gate line's
   text is unchanged. The no-dojo board's Show: moved into the Browse dojos / Open the Dojo row (three cells) so its
   two cards and divider fit. The Upgrades tab (eight tracks plus How to earn points, nine buttons) is exempt from the
   six-button cap and the label-is-the-title check; every other page keeps both.

Probes: V4811Nav C2 (Show: on the wagered filter reads No wager), C5 (board only), C9 (Show: next, the divider, no
preview on friendly, the ranked preview equals `awardCombatTp` for the same pair with a fresh ranked runtime), C10 (all
eight upgrades, earn full width below, no sections); V4811Styles K1 (Taught styles cell; in a plot with no style picked
the cell is Pick a style (free), then Combo Kits once picked), S8 (list header, create form says moves); V488Practice
HOME (board button, none on Sparring Home); UiProbe upgrades list (the rings button).

### Addendum 7 rig

Final jar sha256 `2ed5552e08fccdd67fe2ad38df701f650761d5860436189a951059386c4bc6e4`: v4811 97/0, v4811styles 42/0 (DUK
10.3.3 and its FTB jars on both sides), v484 151/0, v485 98/0, v486 128/0 (after the paging test put its pager past the
ranked gate: two cards a page), v487 53/0 (its first run missed the real-client key press once), v488 77/0,
v489practice 24/0. v4810 (Living World) 12/6 ("session or form dropped") on this jar and the same 12/6 on the
pre-Addendum-7 jar `e817fab4` that passed 18/0 on 2026-12-08, so it is the rig, not this change (the local play-test
server and client were running beside it). Nothing in Addendum 7 touches meditation. Results in
`docs/lm4811-rig/addendum7/`.
