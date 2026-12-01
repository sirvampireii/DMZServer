# LM 4.8.8 build notes

LM 4.8.8 has two parts in one build:

- **Part A:** a practice spar against a DMZ shadow dummy, started from Sparring Home. It counts toward the ranked gate like a friendly spar.
- **Part B:** a cleanup of the Spar Board and Dojo menus. It has one Members page, one label per destination, a few board fixes, the Your dojos row on every dojo sub-page, and rewritten copy.

| | |
|---|---|
| Branch | `lm-488`, off `main` at f000248a |
| Manifest rows | `lm-488-practice-spar` and `lm-488-menu-cleanup`. The checks are in the `§ lm 4.8.8` header and its `A` and `B` blocks of `sim/audit_ship_manifest.py`. |
| Changelog | 4.8.8 release: `488-practice-spar` (Sparring) and `488-menu-cleanup` (Dojo), both client updates |
| Probes | `V488Practice` (`v488practice`) and `V488Menus` (`v488menus`). The combined set is `v488`: menus first, then practice after the tick steps. |
| Part notes | `docs/lm488-notes/practice.md` (A) and `docs/lm488-notes/menus.md` (B) |
| Rig results | `docs/lm488-rig/`: `practice/`, `menus/`, `all/` (the combined run on the merged jar), and `older-sets/` |

The lead built Part A on `lm-488`. An agent built Part B on `lm-488-menus`, which was merged here. The menu audit report
the brief cited (`~/workspace/.scratch/lm-488-menu-audit/REPORT.md`) was not on this machine. Part B worked from the
brief's file:line citations and checked each one against the code; most line numbers were 5-15 lines off, and the claims held.

## Deviations from the brief

### Part A

- **DMZ clamps the share copy to 25-75%.** For 100%, LM copies at 75% and scales the shadow's max HP, health, melee damage,
  battle power and ki blast damage by 4/3.
- **The player keeps their full stats.** The repeatable summon's penalty (it gives the share away from the player) is not
  applied.
- **Practice runs outside the spar-session machinery, on the same rules.** The session code assumes two `ServerPlayer`s and
  carries every payout path: TP, PU, mentor TP, the leaderboard and the streak. A practice bout instead uses the session's
  rule functions directly: `activityFailure`, `graceMsFor` (15 s first-hit grace, 6 s exchange and movement grace, 4 s
  distance grace) and `BoardSpar.countedRule`, which board `settle` now shares.
- **No TP at all while practising.** DMZ pays about 2 TP a hit on any mob, and its `TPGainEvent` names no source. So every
  TP gain is zeroed while the player is in a practice spar.
- **No dojo payouts.** A counted practice pays no host points and no clout. The brief was silent on this; paying them would
  let a master farm dojo points alone.
- **Sparring Home layout.** Staff Admin moved onto the Spar TP chat row so the added Practice spar row keeps Home within
  300 px (286 px).
- **Guide step 2.** The new row is "Solo: a practice spar on Sparring Home counts too." Guide rows must fit one line, and the
  first wording was too long: the boot self-test stopped the server.

### Part B

See `docs/lm488-notes/menus.md`. In short:

- **Tutorial Kind row.** The brief's text is longer than a guide row allows (57 characters). It now reads "friendly, or ranked
  after 3 counted friendly spars."
- **No em dash.** The audit bans U+2014 in player text, so the Request-master line uses " - ".
- **Wars tab trimmed.** It was already over 300 px in 4.8.7: 308 px, and 373 px with a sign-up card. Past wars are now one
  line each, and the sign-up card is shorter.
- **Old roster route.** The bare `roster` id still reached the old roster page; it now opens Members.

### Probe fix

The 4.8.7 changelog probe pinned exactly three releases. It now reads the release and entry counts from the built data
(4.8.7, 4.8.6 and 4.8.5 stay the last three, in order).

## Rig, final jar

| Set | Result | Where |
|---|---|---|
| `v488` (combined, with screenshots) | 77 / 0 | `all/` |
| `v488practice` | 34 / 0 | `practice/` |
| `v488menus` | 43 / 0 | `menus/`, on the B branch |
| `v487` (rerun after the changelog probe fix) | 53 / 0 | `older-sets/` |
| `v486` | 128 / 0 | `older-sets/` |
| `v485` | 98 / 0 | `older-sets/` |
| `v484` | 151 / 0 | `older-sets/` |

Layout on the combined run's 58 kept pages (`all/layout.txt`): no problems and no scrolling at GUI 3 or GUI 4. At GUI 3
every page is native size. At GUI 4, 27 pages scale, the smallest to 0.836.

Every page opened in the run fits within 300 px; the tallest is Dojo Home during a war sign-up with two dojos, at 299 px.
The narrowest button is 129 px.
