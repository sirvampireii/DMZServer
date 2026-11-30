# LM 4.8.7 Part B: spar first-hit grace (lead)

A new spar gives the pair 15 seconds to land the first hit. Once a hit lands, the 6 s exchange grace applies for the
rest of the bout, as before. Repro on record: the Umaredzuki / bosspvp123 bout 1 ended 9 s after accept with no
damage exchanged, because the 6 s damage grace started at the session start.

## What changed

- `SparringSystem.FIRST_HIT_GRACE_PERIOD_MS = 15_000L` beside `SESSION_GRACE_PERIOD_MS` (6000, unchanged) and
  `DISTANCE_GRACE_PERIOD_MS` (4000, unchanged); `firstHitGraceMs()` reads `DifficultyConfig.sparFirstHitGraceMs`
  (15000, help line in `ConfigFieldHelp`) through `cfgMs`, like `sessionGraceMs()`.
- `graceMsFor(reason, firstHitLanded, distance, firstHit, session)`, a pure rule: distance → 4 s; the damage failure
  while neither fighter has landed a hit since the session started → 15 s; anything else (damage after a hit,
  movement) → 6 s. `handleRecoverableFailure` calls it.
- "Landed a hit since the session started" is `lastOutAt >= startAt` with `lastOutPartner` naming this partner, for
  either fighter (stamps already kept; no new field).
- **When the first hit lands during the 15 s grace** (one fighter hits, the other has not yet, so the failure is still
  the damage one): the remaining grace drops to 6 s from that hit, never longer than what was left. Without this the
  reason stays the same and the 15 s grace would keep running after the match has started, against the brief's
  "once the first hit lands, the existing 6 s grace applies". The grace warning is re-sent with the shorter time
  ("Recover within 6s") for chat players; HUD players see the chip countdown.
- Self-test `SparringSystem.graceSelfTest()` (run in `BoardSpar.selfTest()` beside `activitySelfTest()`).
- Unchanged: `activityFailure`, the PU exemption (a PU session never starts a damage grace), the movement rule,
  counted / credit, the 5-minute bout timeout, the hit windows, the "Recover within Ns" text (it reads `graceUntil`).
- `ConfigFieldHelp.class` re-baselined in `reference/prestige-shop-228.1/` (one help line).

## Audit and probe

- `audit_ship_manifest.py`: the 4.7.17 timers check keeps its 6000 / 4000 pins and adds
  `FIRST_HIT_GRACE_PERIOD_MS = 15_000L;` and `sparFirstHitGraceMs = 15000L;`; the "spar*Ms fields with help lines"
  check lists `sparFirstHitGraceMs`; new block `--- § lm 4.8.7 B ---` (7 checks).
- Probe `V487Grace` (set `v487grace`, also in `v487` and the crawl, after V486Challenge's bouts).
- `V486Challenge`'s PLAIN check (a friendly TP bout with no damage) expected the end within 12 s; it now expects the
  15 s first-hit grace (13.5–17.5 s).

## Concept doc updates

`dojo-spar-challenge-concept.md` §1 (not in this repo), one line: "The first 15 seconds of a bout are for landing the
first hit; after that the 6-second exchange grace applies."

## Rig

`v487grace`: **11 PASS / 0 FAIL** (`docs/lm487-rig/grace/uiprobe-script.txt`). No hit: the grace set at the start is
15 s, alive at 9 s, ended 15.8 s after accept. A hit at 2.9 s: the grace left drops to 5.9 s, ended 7.2 s after the hit.
Drifting apart before any hit: 4 s distance grace, ended 5.0 s after drifting. Not driven: a two-sided exchange (the
fake fighter takes no hits through the damage path, so every rig hit is one-sided) and a movement lapse after the
first hit (the pure-rule self-test pins both at 6 s); a real chat "Recover within 15s" line (the probe player has the
HUD, which shows the chip countdown instead).
