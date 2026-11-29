# LM 4.8.6 — concept doc updates

The concept docs this release's brief names (`dojo-spar-challenge-concept.md`, `spar-dojo-tutorial-concept/CONCEPT.md`) are not in this repo or on the build PC. These are the line changes each part calls for; apply them where those docs live.

## From docs/lm486-notes/buildwarn.md

- §10 (upgrades): "Buying an upgrade rebuilds its part of the hall (the whole hall when the purchase changes the
  hall's look, the style or the banner). When that would destroy blocks the master built there, the upgrade page (and
  the style page and banner picker) says so before the Buy button, with the room and about how many blocks. Buy re-checks
  and refuses once if the builds changed since the page opened."

## From docs/lm486-notes/roomsboard.md

- §10.2 (meditation room): "Members standing in the meditation room gain mastery by the room's tier: 1.25x at tier 1,
  1.5x at tier 2, 2x at tier 3." (replaces "×1.5 at any tier").
- §10.3 (training hall): "Training hall — TP by tier, anywhere in your dojo's plot, never in a spar or war or under
  the death TP penalty: 1.5x at tier 1, 2x at tier 2, 3x at tier 3." (replaces "Maxed training hall — 2x TP").
- Line-96 table row and the line-5 header: "maxed training-hall 2x TP" becomes "training hall 1.5x / 2x / 3x TP by
  tier" (and meditation "1.25x / 1.5x / 2x mastery by tier").
- §2: "A post leaves every open Spar Board the moment it disappears (the poster logs out, it expires, is accepted,
  taken down or removed by staff); viewers keep their page."

## From docs/lm486-notes/challenge.md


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

## From docs/lm486-notes/guide.md

- `dojo-spar-challenge-concept.md` §1: add "A show-once Sparring & Dojo guide (four steps: what sparring is, your
  first spar, in the ring, your dojo) explains the system the first time a player opens Sparring or Dojo. It shows
  once per account; Skip or finishing marks it done. Replay it any time from Sparring Home ('How sparring works') or
  Dojo Home ('How sparring and dojos work')."
- `spar-dojo-tutorial-concept.md` (CONCEPT.md): record the shipped copy above (rows trimmed to one line each), the
  page ids `spar_guide`, `spar_guide_first`, `spar_guide_ring`, `dojo_guide`, the action `spar_guide_done`, and the
  record key `lm_sparring_tutorial`.
