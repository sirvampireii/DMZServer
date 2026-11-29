# LM 4.8.6 part "roomsboard": C (room boosts scale with the tier) and F (posts leave every open Spar Board)

Branch `lm-486-roomsboard` off 988e97b6. No version bump, no manifest row (the lead owns both).

## Part C: room boosts scale with the room's tier

| Room | Tier 1 | Tier 2 | Tier 3 |
|------|--------|--------|--------|
| Meditation room (MASTERY_GAIN) | 1.25x (amp 0) | 1.5x (amp 1) | 2x (amp 3) |
| Training hall (TP_GAIN), on from tier 1 | 1.5x (amp 1) | 2x (amp 3) | 3x (amp 7) |

- `dojo/DojoRoomEffects.java`: `MEDITATION_AMP` / `TRAINING_AMP` / `TRAINING_MAX_TIER` are gone. The tier tables are
  multiplier arrays (`MEDITATION_MULT`, `TRAINING_MULT`) and `meditationAmp(tier)` / `trainingAmp(tier)` derive the
  amp through the existing `amplifierFor`, so no new mapping code. `trainingApplies` gates on tier >= 1 (was the top
  tier); the areas, membership, bout and death-penalty rules are unchanged.
- `Active` is now `Active(int meditationAmp, int trainingAmp)` (-1 = that room gives nothing) with `meditation()`,
  `training()`, `any()` kept as methods. `ruleActive` carries the current tier's amp; `apply` refreshes at it.
- The BOOST pill: `HUD_MEDITATION` / `HUD_TRAINING` became `meditationLine(amp)` / `trainingLine(amp)`:
  "Meditation ×1.25 mastery" / "×1.5" / "×2", "Training hall 1.5x TP" / "2x" / "3x". `active(p)` uses the new
  `landedAmp`, which is the unchanged E1 `landed` rule plus the amp to name: the tier's amp, or, while the room's own
  stronger instance outlives a tier drop (up to 3 s), the amp really on the player.
- Unchanged: `shouldApply`, `landed`, `OWN_MASTERY` / `OWN_TP` identity, `takeBack` / `boutStarted`, the Momentum max
  rule (`Momentum.java` untouched). A tier rise steps up on the next pulse; a tier drop (reopen) steps down by itself
  once the room's stronger instance runs out (the refresh is blocked by `shouldApply` until then).
- Self-test: round-trips for 1.25x / 1.5x / 2x / 3x, amps per tier (and -1 unbuilt), training at tiers 1-3, every
  tier's pill line, the landed rule at every tier's amp, the tier-drop step-down, and the upgrade-page lines.
