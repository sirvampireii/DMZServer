# LM 4.8.9 Part C: the starter kit fires once per account

## The bug

Switching character slots didn't wipe anything. The wipe came at the first real login on a slot whose saved
`PlayerPersisted` lacked the starter-kit flags:

- **CustomStartingGear** (`ModEventHandler.playerLogin`, `PlayerLoggedInEvent` LOWEST) reads
  `getPersistentData().PlayerPersisted.csg:receivedInventory`. When the flag is missing, it clears the whole inventory and
  gives the kit. The live config (`config/brandon3055/CSG/Config.json`) gives one leather wallet and has no wipe
  blacklist, so the clear always runs.
- **Capsule** (`StarterLoot.playerLogin`, LOWEST) does the same with `capsule:receivedStarter`. On live it gives one random
  starter capsule (`starterMode = "random"`, `config/capsule/starters`).
- **DMZ Ultra keeps `PlayerPersisted` per slot.** `ForgeDataPart` saves it into each slot record; only `AccountKeys` keys
  are shared across slots, and neither flag is one. So a slot made after the kit was given has no flags.

## Ordering (from the live jars)

The brief's report and decompile folder weren't on this machine. The ordering below was read with `javap` from the jars
live runs:

- `dmzultra-0.5.7-noscale-placefix-podfix.jar` (sha `4d67bb8f…`, the same as live).
- `CustomStartingGear-1.20-2.0.3.jar` and `Capsule-1.20.1-8.0.105.jar`, fetched from live `mods/` (read-only).

What the jars show:

- **Ultra's only login listener** is `SlotService.login` at HIGHEST. It calls `reconcile`, which checks the index and the
  slot stamp and applies no slot record. So at login, live `PlayerPersisted` is the player file's.
- **Ultra applies a slot only in a switch.** `SwitchEngine.request` runs `ListenerReplay.logout`, then `apply`, then
  `ListenerReplay.login`, all in place. `ListenerReplay` replays only `com.dmzultra.*` listeners, so CSG and Capsule never
  run during a switch. `SwitchEngine.apply`'s only other callers are in `SlotChecks` (Ultra's self-test).
- **CSG and Capsule** both grant at LOWEST.

LM's listener therefore runs at **LOW**: after Ultra's HIGHEST, before the grants. Nothing in between rewrites
`PlayerPersisted`.

## The fix

The listener is `DifficultyEvents.onStarterKitSlots`, which calls `StarterKitSlots.onLogin`:

- It skips fake players and DUK agents (`LmNativeNetwork.isDukAgent`, the 4.8.7 D check). It also does nothing without
  Ultra's slots, or while Ultra stands aside.
- For each flag missing live, it reads the player's other slots (`SlotStore.readIndex` and `readRecord`, at
  `parts.forge_data.PlayerPersisted`). It stamps the flag live when any other slot has it. Each flag is checked on its own.
  No slot is read when both flags are already live.
- With no flagged slot anywhere, nothing is stamped, so a new player still gets the kit once.
- `SlotRecordCapture`'s logout capture saves live `PlayerPersisted` into the active slot, so the slot heals by itself at the
  next logout.

Only these two flags are touched. The Ultra, CSG and Capsule jars and configs are unchanged.

## Rig (`v489starter`)

The rig ran with CSG and Capsule on both sides, with live's configs and starter structures (`RIG_SERVER_CONFIG`). DUK 8.5.8
and its FTB Teams, FTB Library and Architectury were also on both sides, since DUK registers blocks and items.

A login is re-posted as a real `PlayerLoggedInEvent` on the Forge bus, so Ultra, LM, CSG and Capsule all run in their real
order. The probe calls Ultra's slot API by reflection.

Result: 8 / 0. See `docs/lm489-rig/starter/`.
