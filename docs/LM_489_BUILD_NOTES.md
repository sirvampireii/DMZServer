# LM 4.8.9 build notes

LM 4.8.9 has three parts in one build:

- **A:** the practice spar shadow can't die. A lethal hit heals it to full, and the bout runs to the clock.
- **B:** the shadow only ever targets and hits its own player.
- **C:** the starter kit fires once per account across DMZ Ultra character slots, so a slot switch can't lead to an
  inventory wipe.

| | |
|---|---|
| Branch | `lm-489`, off `main` at 45c9ba3d |
| Version | 4.8.9 in `AdaptiveDifficultyMod.VERSION`, `mods.toml`, `MANIFEST.MF` and the GUI `plugin.yml` |
| Manifest rows | `lm-489-practice-dummy` (A and B) and `lm-489-starter-kit-slots` (C). The checks are in `§ lm 4.8.9` of `sim/audit_ship_manifest.py`. |
| Changelog | 4.8.9 release: `489-practice-dummy` and `489-starter-kit-slots`, both Sparring, both client updates |
| Probes | `V489Practice` (`v489practice`) and `V489Starter` (`v489starter`). `v489` runs both; the crawl runs both after V488Practice. |
| Notes | A: `docs/lm488-notes/practice.md` (the Ends section). C: `docs/lm489-notes/starter-kit.md`. |
| Rig results | `docs/lm489-rig/`: `practice/`, `starter/` and `older-sets/` |

## A: the shadow can't die

- **Hit rule (`PracticeSpar.hitRule`):** a lethal hit on the shadow counts its HP for the player, then heals the shadow to
  full, and the bout goes on. A lethal hit on the player is still cut to 1 HP and is a KO, the shadow's win.
- **Death backstop (`catchDeath`):** any other death path heals the shadow to full and the bout goes on.
- **Normal counted end:** with no KO of the shadow, a counted practice ends on the 5-minute clock (a timeout, more damage
  wins). The counted rule is unchanged.
- **Practice page:** says "Your shadow won't go down. Spar it until the 5-minute clock runs out." The old "KO, ring-out or
  the clock" sentence is gone, and the page now opens at 284 px, 297 px while a bout runs.

## B: the target is locked

- **Target lock:** `LivingChangeTargetEvent` handlers at HIGHEST and LOWEST swap any target other than the shadow's own player
  for that player. DMZ's `DBSagasEntity.setTarget` passes through to `Mob.setTarget`, which posts this event. While the
  player can't be fought, the shadow gets no target at all.
- **Pulse:** it still re-targets the player every 5 ticks, and now also clears any revenge memory of someone else.
- **Unchanged:** `blocks()`, and share scaling. DMZ's ki blasts already name the shadow as the causing entity.
- **New fallback (`attackerOf`):** a ki projectile with no causing entity counts as its owner's attack.
- **Rig, with a bystander standing beside the ring for a whole 5-minute bout:**
  - The shadow targeted its player on all 6,002 ticks.
  - 29 of 29 forced retargets and 29 of 29 revenge memories were put back at once.
  - 87 scripted shadow attacks on the bystander (melee, ki, and ki with no causing entity) were blocked; the bystander took
    0 damage.
  - The shadow made no attack on the bystander on its own.

## C: the starter kit fires once per account

See `docs/lm489-notes/starter-kit.md`.

The brief's report and decompile folder (`~/workspace/.scratch/slot-switch-inventory-wipe/`) weren't on this machine.
The ordering was read with `javap` from the live jars instead:
- DMZ Ultra, whose sha matches live.
- CustomStartingGear 2.0.3 and Capsule 8.0.105, fetched from live read-only.

What they show:
- Ultra's only login listener is `SlotService.login` at HIGHEST. It reconciles the index and applies no slot record.
- Ultra applies a slot only in a switch, in place.
- CSG and Capsule both grant at LOWEST.

So LM stamps at LOW.

## Deviations and findings

- **Passive TP (A):** DMZ pays passive TP every 100 ticks. Inside a practice, 4.8.8's TP-event zeroing blocks it; the TP
  read on the bout's last live tick was unchanged. The 4 TP the first run saw were paid in the ticks after the bout had
  ended. The probe now reads TP on the bout's last live tick.
- **Rig bystander (B):** a Forge fake player never ticks, so its 3-second spawn protection never runs out and every hit on
  it was dropped. The probe clears it (`ServerPlayer.f_8921_`) so the hits go through the real damage path.
- **Rig setup (C):** CSG and Capsule run on the rig only for `v489starter`, with copies of live's configs and starter
  structures (`RIG_SERVER_CONFIG`, new in `run.sh`). DUK 8.5.8 needs FTB Teams, FTB Library and Architectury, and adds
  blocks and items, so all four go on both sides for that run.
- **Logins in the C probe:** they are re-posted `PlayerLoggedInEvent`s on the real Forge bus, so Ultra, LM, CSG and Capsule
  run in their real order. The brand-new-account case is the rig client's real first login.
  - The brief asked for a junk item in a slot-1 file built by hand. The probe gets the same state through Ultra's own
    record API instead: a flagged sibling slot, then the flags stripped live and junk added.
  - The logout heal runs LM's own `SlotRecordCapture.capture`.
- **Older probes updated:**
  - V488Practice ends its counted bouts on the clock. Its short KO is now the shadow's KO on the player.
  - V487Changelog's "newer version" is 99.0.0; 4.8.8 was newer only while the server ran 4.8.7.

## Rig, final jar

| Set | Result | Where |
|---|---|---|
| `v489practice` (with screenshots) | 24 / 0 | `practice/` |
| `v489starter` (CSG, Capsule, DUK) | 8 / 0 | `starter/` |
| `v488` | 77 / 0 | `older-sets/` |
| `v487` | 53 / 0 | `older-sets/` |
| `v486` | 128 / 0 | `older-sets/` |
| `v485` | 98 / 0 | `older-sets/` |
| `v484` | 151 / 0 | `older-sets/` |

Layout of the practice pages (`practice/layout.txt`): no problems and no scrolling at GUI 3 or GUI 4. At GUI 3 every page
is native size; at GUI 4 two pages scale, the smallest to 0.874.
