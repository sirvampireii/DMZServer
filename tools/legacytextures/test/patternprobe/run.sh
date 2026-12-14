#!/usr/bin/env bash
# In-game proof for the 0.3.0 NB armor patterns (test only; opens a game window three times, a few minutes each).
#   bash tools/legacytextures/test/patternprobe/run.sh <game dir> <dragonminez jar> <jei jar> <legacytextures-0.2.9.jar>
# Phase A: Legacy Textures 0.2.9 (the old release) makes world "ltpat" and stores NB armor in the inventory and a chest.
# Phase B: this build reopens it (armor unchanged), crafts blanks, patterns at the Pattern Station, sews at the
#          Kikono Station, reads JEI's station categories and the creative tabs.
# Phase C: this build without DragonMineZ: pattern items exist, no station recipe loads, nothing crashes.
# Run build.sh first. Uses the client launcher from ../clientprobe. Results: <game dir>/ltpat-results-<phase>.txt
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
LT="$(cd "$HERE/../.." && pwd)"
ROOT="$(cd "$LT/../.." && pwd)"
GAME="$1"; DMZ="$2"; JEI="$3"; OLD="$4"
CF="${CF_INSTALL:-$HOME/curseforge/minecraft/Install}"
JAVA="${CF_JAVA:-$(ls "$CF"/runtime/*/windows-x64/*/bin/java.exe | head -1)}"
export PYTHONUTF8=1
win() { if command -v cygpath > /dev/null; then cygpath -w "$1"; else echo "$1"; fi; }
SEP=";"
LTJAR="$(ls "$LT"/build/legacytextures-*.jar | head -1)"
CP="$(win "$LT/build/classes")"
for p in "$CF/libraries/net/minecraftforge/forge/1.20.1-47.4.10/forge-1.20.1-47.4.10-client.jar" \
         "$CF/libraries/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-srg.jar" \
         "$ROOT/libraries/net/minecraftforge/forge/1.20.1-47.4.10/forge-1.20.1-47.4.10-universal.jar" \
         "$ROOT/libraries/net/minecraftforge/fmlcore/1.20.1-47.4.10/fmlcore-1.20.1-47.4.10.jar" \
         "$ROOT/libraries/net/minecraftforge/fmlloader/1.20.1-47.4.10/fmlloader-1.20.1-47.4.10.jar" \
         "$ROOT/libraries/net/minecraftforge/javafmllanguage/1.20.1-47.4.10/javafmllanguage-1.20.1-47.4.10.jar" \
         "$ROOT/libraries/net/minecraftforge/eventbus/6.0.5/eventbus-6.0.5.jar" \
         "$ROOT/libraries/net/minecraftforge/forgespi/7.0.1/forgespi-7.0.1.jar" \
         "$ROOT/libraries/com/mojang/authlib/4.0.43/authlib-4.0.43.jar" \
         "$ROOT/libraries/com/mojang/brigadier/1.1.8/brigadier-1.1.8.jar" \
         "$ROOT/libraries/com/google/guava/guava/31.1-jre/guava-31.1-jre.jar" \
         "$(ls "$ROOT"/libraries/com/mojang/datafixerupper/*/*.jar | head -1)" \
         "$(ls "$ROOT"/libraries/it/unimi/dsi/fastutil/*/*.jar | head -1)" \
         "$ROOT/libraries/org/slf4j/slf4j-api/2.0.1/slf4j-api-2.0.1.jar" \
         "$ROOT/libraries/org/apache/maven/maven-artifact/3.8.5/maven-artifact-3.8.5.jar" \
         "$JEI" "$DMZ"; do
  CP="$CP$SEP$(win "$p")"
done
PB="$GAME/.patprobe-build"
rm -rf "$PB"; mkdir -p "$PB/classes/META-INF"
javac --release 17 -encoding UTF-8 -proc:none -nowarn -cp "$CP" -d "$(win "$PB/classes")" \
  "$(win "$HERE/src/com/dbzlegacy/ltpatprobe/LtPatternProbe.java")" "$(win "$HERE/src/com/dbzlegacy/ltpatprobe/LtPatternJei.java")"
cp "$HERE/mods.toml" "$PB/classes/META-INF/mods.toml"
cp "$LT/src/main/resources/pack.mcmeta" "$PB/classes/pack.mcmeta"
(cd "$PB/classes" && jar --create --file "$(win "$PB/ltpatprobe.jar")" .)

