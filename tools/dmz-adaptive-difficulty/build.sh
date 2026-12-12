#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
SRG="$ROOT/libraries/net/minecraft/server/1.20.1-20230612.114412/server-1.20.1-20230612.114412-srg.jar"
FORGE_U="$ROOT/libraries/net/minecraftforge/forge/1.20.1-47.4.10/forge-1.20.1-47.4.10-universal.jar"
FORGE_S="$ROOT/libraries/net/minecraftforge/forge/1.20.1-47.4.10/forge-1.20.1-47.4.10-server.jar"
# Releases compile against the godki-patched DragonMineZ 2.2.1.2; the old 2.2 jar is only a fallback.
DMZ_DEFAULT="$ROOT/tools/dmz-godki-patch/out/dragonminez-2.2.1.2.jar"
[[ -f "$DMZ_DEFAULT" ]] || DMZ_DEFAULT="$ROOT/mods/dragonminez-2.2.jar"
DMZ="${DMZ_JAR:-$DMZ_DEFAULT}"
GSON="$ROOT/libraries/com/google/code/gson/gson/2.10.1/gson-2.10.1.jar"
LIGHTMANS="$ROOT/libraries/lightmanscurrency-1.20.1-2.3.0.5.jar"
if [[ ! -f "$LIGHTMANS" ]]; then
  LIGHTMANS="$ROOT/mods/lightmanscurrency-1.20.1-2.3.0.5.jar"
fi
FTB="$ROOT/libraries/ftb-teams-forge-2001.3.1.jar"
FTB_CHUNKS="$ROOT/libraries/ftb-chunks-forge-2001.3.8.jar"
FTB_LIBRARY="$ROOT/libraries/ftb-library-forge-2001.2.13.jar"
ARCHITECTURY="$ROOT/libraries/architectury-9.2.14-forge.jar"
REVAMP="${DMZREVAMP_JAR:-$ROOT/libraries/dmzrevamp-2.2.4.jar}"
CNPC="$ROOT/mods/CustomNPCs-1.20.1-GBPort-Unofficial-1.20.1.20260227.jar"
if [[ ! -f "$FTB" ]]; then
  echo "Downloading FTB Teams for compile..."
  curl -fsSL -o "$FTB" \
    "https://maven.ftb.dev/releases/dev/ftb/mods/ftb-teams-forge/2001.3.1/ftb-teams-forge-2001.3.1.jar"
fi
for dep in "$FTB_CHUNKS" "$FTB_LIBRARY" "$ARCHITECTURY" "$REVAMP" "$CNPC" "$DMZ"; do
  if [[ ! -f "$dep" ]]; then
    echo "Missing $dep — copy from live mods/ or libraries/" >&2
    exit 1
  fi
done
# Preflight (4.7.72 tooling): the LM client step needs the Forge client install; say so before compiling anything.
PRE_LIBS="${CLIENT_LIBS:-$HOME/curseforge/minecraft/Install/libraries}"
for f in "$PRE_LIBS/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-srg.jar" \
    "$PRE_LIBS/org/lwjgl/lwjgl/3.3.1/lwjgl-3.3.1.jar" "$PRE_LIBS/org/lwjgl/lwjgl-glfw/3.3.1/lwjgl-glfw-3.3.1.jar"; do
  if [[ ! -f "$f" ]]; then
    echo "Missing $f - install the Forge 1.20.1-47.4.10 client (CurseForge) or set CLIENT_LIBS" >&2
    exit 1
  fi
