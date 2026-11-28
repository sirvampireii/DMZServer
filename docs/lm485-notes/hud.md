# LM 4.8.5 — parts E2, E3, E5, E6 (dojo HUD)

Branch `lm-485-hud` (off 4fb0b092). Probe set `-Duiprobe.only=v485hud` (also under `v485` and in the full crawl after
`V484Menus.run`). Rig output: `C:/Users/antho/DMZRig/results/v485-hud/v485hud/uiprobe-script.txt`, committed copy in
`docs/lm485-rig/hud/`.

Server only. No new HUD element id, no client change: the trophy toast is the dojo toast (`WAR`), the points toast is
`COINS`, both lines on the spar chip are `SPAR` (the audit pins `LmHud.ELEMENTS` unchanged).

## What changed

- **E2 trophy toast** (`DojoTrophies.award`). The existing chat line now goes through `LmHud.toastOrChat` on the
  `WAR` element, to the same people (the master and the disciples who are online). A HUD player gets it once, as a
  toast with the chat's words ("<Dojo> earned the <trophy> trophy. It now stands in your trophy hall." or "... Build
  the trophy hall to put it on display." when the trophy hall is tier 0). A player with the HUD off still gets the
  chat line. Tapping the toast opens Dojo > Trophies (`DojoTrophies.TROPHIES_ACTION = "go:dojo|dojo_trophies"`).
  Re-earning does nothing (no toast).
- **E5 Dojo Points toast** (`DojoService.earn(d, kind, reason, earners...)`, a wrapper around the silent `earn`).
  When the grant after the daily cap is above 0, the toast reads "+N Dojo Points — why" (the amount in gold). N is
  what was actually granted, so a grant the cap cut to 1 reads "+1 Dojo Point — ..." and a 0 grant shows nothing.
  Every call site passes its reason:
  | Call site | Reason | Earners passed |
  | --- | --- | --- |
  | BoardSpar settle, HOST | hosted a spar | both fighters |
  | BoardSpar settle, TRAINING | training with a disciple | both fighters |
  | BoardSpar settle, MILESTONE | a disciple's first ranked win | the winner |
  | DojoWar finishBout, WAR_BOUT | war bout win | the winner |
  | DojoWar finishBout, MILESTONE | a disciple's first war bout | that fighter |
  | DojoWar endWar, WAR_WIN | war win | every seeded fighter |

  **Who sees it:** the earning dojo's master, plus every earner who is a member (disciple) of that dojo, if online.
  The master spends the points, so they always see the grant. A fighter from the other dojo never sees this dojo's
  points. A HUD player gets the coins toast and a HUD-off player gets the same line in chat (`toastOrChat`). Grants
  that land on one player within 1.5 s add up into one toast ("+5 Dojo Points — hosted a spar, training with a
  disciple"). The coins element has a single slot, so without this the second toast of one settle would replace the
  first. Chat keeps one line per grant.
- **E3 ranked-gate chip line.** At board-bout start (`SparringSystem.startBoardSession`) each fighter's runtime keeps
  `rankedGateLeft` (5 minus their counted friendly spars, 0 in a ranked bout). While it is above 0 the spar chip
  carries "Ranked in N more spars" (singular "1 more spar"). It is absent once the player is past the gate, and it is
  never shown in a ranked bout. The number counts the bout being fought. The bout-end summary already had "Friendly
  spars N of 5 for ranked" (4.8.4), so it is unchanged.
- **E6 mentor-bond chip line.** `startBoardSession` also stores `bondLine` for the session: the apprentice reads
  "Mentor spar · +18% TP" in a ranked spar, or "Mentor spar · training with your mentor" in a friendly one. The mentor
  reads "Mentor spar · training your apprentice". The 6 s start tip is unchanged.
- The two new lines come after the moment-to-moment chip lines (Perfect Training, combo, recover countdown). The chip
  holds 4 lines, so when all of them are up the gate line is the one left out. `startBoardSession` now sends the chip
  right away, because the start card's chip goes out before these fields are known. `resetSession` clears both
  fields. `endSession` already hides the chip.

## Files

- `dojo/DojoTrophies.java` (award: toastOrChat, `TROPHIES_ACTION`)
- `dojo/DojoService.java` (earn wrapper, `pointsViewers`, `pointsLine`, `pointsInk`, `pointsNotice`, merge window)
- `dojo/BoardSpar.java` (settle: three earn call sites only)
- `dojo/DojoWar.java` (finishBout and endWar: three earn call sites only)
- `sparring/SparPlayerRuntime.java` (`bondLine`, `rankedGateLeft`, reset)
- `sparring/SparringSystem.java` (`startBoardSession` loop, `bondLine`, `rankedGateLeft`, `rankedGateText`,
  `sparChipLines` tail). Nothing in `friendlyFistGuards` or knockdown code was touched.
- `sim/audit_ship_manifest.py` (block `§ lm 4.8.5 E2 E3 E5 E6 (dojo HUD)`, 8 checks)
- Probe: `tools/lm-ui-probe/src/com/dbzlegacy/uiprobe/V485Hud.java`. `UiProbe.java` is wired under `v485` and
  `v485hud`, in the full crawl, with a `hud485` FINAL step and v485 tags routed out of `hudReport`.

## Deviations from the brief and why

- The brief's examples "+5 Dojo Points — hosted a spar" and "+25 ... war win" show the format. The real HOST grant is
  2 (`Earn.HOST(2, 20)`), so the toast reads the real grant.
- E2 says "next to the existing chat line". Under the 4.7.80/4.7.87 no-doubling rule a HUD player gets the toast
  instead of the chat line (that is what `toastOrChat` does), and HUD-off players keep the chat. The words are the
  chat line's own, so the toast starts with the dojo's name rather than the word "Dojo".
- E5 is a toast for HUD players and a chat line for HUD-off players (before, nothing was shown at all). This is the
  same `toastOrChat` path every other dojo notice uses.
- E3 is the chip only. The summary line already existed.

## Probe results

Rig run `-Duiprobe.only=v485hud`, real LM client, jar built from this branch: **37 PASS, 0 FAIL**
(`docs/lm485-rig/hud/uiprobe-script.txt`). It covers:

- TROPHY (6): one dojo toast with the chat's words on the HUD player and no chat line for them; both wordings; the
  toast opens `go:dojo|dojo_trophies` and lasts `WAR_TOAST_MS`; a HUD-off disciple gets the chat line; a non-member
  gets nothing; re-earning a trophy sends no toast.
- POINTS (12): "+2 Dojo Points — hosted a spar" in the currency colour, opening Dojo Home; the disciple gets the same
  line in chat; the other dojo's fighter gets nothing; at the daily cap 0 is granted and nothing is shown, for anyone;
  with one point left under the cap the toast reads "+1 Dojo Point"; two grants at once add up to "+5 ... hosted a
  spar, training with a disciple" while chat keeps one line per grant; war win +25; war bout win +5 (a non-member
  earner is never told); disciple milestone +5; another dojo's grant never reaches the player. Also the real path: a
  counted friendly board spar (60 s or more, both fighters landing hits, a KO) settled through `BoardSpar.end` toasts
  "+5 Dojo Points — hosted a spar, training with a disciple", and the dojo gained exactly 5.
