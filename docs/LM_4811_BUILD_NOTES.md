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