- `dojo/DojoCatalog.java` (deviation, see below): the upgrade page line of the two rooms names the next level's
  multiplier ("A quiet room. Next level: 1.5x mastery while in it.", "Drills. Next level: 2x TP in your dojo, not in
  spars."); at the top tier "A quiet room. Members in it gain up to 2x mastery." / "Drills and dummies. Up to 3x TP in
  your dojo, not spars." All fit the 57-character line.
- Re-pinned history checks: audit 4.8.4 B/C (amps, training gate, upgrade lines) and 4.8.5 A4/E1 (pill lines, landed
  wiring, BOOSTFIX count); `docs/lm484-notes/rules.md` (room rules and upgrade lines, with a 4.8.6 note).
- Probes: `V485Fights` BOOSTFIX re-pinned to the tier values (setup is meditation tier 1 = 1.25x, hall tier 3 = 3x;
  bought 2x TP is now weaker and gets replaced; the "equal" cases use 1.25x mastery / 3x TP) plus tier-1 and tier-2
  cases (training tier 1 vs an equal bought 1.5x TP: no line; tier 1 alone: amp 1 "1.5x"; tier 2: amp 1 / amp 3
  lines; meditation tier 2 vs bought 1.5x: no line). `V484Rules` now sets both rooms to tier 2, which gives exactly the
  4.8.4 numbers its real-gain checks pin (1.5x mastery, 2x TP). `docs/lm485-rig/all/uiprobe-script.txt` is the 4.8.5
  run's history and is left as it was.

## Part F: a post that disappears leaves every open Spar Board

- `gui/ultra/NavHistory.java`: `viewing(screen, pageBase)` returns the players whose current page (top of the trail)
  is that page or a paged form (`sparboard`, `sparboard:<n>`), with the page id. Self-tested.
- `dojo/BoardSpar.java`: each place a post really leaves calls `postGone()`: logout (`onLogout`, only when a post was
  removed), the expiry sweep (`sweepExpired`, used by `board()` as before and now also by the once-a-second bout
  `pulse`, so an expired post leaves boards that are already open), accept, unpost, staff removal. No removal rule
  changed (15 minutes, logout removes post + draft, accept takes the post).
- New `gui/ultra/BoardRefresh.java`: `postGone()` queues one refresh on the next server tick (`server.tell(TickTask)`;
  `execute` would run inline on the server thread, inside the removal or mid-render), coalesced so several removals
  in a tick refresh once. `refreshNow` builds `UltraDojoScreens.openBoard(viewer, page, null)` for each board viewer
  (page index kept; `openBoard` clamps a page that emptied) and sends it through `LmGuiNetwork.sendOpen` to viewers
  with the LM client. `openBoard` itself is not edited.
- Deviation: the re-sent page is marked `"refreshOnly": true` (new `net/gui/MenuRefresh.java`), and the LM client
  (`LmClient.open`) draws it only over the same page (same screen, same page id apart from `:<n>`). Reason: the server
  only knows the last page it sent, not whether the player closed the menu; without the guard a post expiring would
  pop the Spar Board open on everyone who had looked at it and walked away. Documented in
  `docs/KAIPATH_GUI_PROTOCOL.md` ("refreshOnly"), mirrored in the kit (`tools/ultra-gui-kit/.../LmScreens.open`,
  `LmDynamicScreen.packet()`). Boot self-test via `UltraScreenSelfTest` (`board-refresh:`).

## Files

- `tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/dojo/DojoRoomEffects.java`
- `.../dojo/DojoCatalog.java`, `.../dojo/BoardSpar.java`
- `.../gui/ultra/NavHistory.java`, `.../gui/ultra/BoardRefresh.java` (new), `.../gui/ultra/UltraScreenSelfTest.java`
- `.../net/gui/MenuRefresh.java` (new), `.../client/LmClient.java`
- `tools/dmz-adaptive-difficulty/sim/audit_ship_manifest.py` (block "--- § lm 4.8.6 C F ---", re-pinned 4.8.4/4.8.5)
- `tools/lm-ui-probe/src/com/dbzlegacy/uiprobe/V486RoomsBoard.java` (new), `UiProbe.java`, `V485Fights.java`,
  `V484Rules.java`
- `docs/lm484-notes/rules.md`, `docs/KAIPATH_GUI_PROTOCOL.md`, `tools/ultra-gui-kit/kaipath-client/.../LmScreens.java`,
  `LmDynamicScreen.java`

## Rig

One run, set `v486roomsboard` (`-Duiprobe.only=v486roomsboard -Duiprobe.norender=1`, real probe client + stand-ins):
**42 PASS, 0 FAIL**. Results: `docs/lm486-rig/roomsboard/uiprobe-script.txt` (copied from
`DMZRig/results/v486-roomsboard/v486roomsboard/`). Boot self-tests OK (Ultra screen builder self-test, which now
includes `board-refresh:`; BoardSpar self-test with the room tier pins, re-run by the probe's SELFTEST line).

- C: every tier's amp and pill line (1/2/3); bought equal / stronger / weaker at every tier; the brief's examples
  (tier-1 hall vs bought 1.5x TP: no line; tier-3 hall vs bought 2x TP: lands, "Training hall 3x TP"); a war fighter
  loses only the room's own TP instance, a bout start never takes a bought one; the death TP penalty blocks the hall;
  Momentum takes the max at every tier (DMZ's own effect reader: 1.25 / 1.5 / 2); a reopen (tiers 3 -> 2) on the real
  player: the stronger room instance stays until it runs out, then within one pulse cycle amp 1 / amp 3 and the
  "×1.5" / "2x" lines; a bought 3x over the tier-2 hall is never touched.
- F (viewers are server-side stand-ins that opened the real board through `UltraDojoScreens.open`, which records
  NavHistory the way a click does; the probe player is the real-client viewer): the board re-renders without the post
  for poster logout, expiry (swept by the 1 s pulse), unpost, staff removal and accept; the accept-ask and Sparring
  Home viewers are never re-rendered; a fresh board after the logout never shows the post; a viewer on page 2 stays
  on page 2, then clamps to page 1 when it empties; two removals in one tick refresh once; a new post and a
  Looking-for change refresh nothing; the probe player's re-sent page went on the wire (native client) marked
  refreshOnly.

Not verified in the rig: the client-side drop of a refreshOnly page when the player closed the menu or is on another
page (pure rule, boot self-tested in `MenuRefresh.selfTest`; no in-game screenshot run); the updated `V485Fights` and
`V484Rules` probes compile but were not re-run (their sets take the full bout flow); the kit change in
`tools/ultra-gui-kit` is not compiled (needs a KaiPath base jar).

## Concept doc updates

- §10.2 (meditation room): "Members standing in the meditation room gain mastery by the room's tier: 1.25x at tier 1,
  1.5x at tier 2, 2x at tier 3." (replaces "×1.5 at any tier").
- §10.3 (training hall): "Training hall — TP by tier, anywhere in your dojo's plot, never in a spar or war or under
  the death TP penalty: 1.5x at tier 1, 2x at tier 2, 3x at tier 3." (replaces "Maxed training hall — 2x TP").
- Line-96 table row and the line-5 header: "maxed training-hall 2x TP" becomes "training hall 1.5x / 2x / 3x TP by
  tier" (and meditation "1.25x / 1.5x / 2x mastery by tier").
- §2: "A post leaves every open Spar Board the moment it disappears (the poster logs out, it expires, is accepted,
  taken down or removed by staff); viewers keep their page."