done
NAME="LegacyMechanics"
HERE="$(cd "$(dirname "$0")" && pwd)"
SRC="$HERE/src/main/java"
MOD_JAVA="$SRC/com/dbzlegacy/adaptivedifficulty/AdaptiveDifficultyMod.java"
VERSION="$(grep -oP 'public static final String VERSION = "\K[0-9.]+(?=")' "$MOD_JAVA")"
if [[ -z "$VERSION" ]]; then
  echo "Could not read VERSION from $MOD_JAVA" >&2
  exit 1
fi
RES="$HERE/src/main/resources"
OUT="$HERE/build/classes"
CONSOLIDATED_BASE="$HERE/base/LegacyMechanics-4.5.49-consolidated.jar"
LEGACY_BASE="$HERE/base/LegacyMechanics-4.5.23-direct-dmz-resource-max.jar"
BASE_JAR="${LM_BASE_JAR:-$CONSOLIDATED_BASE}"
if [[ ! -f "$BASE_JAR" && -f "$LEGACY_BASE" ]]; then
  BASE_JAR="$LEGACY_BASE"
fi
# Overlay CNPC/GUI patches onto consolidated base; ship as LegacyMechanics-${VERSION}.jar
if [[ -f "$BASE_JAR" ]]; then
  JAR="$ROOT/mods/${NAME}-${VERSION}.jar"
else
  JAR="$ROOT/mods/${NAME}-${VERSION}.jar"
fi

# Replace this version's jar. Older LegacyMechanics jars are removed after a successful build.
rm -f "$JAR" \
      "$ROOT"/mods/AdaptiveDifficulty-"${VERSION}".jar \
      "$ROOT"/mods/dmz_adaptive_difficulty-"${VERSION}".jar

NETTY_V="4.1.82.Final"
NETTY="$ROOT/libraries/io/netty/netty-common/$NETTY_V/netty-common-$NETTY_V.jar:\
$ROOT/libraries/io/netty/netty-buffer/$NETTY_V/netty-buffer-$NETTY_V.jar:\
$ROOT/libraries/io/netty/netty-transport/$NETTY_V/netty-transport-$NETTY_V.jar:\
$ROOT/libraries/io/netty/netty-handler/$NETTY_V/netty-handler-$NETTY_V.jar:\
$ROOT/libraries/io/netty/netty-codec/$NETTY_V/netty-codec-$NETTY_V.jar:\
$ROOT/libraries/io/netty/netty-resolver/$NETTY_V/netty-resolver-$NETTY_V.jar"
CP="$SRG:$FORGE_S:$FORGE_U:$GSON:$LIGHTMANS:$FTB:$FTB_CHUNKS:$FTB_LIBRARY:$ARCHITECTURY:$REVAMP:\
$ROOT/libraries/net/minecraftforge/fmlcore/1.20.1-47.4.10/fmlcore-1.20.1-47.4.10.jar:\
$ROOT/libraries/net/minecraftforge/fmlloader/1.20.1-47.4.10/fmlloader-1.20.1-47.4.10.jar:\
$ROOT/libraries/net/minecraftforge/forgespi/7.0.1/forgespi-7.0.1.jar:\
$ROOT/libraries/net/minecraftforge/javafmllanguage/1.20.1-47.4.10/javafmllanguage-1.20.1-47.4.10.jar:\
$ROOT/libraries/net/minecraftforge/eventbus/6.0.5/eventbus-6.0.5.jar:\
$ROOT/libraries/org/ow2/asm/asm-tree/9.6/asm-tree-9.6.jar:\
$ROOT/libraries/org/ow2/asm/asm/9.6/asm-9.6.jar:\
$ROOT/libraries/org/spongepowered/mixin/0.8.5/mixin-0.8.5.jar:\
$ROOT/libraries/org/apache/logging/log4j/log4j-api/2.19.0/log4j-api-2.19.0.jar:\
$ROOT/libraries/com/mojang/authlib/4.0.43/authlib-4.0.43.jar:\
$ROOT/libraries/com/mojang/brigadier/1.1.8/brigadier-1.1.8.jar:\
$ROOT/libraries/com/google/guava/guava/31.1-jre/guava-31.1-jre.jar:\
$ROOT/libraries/org/slf4j/slf4j-api/2.0.1/slf4j-api-2.0.1.jar:\
$NETTY:\
$CNPC:\
$DMZ"

# Noea is no longer used (4.7.47): DMZ Ultra replaced it, and nothing compiles against it.
MELEE="$(ls -1 "$ROOT"/mods/dmz_mohist_melee_fix-*.jar 2>/dev/null | sort -V | tail -1 || true)"
if [[ -z "${MELEE:-}" || ! -f "$MELEE" ]]; then
  echo "Missing dmz_mohist_melee_fix jar for the reset wipe mixin." >&2
  exit 1
fi
echo "Using melee jar for compile: $MELEE"
# dmzultra jar - the nemesis gate mixin targets com.dmzultra.journal.Rival by name.
DMZULTRA="${DMZULTRA_JAR:-}"
if [[ -z "$DMZULTRA" ]]; then
  for candidate in /tmp/dmzultra-*.jar "$ROOT"/mods/dmzultra-*.jar; do
    if [[ -f "$candidate" ]]; then
      DMZULTRA="$candidate"
      break
    fi
  done
fi
if [[ ! -f "$DMZULTRA" ]]; then
  echo "Missing dmzultra jar for the nemesis gate mixin compile (set DMZULTRA_JAR)." >&2
  exit 1
fi
echo "Using dmzultra jar for compile: $DMZULTRA"
# dmzultra 0.4.x removed com.dmzultra.journal.Rival, which the nemesis gate mixin compiles against.
if ! unzip -l "$DMZULTRA" 2>/dev/null | grep -c 'com/dmzultra/journal/Rival.class' > /dev/null; then
  echo "ERROR: $DMZULTRA has no com.dmzultra.journal.Rival (dmzultra 0.4.x removed it)." >&2
  echo "  The nemesis gate mixin compiles against dmzultra 0.2.9. Provide both jars:" >&2
  echo "    DMZULTRA_JAR=<dmzultra-0.2.9.jar>  DMZULTRA_SLOTS_JAR=<dmzultra-0.4.x.jar>" >&2
  exit 1
fi
# dmzultra 0.4.x jar - per-character prestige (PrestigeCharacterUltra) uses its slots API.
# Compile input only; LM runs with or without dmzultra. Same jar as DMZULTRA_JAR when that is 0.4.x.
DMZULTRA_SLOTS="${DMZULTRA_SLOTS_JAR:-$DMZULTRA}"
if ! unzip -l "$DMZULTRA_SLOTS" 2>/dev/null | grep -c 'com/dmzultra/slots/api/CharacterEvent\$Born.class' > /dev/null; then
  echo "Missing dmzultra 0.4.x jar with the slots API (set DMZULTRA_SLOTS_JAR)." >&2
  exit 1
fi
echo "Using dmzultra slots jar for compile: $DMZULTRA_SLOTS"
CP="$CP:$MELEE:$DMZULTRA:$DMZULTRA_SLOTS"

echo "Cleaning compile output before packaging"
rm -rf "$OUT"
mkdir -p "$OUT"

# 4.7.58: the client renderer package compiles in its own pass below, against the client jars.
CLIENT_PKG="com/dbzlegacy/adaptivedifficulty/client"
mapfile -t SOURCES < <(find "$SRC" -name '*.java' -not -path "*/$CLIENT_PKG/*" | sort)
# Argfile keeps Windows argv under the 32K limit; javac supports @file everywhere.
# MSYS does not path-convert @file contents, so map /c/... -> c:/... on Windows.
SOURCES_LIST="$HERE/build/lm-sources.list"
mkdir -p "$HERE/build"
if [[ -n "${WINDIR:-}" ]]; then
  printf '%s\n' "${SOURCES[@]}" | sed -E 's|^/([A-Za-z])/|\1:/|' > "$SOURCES_LIST"
else
  printf '%s\n' "${SOURCES[@]}" > "$SOURCES_LIST"
fi
javac --release 17 -encoding UTF-8 -proc:none -cp "$CP" -d "$OUT" "@$SOURCES_LIST"
# Every mixin target, overload, callback type, handler signature, and @At must match the
# DragonMineZ jar on CP (javac never reads mixin target strings). The two optional-mod mixins
# are plugin-gated on their mod being present, so their target class may be absent here.
python3 "$ROOT/scripts/audit_mixin_targets.py" --src "$SRC" --cp "$CP" --gate-plugin "$SRC/com/dbzlegacy/adaptivedifficulty/mixin/LegacyMechanicsMixinPlugin.java"   --optional-mixins VipersCallUnendingVenomMixin,LivingWorldMeditationMasteryMixin   "$RES/legacymechanics.mixins.json"

# Break ldc #0xC2 / operand-C2 + goto(A7) false positives in ultra callers so a
# raw C2 A7 (§) scan only hits UltraStyle (which owns the mark in its CP).
ASM_JAR="$ROOT/libraries/org/ow2/asm/asm/9.6/asm-9.6.jar"
PATCH_SRC="$HERE/sim/PatchUltraGotoFalsePositives.java"
PATCH_OUT="$HERE/build/patch-ultra"
if [[ -f "$ASM_JAR" && -f "$PATCH_SRC" ]]; then
  rm -rf "$PATCH_OUT"
  mkdir -p "$PATCH_OUT"
  javac --release 17 -encoding UTF-8 -proc:none -cp "$ASM_JAR" -d "$PATCH_OUT" "$PATCH_SRC"
  java -cp "$PATCH_OUT:$ASM_JAR" PatchUltraGotoFalsePositives "$OUT"
fi

# 4.7.58: LM client renderer (com/dbzlegacy/adaptivedifficulty/client). Compiled after the server
# classes against the Forge 1.20.1-47.4.10 client jars (CurseForge launcher libraries by default,
# CLIENT_LIBS to override), so no server-side class can name a client class: pass 1 would not compile.
CLIENT_LIBS="${CLIENT_LIBS:-$HOME/curseforge/minecraft/Install/libraries}"
CLIENT_SRG="$CLIENT_LIBS/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-srg.jar"
FORGE_C="$CLIENT_LIBS/net/minecraftforge/forge/1.20.1-47.4.10/forge-1.20.1-47.4.10-client.jar"
JOML="$CLIENT_LIBS/org/joml/joml/1.10.5/joml-1.10.5.jar"
DFU="$ROOT/libraries/com/mojang/datafixerupper/6.0.8/datafixerupper-6.0.8.jar"
FASTUTIL="$ROOT/libraries/it/unimi/dsi/fastutil/8.5.9/fastutil-8.5.9.jar"
# 4.7.61: the native preview's race-tail mixin names GeckoLib types (DragonMineZ's bone pass).
GECKOLIB="${GECKOLIB_JAR:-$ROOT/mods/geckolib-forge-1.20.1-4.8.4.jar}"
# 4.7.72: the native HUD's hand cursor and unbound key name GLFW (compile only; Minecraft ships LWJGL 3.3.1).
LWJGL="$CLIENT_LIBS/org/lwjgl/lwjgl/3.3.1/lwjgl-3.3.1.jar"
LWJGL_GLFW="$CLIENT_LIBS/org/lwjgl/lwjgl-glfw/3.3.1/lwjgl-glfw-3.3.1.jar"
for f in "$CLIENT_SRG" "$FORGE_C" "$JOML" "$DFU" "$FASTUTIL" "$GECKOLIB" "$LWJGL" "$LWJGL_GLFW"; do
  if [[ ! -f "$f" ]]; then
    echo "Missing $f - install the Forge 1.20.1-47.4.10 client or set CLIENT_LIBS" >&2
    exit 1
  fi
done
mapfile -t CLIENT_SOURCES < <(find "$SRC/$CLIENT_PKG" -name '*.java' | sort)
if [[ ${#CLIENT_SOURCES[@]} -eq 0 ]]; then
  echo "ERROR: no LM client renderer sources under $SRC/$CLIENT_PKG" >&2
  exit 1
fi
CLIENT_LIST="$HERE/build/lm-client-sources.list"
if [[ -n "${WINDIR:-}" ]]; then
  printf '%s\n' "${CLIENT_SOURCES[@]}" | sed -E 's|^/([A-Za-z])/|\1:/|' > "$CLIENT_LIST"
else
  printf '%s\n' "${CLIENT_SOURCES[@]}" > "$CLIENT_LIST"
fi
javac --release 17 -encoding UTF-8 -proc:none -cp "$FORGE_C:$CLIENT_SRG:$JOML:$DFU:$FASTUTIL:$GECKOLIB:$LWJGL:$LWJGL_GLFW:$OUT:$CP" -d "$OUT" "@$CLIENT_LIST"
echo "Compiled ${#CLIENT_SOURCES[@]} LM client renderer sources"

# For every class this compile actually overlaid, drop base-jar inner classes the
# new bytecode does not emit, and copy the inner classes it does emit.
sync_overlaid_inners() {
  local out_dir="$1" merge_dir="$2"
  local src rel dest base dest_dir src_dir stale name inner
  while IFS= read -r -d '' src; do
    rel="${src#"$out_dir"/}"
    dest="$merge_dir/$rel"
    [[ -f "$dest" ]] || continue
    cmp -s "$src" "$dest" || continue
    base="$(basename "$rel" .class)"
    [[ "$base" == *\$* ]] && continue
    dest_dir="$(dirname "$dest")"
    src_dir="$(dirname "$src")"
    shopt -s nullglob
    for stale in "$dest_dir/${base}\$"*.class; do
      name="$(basename "$stale")"
      if [[ ! -f "$src_dir/$name" ]]; then
        rm -f "$stale"
      fi
    done
    for inner in "$src_dir/${base}\$"*.class; do
      cp "$inner" "$dest_dir/"
    done
    shopt -u nullglob
  done < <(find "$out_dir" -name '*.class' -print0)
}

merge_onto_base_jar() {
  local base="$1" dest="$2"
  local tmp merge
  tmp="$(mktemp -d)"
  merge="$(mktemp -d)"
  unzip -q "$base" -d "$merge"
  # CNPC GUI package retired — strip any stale classes from the base jar.
  local rel
  rm -rf "$merge/com/dbzlegacy/adaptivedifficulty/gui/cnpc"
  # Ultra menu builders (4.8.2: drawn by the LM client on legacymechanics:native_ui; the KaiPath bridge is gone).
  if [[ -d "$OUT/com/dbzlegacy/adaptivedifficulty/gui/ultra" ]]; then
    rm -rf "$merge/com/dbzlegacy/adaptivedifficulty/gui/ultra"
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/gui/ultra"
    cp -a "$OUT/com/dbzlegacy/adaptivedifficulty/gui/ultra/." "$merge/com/dbzlegacy/adaptivedifficulty/gui/ultra/"
  fi
  if [[ -d "$OUT/com/dbzlegacy/adaptivedifficulty/net/gui" ]]; then
    rm -rf "$merge/com/dbzlegacy/adaptivedifficulty/net/gui"
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/net/gui"
    cp -a "$OUT/com/dbzlegacy/adaptivedifficulty/net/gui/." "$merge/com/dbzlegacy/adaptivedifficulty/net/gui/"
  fi
  for class in GuiBackend DifficultyMenu RivalMenu SparMenu PrestigeMenu CharacterServicesMenu \
      ProgressionMenu MechanicsMenu SkillsMenu ForgeInspectGui CnpcStaffTestGui CnpcGuiOpener \
      GuiNotice CharacterServicesGuiApi; do
    if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/gui/${class}.class" ]]; then
      mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/gui"
      cp "$OUT/com/dbzlegacy/adaptivedifficulty/gui/${class}.class" \
        "$merge/com/dbzlegacy/adaptivedifficulty/gui/${class}.class"
      cp "$OUT/com/dbzlegacy/adaptivedifficulty/gui/${class}\$"*.class \
        "$merge/com/dbzlegacy/adaptivedifficulty/gui/" 2>/dev/null || true
    fi
  done
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/gui/RivalGuiApi.class" ]]; then
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/gui/RivalGuiApi.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/gui/RivalGuiApi.class"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/rival/RivalSystem.class" ]]; then
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/rival/RivalSystem.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/rival/RivalSystem.class"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/rival/RivalFusion.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/rival"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/rival/RivalFusion.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/rival/RivalFusion.class"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/gui/RivalGuiApi.class" ]]; then
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/gui/RivalGuiApi.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/gui/RivalGuiApi.class"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/rival/RivalChallengeManager.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/rival"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/rival/RivalChallengeManager.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/rival/RivalChallengeManager.class"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/rival/RivalStore.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/rival"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/rival/RivalStore.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/rival/RivalStore.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/rival/RivalStore\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/rival/" 2>/dev/null || true
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/rival/NemesisSpawnMode.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/rival"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/rival/NemesisSpawnMode.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/rival/NemesisSpawnMode.class"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/gui/SparGuiApi.class" ]]; then
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/gui/SparGuiApi.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/gui/SparGuiApi.class"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/sparring/DojoRankings.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/sparring"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/sparring/DojoRankings.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/sparring/DojoRankings.class"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/sparring/SparringSystem.class" ]]; then
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/sparring/SparringSystem.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/sparring/SparringSystem.class"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/gui/ProgressionGuiApi.class" ]]; then
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/gui/ProgressionGuiApi.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/gui/ProgressionGuiApi.class"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeSystem.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/progression/shop"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeSystem.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeSystem.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeSystem\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/shop/" 2>/dev/null || true
  fi
  # Role-warn helper used by PrestigeSystem.replyConfirm + UltraPrestigeScreens — must ship
  # from src or the first prestige confirm throws NoClassDefFoundError.
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeUniverseRoleWarn.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/progression/shop"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeUniverseRoleWarn.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeUniverseRoleWarn.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeUniverseRoleWarn\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/shop/" 2>/dev/null || true
  fi
  # God Ki Enhancement prestige store — buy flow, login top-up, form gates.
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/progression/shop/GodKiEnhancementShop.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/progression/shop"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/shop/GodKiEnhancementShop.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/shop/GodKiEnhancementShop.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/shop/GodKiEnhancementShop\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/shop/" 2>/dev/null || true
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigePointsSystem.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/progression/shop"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigePointsSystem.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigePointsSystem.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigePointsSystem\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/shop/" 2>/dev/null || true
  fi
  # Hub/chat fallback + /lm open|page — must ship from src (base jar may still reference /lmdo).
  for class in DifficultyChatMenu GuiClickConfirm DifficultyTeamGuiApi CnpcStaffTestGui; do
    if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/gui/${class}.class" ]]; then
      cp "$OUT/com/dbzlegacy/adaptivedifficulty/gui/${class}.class" \
        "$merge/com/dbzlegacy/adaptivedifficulty/gui/${class}.class"
      # Inner classes (GuiClickConfirm$Pending) are separate files. Copying only the
      # outer class throws NoClassDefFoundError the first time a confirm click runs.
      cp "$OUT/com/dbzlegacy/adaptivedifficulty/gui/${class}\$"*.class \
        "$merge/com/dbzlegacy/adaptivedifficulty/gui/" 2>/dev/null || true
    fi
  done
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/command/MechanicsCommands.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/command"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/command/MechanicsCommands.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/command/MechanicsCommands.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/command/MechanicsCommands\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/command/" 2>/dev/null || true
  fi
  for class in LmCommandSuggestions LmCommandFeedback LmStaffHelp LmCommandHelp LmCommandMessages CommandAccess LmAdminArgCoalesce MohistCommandBridge PrestigeAdminCommandTree DifficultyCommands RivalCommands SparCommands ProgressionCommands CharacterCommands MechanicsCommands FusionCooldownReset CommandTreeArgumentGuard; do
    if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/command/${class}.class" ]]; then
      mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/command"
      cp "$OUT/com/dbzlegacy/adaptivedifficulty/command/${class}.class" \
        "$merge/com/dbzlegacy/adaptivedifficulty/command/${class}.class"
      cp "$OUT/com/dbzlegacy/adaptivedifficulty/command/${class}\$"*.class \
        "$merge/com/dbzlegacy/adaptivedifficulty/command/" 2>/dev/null || true
    fi
  done
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/data/PlayerDataClear.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/data"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/data/PlayerDataClear.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/data/PlayerDataClear.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/data/PlayerDataClear\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/data/" 2>/dev/null || true
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/character/CharacterServicesStore.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/character"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/character/CharacterServicesStore.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/character/CharacterServicesStore.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/character/CharacterServicesStore\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/character/" 2>/dev/null || true
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/character/CharacterServicesSystem.class" ]]; then
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/character/CharacterServicesSystem.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/character/CharacterServicesSystem.class"
  fi
  for class in SagaResetConfig SagaResetService; do
    if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/quest/${class}.class" ]]; then
      mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/quest"
      cp "$OUT/com/dbzlegacy/adaptivedifficulty/quest/${class}.class" \
        "$merge/com/dbzlegacy/adaptivedifficulty/quest/${class}.class"
      cp "$OUT/com/dbzlegacy/adaptivedifficulty/quest/${class}\$"*.class \
        "$merge/com/dbzlegacy/adaptivedifficulty/quest/" 2>/dev/null || true
    fi
  done
  for class in CharacterServicesAccess CharacterServicesPermissionBootstrap DmzFightingClassStatsSync \
      DmzClassCommandApply RaceChangeCreationFlow       CosmeticHeadBoneService CosmeticHeadBoneCatalog \
      RaceHeadBoneSync HeadPartPieces CharacterServicesConfig RacialBonusWipeHelper \
      RaceChangeSkillPreserve RacialStrikeWipe RacialStrikeRules; do
    if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/character/${class}.class" ]]; then
      mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/character"
      cp "$OUT/com/dbzlegacy/adaptivedifficulty/character/${class}.class" \
        "$merge/com/dbzlegacy/adaptivedifficulty/character/${class}.class"
      cp "$OUT/com/dbzlegacy/adaptivedifficulty/character/${class}\$"*.class \
        "$merge/com/dbzlegacy/adaptivedifficulty/character/" 2>/dev/null || true
    fi
  done
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/gui/CharacterServicesGuiApi.class" ]]; then
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/gui/CharacterServicesGuiApi.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/gui/CharacterServicesGuiApi.class"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/event/DifficultyEvents.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/event"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/event/DifficultyEvents.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/event/DifficultyEvents.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/event/DifficultyEvents\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/event/" 2>/dev/null || true
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/event/DragonBallRadarPickup.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/event"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/event/DragonBallRadarPickup.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/event/DragonBallRadarPickup.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/event/DragonBallRadarPickup\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/event/" 2>/dev/null || true
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/event/FallDamageDiag.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/event"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/event/FallDamageDiag.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/event/FallDamageDiag.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/event/FallDamageDiag\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/event/" 2>/dev/null || true
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/util/StaffAccess.class" ]]; then
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/util/StaffAccess.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/util/StaffAccess.class"
  fi
  # Death, sparring hits, and TP awards call TpBossNotify. A base jar without it
  # throws NoClassDefFoundError the first time those paths run.
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/util/TpBossNotify.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/util"
    rm -f "$merge/com/dbzlegacy/adaptivedifficulty/util/TpBossNotify\$"*.class
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/util/TpBossNotify.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/util/TpBossNotify.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/util/TpBossNotify\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/util/" 2>/dev/null || true
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/AdaptiveDifficultyMod.class" ]]; then
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/AdaptiveDifficultyMod.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/AdaptiveDifficultyMod.class"
  fi
  if [[ -d "$OUT/com/dbzlegacy/adaptivedifficulty/kube" ]]; then
    rm -rf "$merge/com/dbzlegacy/adaptivedifficulty/kube"
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/kube"
    cp -a "$OUT/com/dbzlegacy/adaptivedifficulty/kube/." \
      "$merge/com/dbzlegacy/adaptivedifficulty/kube/"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/service/DifficultyActions.class" ]]; then
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/service/DifficultyActions.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/service/DifficultyActions.class"
  fi
  if [[ -d "$OUT/com/dbzlegacy/adaptivedifficulty/progression/end" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/progression/end"
    cp -a "$OUT/com/dbzlegacy/adaptivedifficulty/progression/end/." \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/end/"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/progression/race/AndroidConversion.class" ]]; then
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/race/AndroidConversion.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/race/AndroidConversion.class"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/progression/race/RaceLockConfig.class" ]]; then
    rm -f "$merge/com/dbzlegacy/adaptivedifficulty/progression/race/RaceLockConfig\$"*.class
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/race/RaceLockConfig.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/race/RaceLockConfig.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/race/RaceLockConfig\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/race/" 2>/dev/null || true
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/progression/race/RaceLock.class" ]]; then
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/race/RaceLock.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/race/RaceLock.class"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/progression/ProgressionConfig.class" ]]; then
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/ProgressionConfig.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/ProgressionConfig.class"
  fi
  if [[ -d "$OUT/com/dbzlegacy/adaptivedifficulty/progression/form" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/progression/form"
    cp -a "$OUT/com/dbzlegacy/adaptivedifficulty/progression/form/." \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/form/"
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/progression/ProgressionModuleCatalog.class" ]]; then
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/ProgressionModuleCatalog.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/ProgressionModuleCatalog.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/ProgressionModuleCatalog\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/progression/" 2>/dev/null || true
  fi
  # Ki/stamina: one compiled slice + src mixins so HUD max matches DmzResourcePoolClamp.
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/progression/DmzResourcePoolClamp.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/progression/bridge" \
      "$merge/com/dbzlegacy/adaptivedifficulty/mixin"
    for pool_cls in DmzResourcePoolClamp LmOverhaulPrestigeIntegration ProgressionSystem \
        StaminaRegenGuard StatsDataLoadContext PersonalLevelCapMirror LmOverhaulCapMath \
        LmStatsDataAccess PrestigeResourceRecovery DmzInflatedAttributeReset FusionBonusOwner; do
      if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/progression/${pool_cls}.class" ]]; then
        cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/${pool_cls}.class" \
          "$merge/com/dbzlegacy/adaptivedifficulty/progression/${pool_cls}.class"
        cp "$OUT/com/dbzlegacy/adaptivedifficulty/progression/${pool_cls}\$"*.class \
          "$merge/com/dbzlegacy/adaptivedifficulty/progression/" 2>/dev/null || true
      fi
    done
    if [[ -d "$OUT/com/dbzlegacy/adaptivedifficulty/progression/bridge" ]]; then
      cp -a "$OUT/com/dbzlegacy/adaptivedifficulty/progression/bridge/." \
        "$merge/com/dbzlegacy/adaptivedifficulty/progression/bridge/"
    fi
    for mixin_cls in ResourcesEnergyDrainGuardMixin StatsDataGuardsMixin StatsDataMixin \
        StatsDataQuestTechniqueMixin \
        StatsSyncC2SGenderMixin \
        DmzStatsResetPlayerBlockMixin \
        MeleeStatsResetAbsorptionWipeMixin \
        MeleeStatsResetPlayerBlockMixin \
        DendeResetAbsorptionWipeMixin \
        CreateCharacterAbsorptionWipeMixin \
        FusionBonusReadGateMixin \
        StrikeTechniqueReadGateMixin \
        FusionUnfuseBonusClearMixin \
        FormModeHandlerGodKiGateMixin \
        StackFormModeHandlerGodKiGateMixin \
        BioAndroidDrainTpMixin \
        LegacyMechanicsMixinPlugin; do
      if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/mixin/${mixin_cls}.class" ]]; then
        cp "$OUT/com/dbzlegacy/adaptivedifficulty/mixin/${mixin_cls}.class" \
          "$merge/com/dbzlegacy/adaptivedifficulty/mixin/${mixin_cls}.class"
      fi
    done
    # Noea patch mixins are gone (4.7.47); a base jar may still carry them.
    rm -rf "$merge/com/dbzlegacy/adaptivedifficulty/mixin/noea"
    if [[ -d "$OUT/com/dbzlegacy/adaptivedifficulty/mixin/dmzultra" ]]; then
      mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/mixin/dmzultra"
      cp -a "$OUT/com/dbzlegacy/adaptivedifficulty/mixin/dmzultra/." \
        "$merge/com/dbzlegacy/adaptivedifficulty/mixin/dmzultra/"
    fi
    if [[ -d "$OUT/com/dbzlegacy/adaptivedifficulty/mixin/simplymore" ]]; then
      mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/mixin/simplymore"
      cp -a "$OUT/com/dbzlegacy/adaptivedifficulty/mixin/simplymore/." \
        "$merge/com/dbzlegacy/adaptivedifficulty/mixin/simplymore/"
    fi
    # Ordinary classes cannot live in the mixin package. The server classloader
    # does not resolve them, so the Majin wipe never runs.
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/noea"
    for noea_cls in MajinAbsorptionStore AbsorptionClearLog AbsorptionWipeHelper GodKiWipeHelper; do
      if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/noea/${noea_cls}.class" ]]; then
        cp "$OUT/com/dbzlegacy/adaptivedifficulty/noea/${noea_cls}.class" \
          "$merge/com/dbzlegacy/adaptivedifficulty/noea/${noea_cls}.class"
      fi
    done
    rm -f "$merge/com/dbzlegacy/adaptivedifficulty/mixin/AbsorptionClearLog.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/mixin/noea/MajinAbsorptionStore.class"
    cp "$RES/legacymechanics.mixins.json" "$merge/legacymechanics.mixins.json"
    if [[ -f "$RES/legacymechanics.refmap.json" ]]; then
      cp "$RES/legacymechanics.refmap.json" "$merge/legacymechanics.refmap.json"
    fi
  fi
  # Retired facades. A base jar can still contain these classes after the sources are gone.
  rm -f \
    "$merge/com/dbzlegacy/adaptivedifficulty/gui/BukkitGuiBridge.class" \
    "$merge/com/dbzlegacy/adaptivedifficulty/gui/CmiGuiBridge.class" \
    "$merge/com/dbzlegacy/adaptivedifficulty/progression/skills/SkillProgression.class" \
    "$merge/com/dbzlegacy/adaptivedifficulty/progression/race/RaceProgression.class" \
    "$merge/com/dbzlegacy/adaptivedifficulty/progression/tp/TpProgression.class" \
    "$merge/com/dbzlegacy/adaptivedifficulty/progression/bridge/CnpcBridge.class" \
    "$merge/com/dbzlegacy/adaptivedifficulty/mixin/StatsDataLoadClampMixin.class" \
    "$merge/com/dbzlegacy/adaptivedifficulty/mixin/StatsDataGetPlayerMixin.class" \
    "$merge/com/dbzlegacy/adaptivedifficulty/mixin/StatsDataSecondaryPlayerMixin.class" \
    "$merge/com/dbzlegacy/adaptivedifficulty/mixin/StatsDataRestoreMultiplierClampMixin.class" \
    "$merge/com/dbzlegacy/adaptivedifficulty/mixin/StatsDataResetPrestigeSyncMixin.class" \
    "$merge/com/dbzlegacy/adaptivedifficulty/mixin/ResourcesPoolClampMixin.class" \
    "$merge/com/dbzlegacy/adaptivedifficulty/mixin/ResourcesLoadClampMixin.class" \
    "$merge/com/dbzlegacy/adaptivedifficulty/mixin/DmzStatsResetAbsorptionWipeMixin.class" \
    "$merge/com/dbzlegacy/adaptivedifficulty/mixin/StatsDataHudPoolMaxMixin.class" \
    "$merge/com/dbzlegacy/adaptivedifficulty/mixin/StatsDataOverhaulCombatScaleMixin.class"
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/config/ConfigRegistry.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/config"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/config/ConfigRegistry.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/config/ConfigRegistry.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/config/ConfigRegistry\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/config/" 2>/dev/null || true
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/config/DifficultyConfig.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/config"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/config/DifficultyConfig.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/config/DifficultyConfig.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/config/DifficultyConfig\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/config/" 2>/dev/null || true
  fi
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/config/editor/ConfigEditor.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/config/editor"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/config/editor/ConfigEditor.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/config/editor/ConfigEditor.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/config/editor/ConfigEditor\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/config/editor/" 2>/dev/null || true
  fi
  # ConfigEditor.friendlyDescription / staffLabel call ConfigFieldHelp. Leaving it
  # off the overlay throws NoClassDefFoundError when staff open the config editor.
  if [[ -f "$OUT/com/dbzlegacy/adaptivedifficulty/config/editor/ConfigFieldHelp.class" ]]; then
    mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/config/editor"
    rm -f "$merge/com/dbzlegacy/adaptivedifficulty/config/editor/ConfigFieldHelp\$"*.class
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/config/editor/ConfigFieldHelp.class" \
      "$merge/com/dbzlegacy/adaptivedifficulty/config/editor/ConfigFieldHelp.class"
    cp "$OUT/com/dbzlegacy/adaptivedifficulty/config/editor/ConfigFieldHelp\$"*.class \
      "$merge/com/dbzlegacy/adaptivedifficulty/config/editor/" 2>/dev/null || true
  fi
  # Keep net/gui (Ultra channel). 4.7.58: the LM client renderer ships in the same jar; it is only
  # loaded on a game client (AdaptiveDifficultyMod boots it by name there). Never a stale base copy.
  rm -rf "$merge/com/dbzlegacy/adaptivedifficulty/client"
  mkdir -p "$merge/com/dbzlegacy/adaptivedifficulty/client"
  cp -a "$OUT/com/dbzlegacy/adaptivedifficulty/client/." "$merge/com/dbzlegacy/adaptivedifficulty/client/"
  # Classes copied from this compile must ship their inner classes, and must
  # not keep a stale base-jar inner the new bytecode no longer emits.
  sync_overlaid_inners "$OUT" "$merge"
  cp "$RES/META-INF/mods.toml" "$merge/META-INF/mods.toml"
  # 4.8.2: no KaiPath partner marker (the KaiPath bridge is gone); strip a stale one from the base jar.
  rm -f "$merge/META-INF/kaipath-ultra.txt"
  if [[ -d "$RES/data" ]]; then
    mkdir -p "$merge/data"
    cp -a "$RES/data/." "$merge/data/"
  fi
  # 4.7.68: client assets (the dojo menu pictures, lang) ride in the same jar.
  if [[ -d "$RES/assets" ]]; then
    mkdir -p "$merge/assets"
    cp -a "$RES/assets/." "$merge/assets/"
  fi
  if [[ -f "$RES/character-services.default.json" ]]; then
    cp "$RES/character-services.default.json" "$merge/character-services.default.json"
  fi
  # Versioned body-parts catalogs (4.7.46; BodyPartCatalog picks one by the installed Ultra version),
  # the old single name as an alias of 0.4.0, and the server aliases the boot-time generator applies.
  rm -f "$merge"/dmzultra-form-parts*.json
  cp "$RES"/dmzultra-form-parts-*.json "$merge/"
  cp "$RES/dmzultra-form-parts-0.4.0.json" "$merge/dmzultra-form-parts.json"
  cp "$HERE/sim/form-parts-server-aliases.json" "$merge/dmzultra-form-parts-server-aliases.json"
  if [[ ! -f "$merge/legacymechanics.mixins.json" ]]; then
    cp "$RES/legacymechanics.mixins.json" "$merge/legacymechanics.mixins.json"
  fi
  # 4.7.61: client-only native preview mixins (MANIFEST MixinConfigs names this file).
  cp "$RES/legacymechanics.client.mixins.json" "$merge/legacymechanics.client.mixins.json"
  (cd "$merge" && jar cfm "$dest" META-INF/MANIFEST.MF .)
  if unzip -p "$dest" legacymechanics.mixins.json | grep -Eq '"StatsDataHudPoolMaxMixin"|"StatsDataOverhaulCombatScaleMixin"'; then
    echo "ERROR: shipped mixins.json must not register LM prestige scale mixins" >&2
    exit 1
  fi
  rm -rf "$tmp" "$merge"
}

if [[ -f "$BASE_JAR" ]]; then
  echo "Merging compiled Ultra overlay onto base: $(basename "$BASE_JAR")"
  merge_onto_base_jar "$BASE_JAR" "$JAR"
else
  echo "WARN: Base jar missing ($BASE_JAR) — full compile jar (no live ki/stamina base)" >&2
  # Same extras as the merge path: the old catalog name as the 0.4.0 alias, and the server aliases.
  EXTRA="$HERE/build/res-extra"
  rm -rf "$EXTRA" && mkdir -p "$EXTRA"
  cp "$RES/dmzultra-form-parts-0.4.0.json" "$EXTRA/dmzultra-form-parts.json"
  cp "$HERE/sim/form-parts-server-aliases.json" "$EXTRA/dmzultra-form-parts-server-aliases.json"
  (
    cd "$OUT"
    # Pass the com/ dir itself: recursive, and avoids the Windows 32K argv limit
    # that $(find com -name '*.class') hits (~463 args). Adds dir entries like the base merge path.
    jar cvmf "$RES/META-INF/MANIFEST.MF" "$JAR" com \
      -C "$RES" META-INF/mods.toml \
      -C "$RES" pack.mcmeta \
      -C "$RES" legacymechanics.mixins.json \
      -C "$RES" legacymechanics.client.mixins.json \
      -C "$RES" legacymechanics.refmap.json \
      -C "$RES" data \
      -C "$RES" assets \
      -C "$RES" character-services.default.json \
      -C "$RES" dmzultra-form-parts-0.4.0.json \
      -C "$RES" dmzultra-form-parts-0.5.3.json       -C "$RES" dmzultra-form-parts-0.5.7.json \
      -C "$EXTRA" dmzultra-form-parts.json \
      -C "$EXTRA" dmzultra-form-parts-server-aliases.json
  )
fi

# Ki pool: do NOT overlay reference/ki-pool-2.4.115 .class
# files — mixing 2.4.115 bytecode with a fresh compile causes Java 17 VerifyError during
# StatsData#load (mixins → DmzResourcePoolClamp) and clients see "Invalid player data".

echo "Built $JAR (base: $(basename "$BASE_JAR"))"
# Test-only probes (src/probe/java) never ship: the production jar must not carry a FakePlayer harness.
if jar tf "$JAR" | grep -q 'event/DragonBallProbe'; then
  echo "ERROR: $JAR contains the test-only DragonBallProbe (it belongs in src/probe/java)" >&2
  exit 1
fi
if jar tf "$JAR" | grep -Eq 'progression/(GodFormsGateProbe|ChamberWaveCapProbe|shop/BornFreshStatsProbe|shop/SlotCaptureProbe|HitTakenMasteryProbe)'; then
  echo "ERROR: $JAR contains a test-only 4.7.37+ probe (they belong in src/probe/java)" >&2
  exit 1
fi
if jar tf "$JAR" | grep -Eq 'sparring/DojoRosterProbe'; then
  echo "ERROR: $JAR contains the test-only 4.7.44 DojoRosterProbe (it belongs in src/probe/java)" >&2
  exit 1
fi
if jar tf "$JAR" | grep -Eq 'progression/ChamberKillMasteryProbe'; then
  echo "ERROR: $JAR contains the test-only 4.7.45 ChamberKillMasteryProbe (it belongs in src/probe/java)" >&2
  exit 1
fi
if jar tf "$JAR" | grep -Eq 'StatsDataHudPoolMaxMixin|StatsDataOverhaulCombatScaleMixin'; then
  echo "ERROR: shipped jar still contains unregistered prestige scale mixin classes" >&2
  exit 1
fi
if ! jar tf "$JAR" | grep -q 'kube/LmHotPath.class'; then
  echo "ERROR: kube/LmHotPath.class missing from $JAR" >&2
  exit 1
fi
if ! jar tf "$JAR" | grep -q 'gui/GuiClickConfirm\$Pending.class'; then
  echo "ERROR: GuiClickConfirm\$Pending.class missing from $JAR (confirm clicks crash the server)" >&2
  exit 1
fi
if ! jar tf "$JAR" | grep -q 'net/gui/LmGuiNetwork.class'; then
  echo "ERROR: net/gui/LmGuiNetwork.class missing from $JAR (Ultra GUI channel)" >&2
  exit 1
fi
if ! jar tf "$JAR" | grep -q 'gui/ultra/UltraGui.class'; then
  echo "ERROR: gui/ultra/UltraGui.class missing from $JAR" >&2
  exit 1
fi
if ! jar tf "$JAR" | grep -q 'util/TpBossNotify.class'; then
  echo "ERROR: util/TpBossNotify.class missing from $JAR (death/spar/TP notices crash)" >&2
  exit 1
fi
if ! jar tf "$JAR" | grep -q 'util/TpBossNotify$Held.class'; then
  echo "ERROR: util/TpBossNotify\$Held.class missing from $JAR" >&2
  exit 1
fi
if ! jar tf "$JAR" | grep -q 'config/editor/ConfigFieldHelp.class'; then
  echo "ERROR: config/editor/ConfigFieldHelp.class missing from $JAR (staff config editor crashes)" >&2
  exit 1
fi
if jar tf "$JAR" | grep -q 'META-INF/kaipath-ultra.txt'; then
  echo "ERROR: META-INF/kaipath-ultra.txt in $JAR: 4.8.2 removed the KaiPath bridge, KaiPath must not adopt LM" >&2
  exit 1
fi
# ── Weapon hotpath classes (kube/hotpath): source-compiled, byte-verify baseline ─
# These 9 classes now have COMMITTED source (reconstructed from the audited live bytecode; the
# overlay workflow is RETIRED). build.sh no longer copies bytecode — the classes compile from src/.
# A byte-verify guard ensures every build ships bytecode identical to the committed baseline in
# reference/weapon-hotpath-4.6.229/, so a future refactor can never silently change or drop them.
# Re-baseline after a good live deploy: run once with LM_WEAPON_SEED=1, then commit the baseline.
WEAPON_PKG="com/dbzlegacy/adaptivedifficulty/kube/hotpath"
WEAPON_REF="${LM_WEAPON_REF_DIR:-$HERE/reference/weapon-hotpath-4.6.229}"
WEAPON_CLASSES=(
  "WeaponBonusScale.class"
  "WeaponBonusScale\$Info.class"
  "WeaponBonusScale\$Result.class"
  "WeaponBonusTables.class"
  "WeaponBonusTables\$WeaponDef.class"
  "WeaponRatioConfig.class"
  "WeaponRatioConfig\$Json.class"
  "WeaponRatioConfig\$Snapshot.class"
  "VipersCallBlacklist.class"
)
# Every weapon class must be present in the built jar (a dropped class is silent behavior loss).
for c in "${WEAPON_CLASSES[@]}"; do
  if ! jar tf "$JAR" | grep -qF "$WEAPON_PKG/$c"; then
    echo "ERROR: $WEAPON_PKG/$c missing from $JAR (weapon hotpath source did not compile/package)" >&2
    exit 1
  fi
done
if [[ "${LM_WEAPON_SEED:-0}" == "1" ]]; then
  echo "SEEDING weapon hotpath baseline from $(basename "$JAR") into $(basename "$WEAPON_REF")"
  rm -rf "$WEAPON_REF"
  mkdir -p "$WEAPON_REF"
  for c in "${WEAPON_CLASSES[@]}"; do
    unzip -o -q -d "$WEAPON_REF" "$JAR" "$WEAPON_PKG/$c"
  done
  echo "  seeded $(find "$WEAPON_REF" -name '*.class' | wc -l) classes — commit this baseline"
else
  if [[ ! -d "$WEAPON_REF" ]]; then
    echo "ERROR: weapon hotpath baseline not seeded: $WEAPON_REF" >&2
    echo "  Run one known-good build with LM_WEAPON_SEED=1 to extract the baseline, then commit it." >&2
    exit 1
  fi
  echo "Verifying 9 weapon hotpath classes against baseline $(basename "$WEAPON_REF")"
  for c in "${WEAPON_CLASSES[@]}"; do
    ref="$WEAPON_REF/$WEAPON_PKG/$c"
    if [[ ! -f "$ref" ]]; then
      echo "ERROR: baseline missing $WEAPON_PKG/$c (re-seed with LM_WEAPON_SEED=1)" >&2
      exit 1
    fi
    ref_sum="$(sha256sum "$ref" | awk '{print $1}')"
    jar_sum="$(unzip -p "$JAR" "$WEAPON_PKG/$c" | sha256sum | awk '{print $1}')"
    if [[ "$ref_sum" != "$jar_sum" ]]; then
      echo "ERROR: $WEAPON_PKG/$c in $JAR does not match the committed baseline" >&2
      echo "  baseline=$ref_sum  shipped=$jar_sum" >&2
      echo "  If intended, re-baseline with LM_WEAPON_SEED=1 and commit the new baseline." >&2
      exit 1
    fi
  done
  echo "  all 9 weapon hotpath classes byte-identical to baseline"
fi
# ── Prestige-shop (4.6.228.1) delta classes: byte-verify against reference set ─
# reference/prestige-shop-228.1/ holds the 25 audited .class files (15 new shop classes
# PrestigeCustomShop/PrestigeShopConfig/PrestigeShopHooks + inners, and 10 modified classes) extracted
# from the live 4.6.228.1 jar. Unlike the weapon guard this is a pure ASSERTION (no overlay): once the
# authored 228.1 source is compiled into the jar, all 25 must be byte-identical to the reference.
# Gated on PrestigeShopConfig.java existing in src/ — that class is new in 228.1, so the marker is
# absent until the authored source is integrated; the guard then stays dormant and the current 4.6.228
# build remains green. See reference/README.md for the refresh procedure.
if [[ -f "$SRC/com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeShopConfig.java" ]]; then
  echo ">> Prestige-shop 228.1 source integrated — verifying 25 delta classes against reference set"
  python3 "$HERE/sim/audit_prestige_shop_classes.py" "$JAR"
else
  echo ">> Prestige-shop 228.1 source not yet integrated (no PrestigeShopConfig.java in src/) — 25-class byte-verify dormant (harness armed)"
fi
python3 "$HERE/sim/audit_jar_inner_classes.py" "$JAR"
# 4.7.61: the client preview mixin config ships, lists both mixins, and both classes are in the jar.
for need in legacymechanics.client.mixins.json \
    com/dbzlegacy/adaptivedifficulty/client/mixin/FormPartsPreviewMixin.class \
    com/dbzlegacy/adaptivedifficulty/client/mixin/RaceTailSuppressMixin.class \
    com/dbzlegacy/adaptivedifficulty/client/mixin/GodChamberScreenPopoCapMixin.class; do
  if ! unzip -l "$JAR" "$need" > /dev/null 2>&1; then
    echo "ERROR: $need missing from $JAR" >&2
    exit 1
  fi
done
# Manifest lines wrap at 72 bytes ("...client.mixins." + newline + " json"): unfold before matching.
if ! unzip -p "$JAR" META-INF/MANIFEST.MF | tr -d '\r' | awk '{ if (sub(/^ /, "")) printf "%s", $0; else printf "\n%s", $0 }' \
    | grep -q 'legacymechanics.client.mixins.json'; then
  echo "ERROR: MANIFEST MixinConfigs does not name legacymechanics.client.mixins.json" >&2
  exit 1
fi
echo "PASS client preview mixins packaged (FormPartsPreviewMixin, RaceTailSuppressMixin, GodChamberScreenPopoCapMixin)"
python3 "$ROOT/scripts/audit_jar_manifest.py" "$JAR" "$VERSION"
python3 - "$JAR" << 'PY'
import sys, zipfile
jar = sys.argv[1]
bad = []
# 4.7.58: the LM client renderer ships in this jar, but only its own package may name client
# classes; every other class must load on a dedicated server with no client jar present.
client_pkg = "com/dbzlegacy/adaptivedifficulty/client/"
required = (
    "com/dbzlegacy/adaptivedifficulty/net/gui/LmGuiNetwork.class",
    "com/dbzlegacy/adaptivedifficulty/net/gui/GuiOpenPacket.class",
    "com/dbzlegacy/adaptivedifficulty/net/gui/GuiActionPacket.class",
    "com/dbzlegacy/adaptivedifficulty/net/gui/LmNativeNetwork.class",
    "com/dbzlegacy/adaptivedifficulty/net/gui/LmNativeProtocol.class",
    "com/dbzlegacy/adaptivedifficulty/net/gui/NativeHelloPacket.class",
    "com/dbzlegacy/adaptivedifficulty/net/gui/NativeMenuFit.class",
    "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraGui.class",
    client_pkg + "LmClient.class",
    client_pkg + "NativeMenuScreen.class",
    client_pkg + "NativeModelPreview.class",
    client_pkg + "NativeText.class",
)
with zipfile.ZipFile(jar) as zf:
    names = set(zf.namelist())
    for req in required:
        if req not in names:
            bad.append("MISSING " + req)
    for name in names:
        norm = name.replace("\\", "/")
        if norm.startswith(client_pkg):
            continue
        if not name.endswith(".class") or not norm.startswith("com/dbzlegacy/"):
            continue
        if b"com/dbzlegacy/adaptivedifficulty/client/" in zf.read(name):
            bad.append(name + " (names the client package; boot it by name only)")
            continue
        # 4.7.61: "is DMZUltra's FormParts installed?" is a class-file resource lookup (getResource), never a
        # class load, in LegacyMechanicsMixinPlugin and LmNativeProtocol. Only that exact resource name is exempt.
        presence_only = b"com/dmzultra/client/forms/FormParts.class"
        # net/gui + gui/ultra may reference LmGuiNetwork; that is server-side Ultra.
        if norm.startswith("com/dbzlegacy/adaptivedifficulty/net/gui/") or \
                norm.startswith("com/dbzlegacy/adaptivedifficulty/gui/ultra/"):
            data = zf.read(name).replace(presence_only, b"")
            if (b"com/dmzultra/client" in data or b"com.dmzultra.client" in data
                    or b"net/minecraft/client/" in data or b"LmClientBootstrap" in data):
                bad.append(name)
            continue
        data = zf.read(name).replace(presence_only, b"")
        if (b"com/dmzultra/client" in data or b"com.dmzultra.client" in data
                or b"net/minecraft/client/" in data or b"LmClientBootstrap" in data):
            bad.append(name)
if bad:
    print("ERROR: jar client GUI / Ultra packaging check failed:", file=sys.stderr)
    for name in bad:
        print("  " + name, file=sys.stderr)
    sys.exit(1)
print("Jar ships Ultra net/gui + the LM client renderer; only client/ names client classes")
PY
# A second LegacyMechanics jar in mods/ crashes a fresh server on startup.
find "$ROOT/mods" -maxdepth 1 -type f -name 'LegacyMechanics-*.jar' ! -name "LegacyMechanics-${VERSION}.jar" -delete
jar tf "$JAR"

# Fail-closed audits: product features, combat scaling sim, GUI ABI.
HERE_SIM="$(cd "$(dirname "$0")" && pwd)/sim"
python3 "$HERE_SIM/audit_mixin_visibility.py"
python3 "$HERE_SIM/audit_overhaul_scale_delegation.py"
python3 "$HERE_SIM/audit_cnpc_gui_style.py"
python3 "$HERE_SIM/audit_forge_gui_backend.py"
python3 "$HERE_SIM/audit_ultra_spar_card_split.py"
python3 "$HERE_SIM/audit_ultra_actions.py"
python3 "$HERE_SIM/audit_page_registry.py"
python3 "$HERE_SIM/audit_ultra_style_codes.py" "$JAR"
python3 "$HERE_SIM/audit_no_section_sign.py"
python3 "$HERE_SIM/audit_scaling_sync.py"
python3 "$HERE_SIM/audit_features.py"
python3 "$HERE_SIM/audit_command_humanization.py"
python3 "$HERE_SIM/audit_prestige_need_ladder.py"
python3 "$HERE_SIM/audit_prestige_gui_flow.py"
python3 "$HERE_SIM/audit_gui_menus_comprehensive.py"
python3 "$HERE_SIM/audit_gui_tp_copy.py"
python3 "$HERE_SIM/audit_ship_manifest.py"
python3 "$HERE_SIM/audit_branch_manifest_matrix.py"
python3 "$HERE_SIM/audit_gui_tooltips.py"
python3 "$HERE_SIM/audit_form_bands.py"
python3 "$HERE_SIM/validate_tier_costs.py"
python3 "$HERE_SIM/audit_tier_level_matrix.py"
python3 "$HERE_SIM/validate_scaling.py"
python3 "$HERE_SIM/simulate_build_matrix.py" --check
python3 "$HERE_SIM/audit_concept.py"
if [[ -f "$ROOT/mods/LegacyMechanics-${VERSION}.jar" ]]; then
  python3 "$HERE_SIM/audit_gui_abi.py"
else
  echo "WARN: LegacyMechanics-${VERSION}.jar missing — skip GUI ABI audit" >&2
fi

# Test-only build (4.7.36): LM_TEST_PROBES=1 also writes build/LegacyMechanics-${VERSION}-testprobe.jar =
# the production jar + the classes in src/probe/java (dragon ball probe, -Dlm.probe.dragonBalls).
# For the local test server only; never copy it to mods/ or live. See docs/LM_TEST_PROBES.md.
if [[ "${LM_TEST_PROBES:-0}" == "1" ]]; then
  PROBE_SRC="$HERE/src/probe/java"
  PROBE_OUT="$HERE/build/probe-classes"
  PROBE_JAR="$HERE/build/${NAME}-${VERSION}-testprobe.jar"
  rm -rf "$PROBE_OUT" && mkdir -p "$PROBE_OUT"
  mapfile -t PROBE_SOURCES < <(find "$PROBE_SRC" -name '*.java' | sort)
  # 4.7.37: ChamberWaveCapProbe subclasses FakePlayer, whose hierarchy needs DataFixerUpper (probe only).
  PROBE_DFU="$(ls "$ROOT"/libraries/com/mojang/datafixerupper/*/datafixerupper-*.jar | head -1)"
  javac --release 17 -encoding UTF-8 -proc:none -cp "$CP:$OUT:$PROBE_DFU" -d "$PROBE_OUT" "${PROBE_SOURCES[@]}"
  cp "$JAR" "$PROBE_JAR"
  (cd "$PROBE_OUT" && jar uf "$PROBE_JAR" .)
  echo "Built test-only $PROBE_JAR (probe classes: $(find "$PROBE_OUT" -name '*.class' | wc -l))"
fi
