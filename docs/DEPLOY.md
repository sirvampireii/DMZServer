# Deployment policy

Production is the **Kinetic live** panel server. The old **test server** (`node.everal.net`) is retired — do not deploy there.

## Live production

| Field | Value |
|-------|--------|
| Protocol | SFTP |
| Host | Set in `live-sftp.env` (gitignored) |
| Port | Usually `2022` |

- Build: `bash tools/dmz-adaptive-difficulty/build.sh`. Compile-only inputs it looks for (no Noea jar since 4.7.47; Noea is no longer used): `DMZULTRA_JAR` / `DMZULTRA_SLOTS_JAR` (dmzultra 0.4.x or later with the slots API; the build picks `mods/dmzultra-0.4*.jar` when unset — 0.2.9 is no longer needed since 4.8.15 removed the nemesis gate mixin). None of them is bundled. Version is **`AdaptiveDifficultyMod.VERSION`** (ship line **4.5.x** → `LegacyMechanics-4.5.0.jar`, etc.). The build keeps one `LegacyMechanics-*.jar` in `mods/`. Do not put `LegacyMechanicsGUI-*.jar` in `plugins/`. Deploy scripts pick the highest `sort -V` match, or set **`LM_DEPLOY_VERSION=4.5.0`** to pin.
- **LegacyMechanics live upload (default):** `LM_SKIP_GUI=1 DEPLOY_LIVE_CONFIRM=LIVE bash scripts/deploy-lm-live.sh` — archives **all** existing `LegacyMechanics-*.jar` in live `mods/` to `recycle_bin/` (or deletes if rename fails), then uploads the new Forge jar, and recycles any live `LegacyMechanicsGUI` jar. Uses `scripts/lm-live-sftp-upload.py` (paramiko). Restart when you want new Forge mixin code loaded (`/lm admin reload` only reloads LM config).
  - **LM 4.8.2+: the LM client is mandatory; 4.8.6+: no toggle.** The KaiPath bridge is gone and there is no
    `requireLmClient` switch any more, so a player whose modpack lacks `LegacyMechanics-<version>.jar` is turned
    away at login, and a client on another LM version is disconnected right after login. Always ship the jar to the
    client modpack together with the live upload. A stale `"requireLmClient"` line in live `legacymechanics.json`
    does nothing; remove it when the 4.8.6+ jar lands.
  - **Optional cautious mode:** `LM_STAGE_PENDING=1 DEPLOY_LIVE_CONFIRM=LIVE bash scripts/deploy-lm-live.sh` then after stop `LIVE_SERVER_STOPPED=STOPPED bash scripts/activate-lm-staged-jar.sh`.
  - **Cleanup duplicates on live:** `DEPLOY_LIVE_CONFIRM=LIVE bash scripts/cleanup-lm-live.sh` (moves extra LM/melee jars + `.pending` to `recycle_bin/`; default keeps `4.5.49` + melee `2.12.21`).
  - **Refresh local consolidated base after deploy:** `bash scripts/pull-lm-base-jar.sh` or `bash scripts/refresh-lm-consolidated-base.sh`.
