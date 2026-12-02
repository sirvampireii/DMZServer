# LM 4.8.8 Part A: practice spars against a shadow dummy

**What a player sees:**

- A **Practice spar** button on Sparring Home, plus the friendly spar count line ("Friendly spars 1 of 3 for ranked", or "3 - ranked is open").
- The practice page has a row of four strength buttons (25 / 50 / 75 / 100%, default 100%) and Start practice.
- While a bout runs, the same page shows the time left, the damage both ways, and "Stop (won't count)".
- The result page says whether the bout counted and offers "Practice again at N%".
- The guide's step 2 has one more row: "Solo: a practice spar on Sparring Home counts too."

## How it works

Code: `dojo/PracticeSpar.java` and `gui/ultra/PracticeSparScreen.java`.

**The shadow:**

- It is DMZ's `ShadowDummyEntity`, created from `MainEntities.SHADOW_DUMMY`.
- It spawns in a free ring of the player's own dojo, 6 blocks across from the player.
- **Stats:** DMZ's `copyStatsFromPlayerWithPercent` (the repeatable summon's share copy) sets them.
  - That method clamps the share to 25-75%.
  - For 100%, LM scales the 75% copy by 4/3: max HP, health, melee damage, battle power and ki blast damage.
  - The summon's `applyPenalties` is **not** applied, so the player keeps their full stats.
  - The shadow is **not** tagged `dmz_player_shadow`, so `ShadowDummyLimiter` ignores it.
- **How LM handles it in code:**
  - The class extends GeckoLib types LM does not compile against, so LM works with it as a `Mob` and calls the copy reflectively.
  - LM holds the live entity by reference, because a fresh entity was not visible by UUID on the rig.
- **Fighting back:** DMZ's own AI fights. LM re-targets the shadow at the player 4x a second and puts it back in the ring if it strays.

**The bout uses the board bout's rules:**

- `SparringSystem.activityFailure` and `graceMsFor`: a 15 s first-hit grace, then the 6 s exchange and movement grace, and the 4 s distance grace.
- The shadow always counts as moving.
- Ends (4.8.9):
  - **The shadow can't be knocked out.** A hit that would kill it counts its HP for the player, then heals it to full,
    and the bout goes on (`hitRule`, `onDamage`). The death backstop (`catchDeath`) does the same for any other death
    path. There is no player-KO end any more.
  - **The 5-minute clock is the normal counted end:** a timeout, more damage wins.
  - A lethal blow on the player is still cut to 1 HP and is a KO, the shadow's win.
  - Leaving the dojo world or the plot is a ring-out.
  - Stepping past the ring edge puts the player back in the middle.
  - Running out of grace ends the bout as a timeout draw, the same way a board session's inactivity end does.
  - A shadow that is actually removed from the world ends the bout as "shadow vanished" (GONE); nothing is left to heal.
  - In 4.8.8 a lethal blow on the shadow was a KO, so a strong player ended the bout in seconds.
- The shadow's target is locked on its player (4.8.9): `LivingChangeTargetEvent` at highest and lowest priority swaps any
  other target for its player, and the pulse also forgets any revenge target that isn't its player.
- A practice holds its ring (`BoardSpar.freeArena`).
- While it runs, the player cannot post or accept on the board, and nobody can accept their post. Their old post comes down at start.
- The practice player and their shadow trade hits only with each other. The dojo world's ki rule lets the shadow's ki hit its own player.

**Counting:**

- `BoardSpar.countedRule`, which the board's own `settle` now uses too: a decisive end (KO, ring-out or timeout), at least 1 minute, and at least 10 damage each way.
- A counted practice adds one to the player's `unrankedSpars` and does nothing else.

**What the shadow side never touches:**

- No dojo record for the shadow.
- No TP and no PU points; the practice never opens a spar session, so the session's TP, PU and mentor paths cannot fire.
- No weekly spar win, no host points and no clout.
- DMZ pays about 2 TP a hit on a mob, and its `TPGainEvent` names no source. So every TP gain is zeroed while a practice runs (`onPracticeTpGain`, lowest priority).

**Cleanup:** the shadow despawns on every end: a KO of the player, ring-out, timeout, stop, logout and server stop. A tagged shadow that loads with no running practice is dropped on join.

## Rig

`docs/lm488-rig/practice/`, set `v488practice`, final jar: **34 / 0**.

- **The four shares:** the shadow spawns in the ring every time. Max HP is 5 / 10 / 15 / 20 and melee 0.2 / 0.4 / 0.6 / 0.8, so 25% is 0.25 of 100%. The rig player's battle power is 0, so BP reads 0 at every share.
- **The shadow's own AI fought back:** it dealt damage within 10 s with no scripted hits.
- **Bouts that don't count:**
  - No damage ended on the first-hit grace at 15.4 s.
  - A KO at 3.9 s.
- **A counted bout:** 64 s of hits both ways, then a KO. The count went 0 -> 1, and Sparring Home's line moved.
- **No payouts:** TP unchanged across a hit, the KO and the whole bout; PU points 0 -> 0; weekly spar wins 0 -> 0; no spar session opened.
- **Practice and board bouts mixed to 3:** practice, then a counted board bout, then practice unlocked ranked. Practice still opens and starts afterwards.
- **Cleanup:** the shadow was gone after every end.
- **Page height:** every page opened fits within 300 px. Sparring Home is 286 px after Staff Admin moved onto the Spar TP chat row; it was 308 with the Practice row before that.
- **Layout analysis:** no problems. At GUI 3 every page is native size; at GUI 4 the smallest scale is 0.874; no page scrolls.

**Earlier runs:**

- **First run:** the guide row "No partner? ..." wrapped, and the boot self-test stopped the server.
- **Second run, 14 / 18:**
  - The shadow looked gone at once (the UUID lookup).
  - 100% equalled 75% (DMZ's clamp).
  - Sparring Home was 308 px.
- **Third run, 32 / 2:** about 2 TP per hit on the shadow.

**Not verified:** a real player fighting the shadow by hand on the live server. The rig's hits go through the real damage path but are scripted.
