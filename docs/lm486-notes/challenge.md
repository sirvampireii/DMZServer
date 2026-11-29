## Part D: challenge kind and want on the challenge page; PU-training spars don't need damage; ranked gate 3 (branch `lm-486-challenge`)

### What changed

- **Challenge page (`UltraDojoScreens.openChallengePick`).** It now has the post page's Kind button (`do:board_mode`,
  "Kind - Friendly/Ranked", the dim "Kind - Friendly" while ranked is locked) and Wants button (`do:board_want`,
  TP -> PU training -> Anything). They are the same draft actions as Post a spar. On this page the action carries the
  page as its arg (`do:board_mode:pick_challenge[:n]`), so `UltraDojoScreens.handle` re-renders the challenge page
  (same page of names) instead of jumping to Post a spar. The post page sends the actions with no arg and still
  reopens Post a spar. The line reads "Challenge one player to a friendly spar for PU training, no wager." (kind + want
  + wager). "To change that, set it on Post a spar first." is gone. The post page's PU note ("Potential Unlock trains
  only in friendly spars, never in ranked ones.") is carried. While ranked is locked the page also shows the post
  page's gate line ("Ranked unlocks after 3 friendly spars: N to go."). On a Kind tap from this page the notice reads
  "Next challenge: ranked." instead of "Next post: ranked." (same draft).
- **The challenge names the want (`BoardSpar.post`).** `what` now comes from the new `BoardSpar.sparWhat(ranked, want,
  kind, amount)`: "friendly spar for PU training, no wager", "friendly spar, open to anything, no wager", or the plain
  "friendly spar, no wager" for TP. It feeds `postNotice` (chat line or HUD toast) and the "Challenged X to a ..."
  line, plus the "Posted a ..." line. The board post line is unchanged (it already shows "PU").
- **PU-training sessions skip the damage gate (`SparringSystem.tickActivity`).** The gate is now a pure rule,
  `activityFailure(apart, held, hitA, hitB, movedA, movedB, potential)`. `potential` is
  `trainsPotentialInSession(player) || trainsPotentialInSession(partner)`, the existing check: a friendly spar and
  that fighter's own Want.POTENTIAL opt-in. In such a session a missing hit is not a failure. No "Recover within ... -
  both fighters must resume exchanging damage" line fires, and no grace starts at accept. The distance failure (30
  blocks, 4 s grace) runs first, as before. The movement failure runs exactly where it ran before: once both fighters
  have a recent hit. `handleRecoverableFailure`, `PotentialProgression`, counted / credit (60 s and 10 damage each) and
  the ranked-never-trains-PU rule are untouched.
- **Ranked gate 5 -> 3 (`DojoCatalog.RANKED_GATE`).** Every display string already reads the constant. Pins are
  updated: the `BoardSpar.selfTest` gate check (`!= 3`, "ranked unlocks after 3 friendly spars"), and in
  `audit_ship_manifest.py` the 4.8.4 G check (~2219) and the 4.7.68 gate check (~3445, now "3 friendly spars (5 before
  4.8.6)"). The 4.8.4 manifest row stays as history.
- **Self-tests.** `BoardSpar.selfTest` pins the gate, the `sparWhat` texts, and the new
  `SparringSystem.activitySelfTest()`. That self-test covers: PU skips the damage failure, non-PU still fails it,
  distance still fails both, and the movement check and the ki/clash hold are unchanged.
- **Audit.** A new block, `--- § lm 4.8.6 D ---` in `sim/audit_ship_manifest.py`, has 10 checks, including the manifest
  row and the probe wiring.
- **Probe.** `tools/lm-ui-probe/src/com/dbzlegacy/uiprobe/V486Challenge.java`, set `v486challenge`. It is also wired
  under `v486` and in the full crawl after V485Design, and its tick steps run after V485Fights.

### Files

- `tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraDojoScreens.java`:
  openChallengePick, `CHALLENGE_ORIGIN` / `fromChallenge`, and the Kind/Wants re-render branch in `handle`.
- `.../dojo/BoardSpar.java`: `sparWhat`, post()'s `what`, the "Next challenge" notice, self-test pins.
- `.../dojo/DojoCatalog.java`: `RANKED_GATE = 3`.
- `.../sparring/SparringSystem.java`: tickActivity, `activityFailure`, `activitySelfTest`.
- `tools/dmz-adaptive-difficulty/sim/audit_ship_manifest.py`: two re-pinned gate checks and the 4.8.6 D block.
- `tools/lm-ui-probe/src/com/dbzlegacy/uiprobe/V486Challenge.java` (new) and `UiProbe.java` (wiring).

### Deviations and decisions