- Cap JSON (no jar): `DEPLOY_LIVE_CONFIRM=LIVE bash scripts/deploy-lm-cap-config.sh` (`LevelingRevamp.json` 100k/150k + remove KubeJS cap shims).
- **Melee fix (Noea grab off, etc.):** `DEPLOY_LIVE_CONFIRM=LIVE bash scripts/deploy-melee-fix-live.sh` — uploads newest `mods/dmz_mohist_melee_fix-*.jar` and recycles older names in `mods/`.
- **KaiPath (official jar only):** `DEPLOY_LIVE_CONFIRM=LIVE bash scripts/deploy-kaipath-live.sh` — uploads newest stock `mods/kaipath-*.jar` (skips `*-lm-ultra`; or pin `KAIPATH_DEPLOY_VERSION=1.3.7`) and recycles older `kaipath*.jar` in live `mods/`. Feature work (field 11 / `textInput`) is owned by the KaiPath mod developer — do not deploy overlay jars for that. Restart after upload.
- **DMZ Ultra (patched, LM 4.7.6+):** live runs `dmzultra-0.4.0-noscale.jar`, not stock `dmzultra-0.4.0.jar`. Build it with `bash tools/dmzultra-noscale/build.sh <stock dmzultra-0.4.0.jar> [out dir]` (checks the stock sha256 and runs `verify.py`; the build is reproducible, sha256 `0cab9f8d919dc6d1671fcc46414c7951c8ab01f962a4d9399d4990646642e9e0`). Upload it to live `mods/`, move the stock jar to `recycle_bin/`, and put the same jar in the **client modpack** (the removed scaling mixin ran on both sides). LM 4.7.6 has no scaling workaround, so the patched jar must be live before or with LM 4.7.6. The boot line confirms it: `DMZ Ultra 0.4.0 (built 2026-10-30 21:07 noscale) is loading.` A new Ultra version needs the patch redone against that jar.
  - **0.5.3 (built and tested, not live):** the same `build.sh` takes the stock CurseForge `dmzultra-0.5.3.jar` (file 9537895, sha256 `0a84d172…f8afa`) and writes `dmzultra-0.5.3-noscale.jar` (reproducible, sha256 `26eee889ffa1b2ac33c54e000d3c249074e509b04b017da933bf582bb505b8a1`). It removes the mixin and forces `OverhaulScale.active()` false like 0.4.0, but keeps `FormsChecks` as shipped: that check runs only in a dev environment, never on a production server, and only writes a log line. With `active()` false, 0.5.3 also turns on its Namek heritage services and Saiyan BattleMemory beside Overhaul; stock 0.5.3 turns them off when Overhaul is installed. 0.5.3 refuses to start when Noea is installed. Upgrading live is a separate decision; it needs the jar in both the server and the client modpack.
  - **LM and the Ultra version (4.7.46+):** LM reads the installed Ultra version at boot and picks the body-parts catalog to match (boot line `DMZ Ultra <v> detected ... body parts catalog <v>`). On 0.4.0 it serves the 0.4.0 catalog (109 shop pieces); after a swap to Ultra 0.5.3 (stock or noscale) it serves the 0.5.3 one (115 pieces, the new races) with no LM jar or config change. An Ultra newer than LM's newest catalog gets a catalog generated from its jar at boot, or the newest shipped one with an ERROR line if that fails. The 6 new `*_buffed` pieces cost `bodyPartShop.defaultUnlockCostCopper` unless `partCosts` names them.
  - **0.5.7 placefix (server only):** `bash tools/dmzultra-placefix/build.sh <stock dmzultra-0.5.7.jar> [out dir]` runs the noscale build of the sha-pinned stock 0.5.7, then adds the place fix and writes `dmzultra-0.5.7-noscale-placefix.jar` (reproducible, sha256 `bde72c4d01bdb01b1104f830faf5014dba864ff6381c9d28ab0aa1ff214ecba1`; `verify.py` checks it against the noscale jar). Karakura Town (and the other Bleach places) stop refusing every spot as "built" over Pam's gardens and fruit trees, DragonMineZ' might trees and Tinkers' slime islands. The mod version stays 0.5.7 and nothing changes on the client, so the modpack keeps its 0.5.7 jar. It replaces the noscale jar in live `mods/` (exactly one `dmzultra-*.jar`), then a full restart. After the restart run `/dmzultra bleach places retry` once: it clears the spots the stock jar refused for good, then `/dmzultra bleach places` shows Karakura's coordinates once it stands. Boot line: `DMZ Ultra 0.5.7 (built ... noscale placefix) is loading.`
  - **0.5.7 podfix (server only, the jar live should run):** `bash tools/dmzultra-podfix/build.sh <stock dmzultra-0.5.7.jar> [out dir]` runs noscale, then placefix, then the pod fix and writes `dmzultra-0.5.7-noscale-placefix-podfix.jar` (reproducible, sha256 `4d67bb8f4c13e9640d49d1eba096b217d772baa79482d4999d68c4b5d75c7612`; `verify.py` checks it against the placefix jar). A voyage to Kanassa, Arlia or another canon world no longer ends "where it began" when the player leaves the pod during the flight or the wait for the ground: the landing takes them anyway. It also lands them on the ground a few seconds after the flight instead of waiting 30 s and dropping them from y 150 with Slow Falling (the landing ticket now loads the chunks the ready check reads). DragonMineZ destinations behave as before. It carries placefix and noscale, so it is the one `dmzultra-*.jar` in live `mods/`; the modpack keeps its 0.5.7 jar. Full restart, then `/dmzultra bleach places retry` once (placefix). Boot line: `DMZ Ultra 0.5.7 (built ... noscale placefix podfix) is loading.`
- Other mods: upload to `mods/` manually; move replaced jars to `recycle_bin/`.
- **Start** the server after any Forge mixin jar change (`LegacyMechanics`, `dmz_mohist_melee_fix`, …).
- Credentials (pick one):
  - **Cursor Cloud (recommended):** In [Environment settings](https://cursor.com/dashboard/cloud-agents/environments) for this repo, add **secrets** (not committed):
    - `LIVE_SFTP_HOST` — e.g. `use-dc-p98-a6-cg.kineticpanel.net`
    - `LIVE_SFTP_PORT` — `2022` (optional; default 2022)
    - `LIVE_SFTP_USER` — Kinetic SFTP username from the panel
    - `LIVE_SFTP_PASS` — same password as the Kinetic panel login
  - On each agent boot, `install` / `start` run `scripts/ensure-live-sftp-env.sh`, which writes gitignored `live-sftp.env` from those variables. Dashboard secrets override an existing `live-sftp.env` when all three of host, user, and pass are set.
  - **Local only:** copy `live-sftp.env.example` → `live-sftp.env` and fill in the password.

## Agent checklist

1. Confirm destination is **live** SFTP — not the retired test host.
2. Never commit passwords (`live-sftp.env` is gitignored). Rotate the panel password if it was pasted in chat.
3. Do not upload to live unless the owner asked for a live deploy in chat.