- GATE (6): at 2 of 5 the chip reads "Ranked in 3 more spars" at bout start; after the counted spar the next bout
  reads "Ranked in 2 more spars"; past the gate (5 of 5) the line is absent; a ranked bout never shows it.
- MENTOR (7): the master's chip has "Mentor spar · training your apprentice" from bout start; it is still there 10
  minutes into the session; the apprentice reads "training with your mentor" (friendly) or "+18% TP" (ranked); a spar
  with a non-bonded player has no mentor line; the chip hides when the bout ends; a full chip keeps Perfect, combo
  and recover and drops the gate line first.
- CLIENT (6): the real client drew `war` for the trophy shot, `coins` for the points shot and `spar` for the mentor
  shot, with the layout on screen and no overlaps between LM elements.

Build: `build.sh` passes every audit. The new block `§ lm 4.8.5 E2 E3 E5 E6 (dojo HUD)` is 8/8 OK.

## Screenshots

Real client, 1920x1080 at GUI 3 (`docs/lm485-rig/hud/`, JPG, 1280x720):

- `hud-v485-trophy.jpg`: the trophy toast ("LTProbe's Dojo earned the First Blood trophy. Build the trophy hall to
  put it on display.").
- `hud-v485-points.jpg`: the points toast "+5 Dojo Points — hosted a spar, training with a disciple". **Open issue
  for the lead:** DMZ Ultra's own quest tracker and its "New here?" card sit at the right edge, and they cover most
  of LM's right-side COINS card in this shot. This overlap already existed before this change (the ancient coin
  toast uses the same card slot). LM's client layout check sees only LM elements, so it reports ok. Fixing it is a
  client layout change, which is out of this part's scope.
- `hud-v485-mentor-gate.jpg`: the board bout's fight pill and the spar chip ("Recover within 5s ...", "Mentor spar ·
  training your apprentice", "Ranked in 3 more spars").

How the shots were taken (test only): with the stand-in partner idle, the session would end after about 10 s.
Meanwhile the spar chip sits in the bottom row and waits while toast cards fill the right side. So the probe hides
the earlier toasts and takes the chip shot 1 s into the bout. In a real fight both fighters are active, so the chip
stays up for the whole session (the probe checks this 10 minutes in).
