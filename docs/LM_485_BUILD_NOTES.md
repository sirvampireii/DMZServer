# LM 4.8.5 build notes

4.8.4 audit fixes, Friendly Fist extension, dojo room design and dojo HUD visuals.

| | |
|---|---|
| Branch | `lm-485-dojo-ff-rooms-hud` (off `main` at 1eae568e) |
| Manifest row | `lm-485-dojo-ff-rooms-hud`, checks in the `§ lm 4.8.5` blocks of `sim/audit_ship_manifest.py` |
| Probes | `V485Fights`, `V485Hud`, `V485Design`; all with `-Duiprobe.only=v485`, each alone with `v485fights`, `v485hud`, `v485design` |
| Part notes | `docs/lm485-notes/` (`fights.md` A3 A4 B C E1 E4, `hud.md` E2 E3 E5 E6, `design.md` D1-D10) |
| Rig results (committed) | `docs/lm485-rig/` (`fights/`, `hud/`, `design/` with screenshots; `all/` the combined run) |

Built in three parts on their own branches and merged here. A1, A2, the version and the manifest row were done on this
branch directly.

## What shipped

- **A1.** The 4.8.4 manifest row names Part N and the Momentum max rule.
- **A2.** The 4.8.4 rules notes give the meditation box as y 2-8.
- **A3.** A war whose ring is still not ready 30 s after sign-up closes is cancelled. Both masters (and the signed-up
  fighters) are told in plain words; staff get a WARN line with both dojo ids and the ring job state. Self-test.
- **A4.** Room boosts follow the plot the player stands on: any member (master or disciple) gets meditation x1.5 and
  the maxed training hall's 2x TP; visitors get nothing; never in a bout.
- **B.** Up to 10 Friendly Fist heals per fighter per board bout; the 11th knockdown is the KO; with Friendly Fist off
  for both, the first knockdown is the KO. "Friendly Fist saved you — N saves left this bout." Self-test re-pinned.
- **C.** Friendly Fist also guards informal player fights (no spar, no rival challenge): either fighter's Friendly Fist
  leaves the victim at 1 HP, and both hear "Friendly Fist held the blow" at most once per 30 s per pair. Rival
  challenges stay lethal, mobs unchanged, every dimension. Self-test.
- **D.** Rooms, balcony, rings, mezzanine and garden dressed so basic and refined rooms stop reading empty; lit
  (earned) and unlit (not earned, with how to earn it) trophy plinths; a rail opening so the walkway overlooks the
  training floor; a different hall shell per tier (low plain roof, unchanged, steep roof with a hip-roofed porch); a
  floor outline and rope for unbuilt rooms; style corner posts outside each ring's 12-block ring-out half; a small pond
  and benches in the level 1 garden. All structure pieces and upgrade pictures re-exported.
- **E1.** BOOST pill: "Meditation ×1.5 mastery", "Training hall 2x TP" while they apply.
- **E2.** Trophy toast (WAR) to the online members, with the trophy hall built or not wording.
- **E3.** SPAR chip "Ranked in N more spars" during an unranked board bout while still gated.
- **E4.** FIGHT pill "Friendly Fist saves left: N" per fighter in a guarded board bout; "No Friendly Fist saves left"
  after the tenth.
- **E5.** Dojo Points toast (COINS) with the reason and the amount actually granted after the daily cap, to the
  earning dojo's master and its earning members; grants within 1.5 s add up into one toast. Nothing when 0.
- **E6.** A SPAR chip line for the whole mentor spar, on both sides.

## Picks

Every pick was left un-struck and built; alternatives took the first option: A3 30 s, C1 either fighter's Friendly
Fist, C2 the 1-HP cap, D5 lit/unlit plinths, D6 rail opening, D7 per-tier shells, D8 unbuilt marker, E6 mentor line.

## Deviations and things to know

- Index: plot height 54 -> 58 (the masterwork roof); `hallVersion` 2 -> 3, so every dojo rebuilds once, whole, on
  first load. Every room box, `floorY`, `ceilY`, rings, landing points and plinth spots are unchanged.
- Trophy hall plaques between the banner poles are open trapdoors, not signs (blank structure signs are editable).
- Toasts show the real grant (hosting a spar is +2, not the brief's example +5). A trophy toast replaces the chat line
  for HUD players; HUD-off players now get a chat line for each Dojo Points grant (points were silent before).
- With either fighter's Friendly Fist on, an open-world player kill can no longer happen outside a rival challenge,
  which changes what can count toward rivalry.
- On screen, DMZ's own stat panel covers the left end of LM's top-row pills, and DMZ Ultra's quest tracker covers most
  of the right-side toast slot (the Dojo Points toast). The lines are sent and drawn; moving them needs a client change.
- Basic quarters still read fairly empty at eye level: the brief moved only the rug and the plant down.
- A lower old roof can stay hidden inside a taller roof's closed attic after a tier change (not visible).

## Verification

Per the owner's rule, only the changed flows and the edited pages (the Dojo upgrade pages' pictures) were checked.

- build.sh: every audit passes.
- Each part with a real client: fights 37/0, hud 37/0, design 23/0 (screenshots in `docs/lm485-rig/<part>/`).
- Combined (`-Duiprobe.only=v485`, no client rendering): **85 PASS / 0 FAIL** (`docs/lm485-rig/all/uiprobe-script.txt`).
  The only checks it lacks are the client-drawing and screenshot ones, which run in the solo runs above.
- Not verified: a lethal mob hit live, the Time Chamber, a full-length live board bout, Dojo Points toasts from a real
  war (exercised through the helper).

## Deploy

Forge jar change: full restart. Every dojo rebuilds once on first load (budgeted). No data migration.