- **Movement check placement.** The brief says to skip the damage-exchange failure for PU sessions and keep the
  distance and movement failures "as today". Today the movement check only runs once both fighters have a recent hit
  (it is the `else` of the damage check). I kept it there. A PU bout where nobody hits therefore stays alive (the
  brief's "standing in the ring dealing no damage" case). A PU bout where both trade hits but stand still still fails
  "both fighters must resume moving", as today. Running the movement check on its own for PU sessions would have
  ended the no-damage PU bout after 6 s too, which contradicts the brief's rig case.
- **Ranked + PU wording.** `sparWhat` names "for PU training" only on a friendly spar. A ranked spar never trains PU, so
  a ranked challenge with Wants = PU training reads "ranked spar, no wager". Anything reads ", open to anything".
- **Challenge page size.** With a two-row challenge line, the two-row PU note and the gate line (five text rows), eight
  names plus the pager went over the 300 px budget (~307 px by the layout maths). The page now shows six names per page
  when the text takes more than four rows, and eight otherwise. The row count uses the same `UltraStyle.wrapBody`
  width the spec wraps with.
- **Kind notice.** A Kind tap from the challenge page says "Next challenge: ranked." The wording is the only change to
  `BoardSpar.apply`, and it is keyed on the same page arg.
- **Wants on the challenge page also updates an open board post's want.** This is the existing ACT_WANT behaviour
  (one draft, `POSTS.computeIfPresent`), kept as is.
- **Ultra GUI kit / corpus.** `tools/ultra-gui-kit` has no Spar Board pages. The `tools/lm-gui-corpus` copy of the
  challenge page is a pre-4.7.84 snapshot that is not regenerated per release, so neither was edited. The kit corpus
  refresh (`gen_lm_corpus.py`) runs from a full matrix run at release time.

### Probe results

Rig set `v486challenge` (`-Duiprobe.only=v486challenge`, real LM client, 3 screenshots): **26 PASS, 0 FAIL**.
Committed copy: `docs/lm486-rig/challenge/uiprobe-script.txt` (run dir
`C:/Users/antho/DMZRig/results/v486-challenge/v486challenge/`). Screenshots: `docs/lm486-rig/challenge/*.jpg`.

- Self-test clean (gate 3, `sparWhat`, activity rule). RANKED_GATE = 3.
- Challenge page: Kind and Wants carry `do:board_mode:pick_challenge` / `do:board_want:pick_challenge`. The line reads
  "Challenge one player to a friendly spar, no wager." and the old "Post a spar first" line is gone. The PU note is
  shown. Every button is at least 80 px wide (min 198).
- A Kind tap re-renders the challenge page (Kind - Ranked, "ranked spar" line, notice "Next challenge: ranked.").
  Wants cycles TP -> PU training -> Anything -> TP and the line follows ("for PU training" only when friendly; "open
  to anything"). A tap from page 2 of names stays on `pick_challenge:1`. On the post page, Kind still reopens
  `board_post`.
- Budget with 11 others in a dojo: locked with five text rows 285 px (6 names + pager), unlocked 281 px (8 names), coin
  wager 281 px.
- Gate: at 2 counted spars Kind is dim "Kind - Friendly" (nav:none) and the page says "1 to go". A Kind tap and a
  ranked challenge are refused with "Ranked unlocks after 3 friendly spars. You have 2.", and nothing is posted. At 3,
  Kind toggles to Ranked and a ranked post goes up.
- A PU challenge: "Challenged LTProbe to a friendly spar for PU training, no wager." The target's HUD toast reads
  "V486Chal1 challenges you to a friendly spar for PU training, no wager." The board line shows "wants PU". On accept
  (poster PU, acceptor TP), A=true and B=false.
- PU bout with no damage: alive 11 s after accept, no grace on either fighter. A hit on the TP acceptor gives them 0
  PU points. Moving the start back to the 5-minute clock settles it as "time ran out" (300 s).
- The player posts PU and a TP stand-in accepts: a hit after moving gives +1 PU, a hit without moving gives +0. With
  the fighters at opposite ring corners (31.1 blocks apart), the distance grace starts and the bout ends on it.
- A plain friendly TP bout with no damage: the damage grace is running at 4-5 s and the bout ends 6.95 s after accept,
  "time ran out". The brief's "~9 s" was a live report; the rig's pulse runs the 6 s grace from the first tick.
- Visual: `challenge-locked-crowd-gs3/gs4.jpg` show five text rows, Kind dim, Wants, six names, the pager and the
  footer, with no scroll at GUI 3 and 4. The repeated "Challenge a player" breadcrumb in the shots comes from the probe's
  own open order (`pick_challenge:1`, then `pick_challenge`). A Kind or Wants tap reloads the same page id, which
  NavHistory leaves unchanged.
- The first run had 1 FAIL from the probe itself: the HUD helper joins wrapped toast rows with "/", so the toast read
  "friendly/spar". The check now reads the rows as one sentence. The rerun is the committed one.

### Concept doc updates

For `dojo-spar-challenge-concept.md` (not on this machine):

- §2 line 64 ("a challenge is just a ranked spar"): replace with "A challenge is a friendly or ranked spar, chosen on
  the challenge page (Kind button, same as Post a spar), with the challenger's Wants (TP, PU training, Anything) and
  wager. The challenged player's notice names all three (e.g. 'a friendly spar for PU training, no wager')."
- §1 line 56 and the §1 PU paragraph: add "A session where either fighter trains Potential Unlock (a friendly spar,
  their own Wants = PU training) has no damage gate: the bout never ends for lack of hits, and no 6 s grace starts at
  accept. It still ends on KO, ring-out, forfeit, disconnect, the 5-minute clock, or the fighters drifting more than 30
  blocks apart. PU points still come only from hits, under PotentialProgression's own gates (movement, method streak,
  curve, hard max 30)."
- §1 line 161 ("the 5-unranked ranked gate"): becomes "the 3-friendly-spar ranked gate (counted spars: 60 s and 10
  damage each)".
