# LM 4.8.15 build notes: audit fixes (2 critical, 11 high) and the war win cap

Branch `lm-4815` off `main` at `dfbb99bc` (LM 4.8.14 merged and live). Correctness only: no balance change.
Manifest rows: `lm-4815-*` (14). Changelog: ten `4815-*` entries. Audit section: "§ lm 4.8.15".

## The fixes

| # | Fix | Mechanism |
|---|---|---|
| 1 | Coin duplication on a partial insert | `AncientCoinEconomy.dropOrAdd` counts the free room first (`insertExact`), hands `Inventory.add` only what fits and drops only the remainder. Sibling `giveStacksInventoryOnly` (creative mode deleted the remainder but counted it placed) uses the same helper. Paths checked: grantExact/grantCopperExact/grantChange, BoardSpar wager payouts and refunds, PlayerBossSummons, EndDimensionStrength rewards, refundCoinsNoWorldDrop, migrateWalletToItems; dropInWorld, DragonBallRadarPickup, UltraWeightShopScreens and the dragon egg were already correct. |
| 2 | Bridge gave every player a level-4 source | `MohistCommandBridge.forPlayer` sets the player's own vanilla op level. `commandSource`: real console/RCON by Bukkit interface (Mohist's console is `ColouredConsoleSender`, which the old name check missed — it only worked through the fail-open fallback); an online player becomes that player; anything else runs nothing. `StaffAccess.isStaffSource` checks the player behind the source; the level shortcut is only for the real console (no entity, level 4). Command blocks, functions and run-as-entity fail staff/admin. Admin stays staff AND (console OR creative). |
| 3 | Ki weapon TP inside bouts | `KiWeapons.inFormalBout`: dealt and taken TP pay nothing while either fighter is in a board bout (friendly or ranked) or a practice spar, or the target is a practice dummy. |
| 4 | Ranked spar TP paid per hit | Hits are held (`pendingAwards`, per-mentor share lists) and replayed one grant per hit at settle only for a counted bout (same total as 4.8.14 paid per hit — DragonMineZ rounds every grant). Forfeit, disconnect, under 60 s, one-sided or staff-cancelled: nothing paid. In-bout lines read "pending"; the result's "TP earned" is what was paid. No clawback path needed. |
| 5 | Inspect never expired | `AdminInspectSessions.resolveSubject` re-checks staff every packet; 30-minute TTL; offline subject ends it; logout of either side clears it (`DifficultyEvents.onLogout` → `clearAllInvolving`). |
| 6 | Corrupt store emptied then overwritten | New `data/StoreFiles`: quarantine to `<name>.corrupt-<stamp>` (never replaced or deleted, logged at error), temp + atomic rename saves, and a load guard. Used by DojoStore, SparStore, RivalStore, RivalProgression, CharacterServicesStore, ChamberWaveCooldown. A failed first load starts empty and writes nothing until something changes; a failed reload keeps memory; an unmovable file is never saved over. Staff dojo and rival reloads report a failed read. |
| 7 | Wager escrow crash window | `DojoStore.saveNow()` (through the guard and atomic write). Escrow: afford check → record → save → charge (save fails: nothing taken; charge fails: record removed and saved, poster refunded). Points escrow: points and record in one save, rolled back on failure. Settle / staff cancel: remove escrow, write points and owed records → save → coins. Owed payout at login: remove record and save → coins (save fails: record kept, nothing paid). Stale refund at start: convert to owed/point refunds → one save. |
| 8 | Race/class/reskin cooldowns lost at restart | Synchronous `CharacterServicesStore.save()` where each cooldown is set, plus a once-a-minute save pulse and a save at shutdown. |
| 9 | Global boost pulse destroyed stronger effects | `GlobalBoostEffects`: the level a boost granted is recorded in the player's data (`lm_global_tp_boost_amp` / `lm_global_mastery_boost_amp`); the effect is the boost's own only while that record matches. Weaker is raised, equal or stronger not granted is left alone, only the boost's own is removed. Death-penalty guard unchanged. |
| 10 | Prestige granted before reset | Copy stats and skills → DMZ reset → verify the level fell → only then add held/lifetime. On failure the stats copy and then the skills copy are put back exactly (DMZ's `load`/`copyFrom` rebuild form skills, so skills are copied apart), synced, nothing granted, failure shown. Per-character in-progress guard and a one-shot menu confirm token. Test hook `PrestigeSystem.testFailNextReset` (off, no command or menu). |
| 11 | Dead nemesis gate | Ultra 0.5.7 has no `com.dmzultra.journal` (JournalMigration retires it) and no replacement meet/spawn class, so the mixin, `NemesisSpawnMode`, its plugin check and the build's 0.2.9 compile requirement are removed. The setting had no menu since 4.6.236 (no changelog entry). The mixin plugin now warns, by name, for every registered server mixin it does not apply. |
| 12 | Hurt/target change scanned The End | `EndDragonIndex`, kept by entity join/leave events (leave drops only real removals), cleared on End unload, rebuilt with one scan, reconciled at most once a minute from the End pulse; reports only dragons the level's own lookup lists (same as the old scan). Retarget checks the dragon after the tier gate. `DifficultyEvents.onChangeTarget` keeps its participation-gated check, now O(1). |
| 13 | Dummy and dragon pulse scanned every tick | `ShadowDummyLimiter` checks the accepted dummy first and finds dummies by id (`getEntity`); the dragon extra-attack pulse returns at once with no tracked dragon. |
| amendment | War win cap | `DojoCatalog.WAR_WINS_DAILY_CAP = 3`, counted in `Dojo.daily` under `warwins|<UTC epoch day>` (pruned like the other daily keys, saved in dojos.json). `DojoWar.endWar` claims before any win credit; past the cap the war finishes, records and announces with "Daily war win cap reached, so this win doesn't count toward the record, points or clout."; warWins, WAR_WIN points, war-win clout and War Champion / Flawless War are skipped. Losses always record and use no cap; staff-cancelled wars never reach endWar. Wars tab Record line: "… lost - wins today x/3". |

## Siblings reported, not fixed (out of scope)

- GlobalTpBoost / GlobalMasteryBoost state files and the config/telemetry writers (CharacterServicesConfig, DifficultyConfig,
  ConfigEditor, ChangelogData, CnpcDataMigrator, LmPlayerDataMigration, HotPathConfig, VipersCallBlacklist,
  FightingClassCatalog, SagaResetConfig, Balance/SystemTelemetry) still truncate and rewrite in place.
- `SparStore.load` never cleared dojoChallenges / dojoProfiles / dojoHallOfFame / dojoSeason before a reload (a staff
  reload can duplicate the hall of fame). Pre-existing.
- Staff "clear all dragons", the crystal clear after a kill and the ki-projectile fallback still walk the End (not on
  the hurt, target or per-tick paths).

## Behaviour notes for staff

- An `/lm` sent through the Bukkit layer by a command block or a proxied `/execute` now runs nothing (before, it ran as
  the console).
- A Bukkit-op-only player who is not in the vanilla ops list gets a level-0 source but still counts as staff through
  `isStaff` (Bukkit op and permission nodes).
- A mentor must be online when a ranked hit lands and at settle to receive the share.
- Building no longer needs a dmzultra 0.2.9 jar (`build.sh` picks `mods/dmzultra-0.4*.jar`).

## Tests

Probes (each alone with its set, all in the full run): `V4815CoinPerms` (v4815coinperms), `V4815Spar` (v4815spar),
`V4815Stores` (v4815stores), `V4815BoostPrestige` (v4815boost), `V4815Perf` (v4815perf), `V4815WarCap`
(v4815warcap).

Final jar sha256 `597a4c7b96c1289d77ebfbd4fb384dbc01e284fdddcd1e66b34b180a49d05223`:

| Set | Result |
|---|---|
| v4815warcap | 19/0 |
| v4815coinperms | 18/0 |
| v4815perf | 13/0 |
| v4815boost | 23/0 |
| v4815stores | 14/0 |
| v4815spar | 21/0 |
| v4814 / v4813chamber / v4813 | 12/0, 18/0, 8/0 |
| v4812 / v487 / v488 | 47/0, 53/0, 77/0 |
| v483 / v484 / v486 | 109/0, 152/0, 128/0 |

Found and fixed on the rig before these results: a summed ranked settle paid more than the same hits one by one
(settle now replays each hit), the dragon index reported dragons the old scan could not see and dropped live ones on
chunk untrack, and the prestige rollback lost form skills (DMZ's load rebuilds them; skills are now copied back apart).
`V484Rules` own-plot payout check follows fix 4 (a ranked hit is held; the held hits paid as settle pays them do not
double). v4813 needs the rig-only melee jar in `RIG_SERVER_ONLY` (as in 4.8.13).

Not covered on the rig: Apothic Attributes (real Ki weapon TP; the probe checks the bout gate), live Mohist/Bukkit
senders (the probe drives the bridge with stand-in senders), a real crash (simulated by save/reload ordering).

## In-game checks (only the edited behaviours)

1. Pay coins into a nearly full inventory: inventory plus the drop equals the payout.
2. A non-staff alt can't revive others or open admin in creative; staff can.
3. A friendly bout with experience-gained gear gives no Ki weapon TP.
4. A ranked forfeit under 60 s keeps no TP; a counted bout pays at the end ("TP earned" matches).
5. Inspect ends on logout and on demotion.
6. A race change cooldown is still running after a restart.
7. The training hall's 3x holds during a weaker global boost.
8. Prestige completes normally (the confirm page's Confirm button still works).
9. Win a war at the cap: the announcement says it doesn't count and the Wars tab record doesn't move.
