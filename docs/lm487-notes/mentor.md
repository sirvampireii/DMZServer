# LM 4.8.7 Part C: mentor TP for PU training spars (lead)

Reported case: a higher-level player training a lower one in a PU spar earned no mentor TP. The lower player had never
set Wants (the default draft is TP), so the acceptor did not train, no PU point events ran, and mentor TP (paid from the
lower player's point events) never fired. With the lower player opted in, a maxed mentor was paid; with both at PU 30
nobody had point events at all.

## What changed

- **Clause 1, the acceptor follows the post** (`BoardSpar`): `b.potentialB = acceptorTrainsPu(b.ranked, post.want(),
  draft(acceptor).want())`, true on a PU post or the acceptor's own PU draft, never in a ranked spar. The poster's line
  is unchanged. One accept path (one `startBoardSession` call), so board posts and challenges both get it. The bout
  result's "Potential Unlock" line already reads the flags per fighter (no UI change). No opt-out from a PU post: a
  player who does not want PU training accepts a TP post.
- **Clause 2, mentor TP decoupled from accrual** (`PotentialProgression.apply`): the HARD_MAX early return is now
  `boolean maxed = current >= HARD_MAX;`; the three gates (movement, 500 ms duplicate window, 5-method streak) stay
  where they were; then `giveMentorTrainingTp`, then `if (maxed) return;`, then the PU accrual (calculatePoints, HUD,
  level-up). The mentor call moved from just after `calculatePoints` to just before it (calculatePoints is pure), so
  it now precedes all accrual, as the brief's audit pin asks.
- `mentorTpDue(earnerLevel, otherLevel)` (higher-level partner) is used by both mentor awards. Constants unchanged:
  MENTOR_TP 50, TP_PER_LEVEL_DIFF 500, HARD_MAX 30, the 10 s subtitle throttle.
- Self-tests: `PotentialProgression.selfTest()` (boot, beside `Momentum.selfTest()`), the accept rule in
  `BoardSpar.selfTest()`.
- Unchanged and stated: the level-up bonus (level difference x 500) still pays only after a confirmed level-up, so
  never for a maxed trainee. Accepted side effects: a maxed earner now runs the gates (may see the movement hint, the
  method streak advances); accepting a PU post trains PU whether or not the acceptor meant to.

## Older records that followed the new rule

The 4.8.6 D and 4.7.68 audit checks pinned the old acceptor line (`draft(acceptor).want() == Want.POTENTIAL`); they now
pin the `acceptorTrainsPu` call and its rule. `V486Challenge` expected "the acceptor (TP) does not train" on a PU post
(three checks); they now expect the acceptor to train. `v486challenge` on the Part C jar: 26 / 0.

## Audit and probe

- `--- § lm 4.8.7 C ---` (8 checks): the row, the poster/acceptor lines and the comment, the single accept path and the
  per-fighter label, apply()'s order (gates, mentor, maxed return, accrual; no return between the gates and the
  mentor call), the level-up award after a confirmed level-up, `mentorTpDue` and the constants, the self-tests, the
  probe.
- Probe `V487Mentor` (set `v487mentor`, also in `v487` and the crawl, after V487Grace). The stand-in f1 is the
  higher-level mentor (its stats raised) and posts; the probe player, draft TP, accepts and takes the hits (a stand-in
  takes no hits through the damage path). TP is compared against what a 50 TP grant really adds to f1 (DmzRewards
  applies the TP gain multipliers: 52 on the rig).

## Not verified

The mentor subtitle on a real client (the probe reads TP, not the screen); world PvP outside a session (same apply()
path, not driven); a same-method streak past 5 at PU 30 (the probe clears the streak between events; the gate order is
pinned by the audit); a ranked spar with both drafts PU (the self-test pins it false).

## Concept doc updates

None named by the brief for Part C.
