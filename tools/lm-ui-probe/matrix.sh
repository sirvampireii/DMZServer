#!/usr/bin/env bash
# Full LM menu test matrix in one command (test only; never on the live server).
#   bash tools/lm-ui-probe/matrix.sh <LM jar> [baseline results dir]
#
# 1. builds the probe against the jar,
# 2. full:   LM client + KaiPath, staff, every menu at GUI scale 2/3/4, scripted checks, server class-load log,
# 3. reject: KaiPath only, no LM client (4.8.6: the client is required with no toggle): the login must be turned
#            away with the install message. 4.8.2 removed the KaiPath bridge, so the old kai stage (KaiPath-only
#            menus over the bridge) is folded in here: a KaiPath-only client now only proves rejection.
# 3b. mismatch (4.8.6, only with OLD_LM_JAR=<an older LegacyMechanics jar>): that jar as the client; its hello names
#            the other version and the server disconnects it with the version mismatch message.
# 4. report.py: REPORT.md (pass/fail per check) and review.html (GUI 3/4 contact sheet) in $RIG_OUT.
# A baseline dir (an older run's full/ results) adds the wire comparison against that run.
# Needs the same environment as run.sh (RIG_SERVER, RIG_CLIENT, RIG_KAIPATH_JAR, RIG_LIVECFG, ...).
# SKIP="reject mismatch" skips those stages; ONLY_SCRIPTED=1 screenshots only the scripted pages in the full stage.
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
J="$1"; BASE="${2:-}"
OUT="${RIG_OUT:-$HERE/out}"; mkdir -p "$OUT"
skip() { case " ${SKIP:-} " in *" $1 "*) return 0;; esac; return 1; }
# One matrix at a time across every output folder (the server and client folders are shared).
: "${RIG_SERVER:?set RIG_SERVER}"
MLOCK="$RIG_SERVER/.rig-matrix.lock"
if [ -f "$MLOCK" ] && kill -0 "$(cat "$MLOCK" 2>/dev/null)" 2>/dev/null; then
  echo "another rig matrix is active (pid $(cat "$MLOCK")); stop it with $HERE/stop.sh first"; exit 2
fi
echo $$ > "$MLOCK"
export RIG_MATRIX_PID=$$
trap 'rm -f "$MLOCK"' EXIT INT TERM
LM_JAR="$J" bash "$HERE/build.sh" || exit 1
echo "== start $(date +%T) $(basename "$J") $(sha256sum "$J" | cut -c1-16)" > "$OUT/matrix.out"
rm -rf "$OUT/full" "$OUT/kai" "$OUT/reject" "$OUT/mismatch"  # kai/: a pre-4.8.2 stage, cleared so report.py never reads a stale one
EXTRA=""; [ "${ONLY_SCRIPTED:-0}" = 1 ] && EXTRA="-Duiprobe.scriptshots=true"
echo "== full $(date +%T)" >> "$OUT/matrix.out"
SRVJVM="-Xlog:class+load=info:file=classload.log $EXTRA" bash "$HERE/run.sh" full "$J" 1 "$J" 1 > "$OUT/full.out" 2>&1
if ! skip reject; then
  echo "== reject $(date +%T)" >> "$OUT/matrix.out"
  # 4.8.6: no toggle; STALE_REQUIRE=1 also proves the live file's stale "requireLmClient": false changes nothing.
  MAXSHOTS=0 STALE_REQUIRE=1 REJECT=1 bash "$HERE/run.sh" reject "$J" 1 - 1 > "$OUT/reject.out" 2>&1
fi
if [ -n "${OLD_LM_JAR:-}" ] && ! skip mismatch; then
  echo "== mismatch $(date +%T)" >> "$OUT/matrix.out"
  MAXSHOTS=0 REJECT=1 bash "$HERE/run.sh" mismatch "$J" 1 "$OLD_LM_JAR" 1 > "$OUT/mismatch.out" 2>&1
fi
echo "== done $(date +%T)" >> "$OUT/matrix.out"
PYTHONUTF8=1 python "$HERE/report.py" "$OUT" ${BASE:+"$BASE"}