run_phase() {  # <phase> <legacytextures jar> <with dmz: 1/0>
  local phase="$1" ltjar="$2" dmz="$3"
  if [[ -n "${LTPAT_ONLY:-}" && "$LTPAT_ONLY" != *"$phase"* ]]; then echo ">> phase $phase skipped (LTPAT_ONLY=$LTPAT_ONLY)"; return 0; fi
  mkdir -p "$GAME/mods"
  rm -f "$GAME"/mods/*.jar "$GAME/ltpat-results.txt"
  cp "$ltjar" "$PB/ltpatprobe.jar" "$JEI" "$GAME/mods/"
  cp "$ROOT"/mods/geckolib-forge-1.20.1-4.8.4.jar "$ROOT"/mods/curios-forge-5.14.1+1.20.1.jar "$GAME/mods/"
  if [[ "$dmz" == 1 ]]; then
    cp "$DMZ" "$GAME/mods/"
    cp "$(ls "$ROOT"/mods/TerraBlender-forge-1.20.1-*.jar | head -1)" "$GAME/mods/"
  fi
  echo ">> phase $phase: $(basename "$ltjar")$([[ "$dmz" == 1 ]] && echo ' + DragonMineZ' || echo ', no DragonMineZ')"
  set +e
  python3 "$LT/test/clientprobe/launch_client.py" "$(win "$CF")" "$(win "$JAVA")" "$(win "$GAME")" "-Dltpat.phase=$phase" ${LTPAT_JVM:-}
  set -e
  cp "$GAME/logs/latest.log" "$GAME/latest-$phase.log" 2>/dev/null || true
  if [[ ! -f "$GAME/ltpat-results.txt" ]]; then echo "phase $phase: no results (see $GAME/logs/latest.log)"; return 1; fi
  mv "$GAME/ltpat-results.txt" "$GAME/ltpat-results-$phase.txt"
  cat "$GAME/ltpat-results-$phase.txt"
  grep -q "^PROBE OK" "$GAME/ltpat-results-$phase.txt"
}

[[ -n "${LTPAT_ONLY:-}" ]] || rm -rf "$GAME/saves/ltpat" "$GAME/saves/ltpatc" "$GAME/ltpat-phaseA.txt"
# A fresh game dir opens the accessibility onboarding screen instead of the title screen; skip it.
[[ -f "$GAME/options.txt" ]] || printf 'onboardAccessibility:false\npauseOnLostFocus:false\n' > "$GAME/options.txt"
run_phase A "$OLD" 1
run_phase B "$LTJAR" 1
run_phase C "$LTJAR" 0
bad="$(grep -c "Parsing error loading recipe nbarmors:" "$GAME/latest-C.log" 2>/dev/null || true)"; bad="${bad:-0}"
echo "phase C log: $bad recipe parse errors for nbarmors (want 0: the mod_loaded condition skips them quietly)"
[[ "$bad" == 0 ]]

# Phases D and E: a local dedicated server on this build. A 0.2.9 client must be refused, a 0.3.0 client must get in.
SRV="${LTPAT_SERVER_DIR:-$GAME/../ltpat-server}"
FORGE_LIBS="${FORGE_SERVER_LIBS:?set FORGE_SERVER_LIBS to a prepared Forge 1.20.1-47.4.10 server libraries/ dir}"
mkdir -p "$SRV/mods"
[[ -d "$SRV/libraries" ]] || cp -r "$FORGE_LIBS" "$SRV/libraries"
rm -rf "$SRV/world" "$SRV"/mods/*.jar
echo "eula=true" > "$SRV/eula.txt"
printf 'online-mode=false\nserver-port=25599\nlevel-type=minecraft\\:flat\nspawn-protection=0\nmotd=ltpat\n' > "$SRV/server.properties"
cp "$LTJAR" "$DMZ" "$ROOT"/mods/geckolib-forge-1.20.1-4.8.4.jar "$ROOT"/mods/curios-forge-5.14.1+1.20.1.jar \
   "$(ls "$ROOT"/mods/TerraBlender-forge-1.20.1-*.jar | head -1)" "$SRV/mods/"
CMD="$SRV/console.in"; : > "$CMD"
( cd "$SRV" && tail -f "$CMD" | "$JAVA" -Xmx3G @libraries/net/minecraftforge/forge/1.20.1-47.4.10/win_args.txt nogui > "$SRV/server.log" 2>&1 ) &
for i in $(seq 1 300); do grep -q "Done (" "$SRV/server.log" 2>/dev/null && break; sleep 1; done
grep -q "Done (" "$SRV/server.log" || { echo "server did not start (see $SRV/server.log)"; echo stop >> "$CMD"; exit 1; }
set +e
LAUNCH_JOIN=localhost:25599 run_phase D "$OLD" 1; d=$?
LAUNCH_JOIN=localhost:25599 run_phase E "$LTJAR" 1; e=$?
set -e
echo stop >> "$CMD"; sleep 15
pkill -f "tail -f $CMD" 2>/dev/null || true
[[ $d == 0 && $e == 0 ]]
echo "PATTERN PROBE OK"
