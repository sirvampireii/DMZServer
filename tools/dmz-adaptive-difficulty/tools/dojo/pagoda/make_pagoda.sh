#!/usr/bin/env bash
# LM dojo look rework, Phase 1 mockups (PC-side; nothing here ships and make.sh does not call it):
#   bash tools/dmz-adaptive-difficulty/tools/dojo/pagoda/make_pagoda.sh
# 1. gen.py writes the mockup recipes tools/dojo/pagoda/pagoda_t<n>.json from the shipped hall recipes.
# 2. PagodaMock (tools/fx) builds each hall shell with stacked roof tiers (BuildKit's build, tiered roofs).
# 3. DojoKit make builds the Ki showcase plot on each shell (the same code that exports what LM places) and renders the
#    same views as docs/dojo-visuals front_* / d485_overlook_* / d485_street_*; PagodaMock corner adds the close-up.
# 4. The pictures go to docs/dojo-visuals/pagoda_*.jpg; nothing else there is touched.
set -euo pipefail
LM="$(cd "$(dirname "$0")/../../.." && pwd)"
REPO="$(cd "$LM/../.." && pwd)"
cd "$LM"
run() { powershell -NoProfile -ExecutionPolicy Bypass -File tools/fx/run.ps1 "$@"; }
OUT=build/pagoda
DOCS="$REPO/docs/dojo-visuals"
mkdir -p "$OUT/nbt" "$OUT/pics"
python -I tools/dojo/pagoda/gen.py
for t in 1 2 3 1_3roofs; do
  run PagodaMock build "tools/dojo/pagoda/pagoda_t$t.json" "$OUT/pagoda_t$t.nbt" -preview "$OUT/pagoda_t$t.png"
done
HALLS="$OUT/pagoda_t1.nbt,$OUT/pagoda_t2.nbt,$OUT/pagoda_t3.nbt"
for t in 1 2 3; do
  run DojoKit make "$HALLS" tools/dojo/hall_t2.json "$OUT/nbt" "$OUT/pics" -only "ki_t$t"
done
# the basic variant with three roofs (the owner picks): its own pictures folder, the other tiers as usual
run DojoKit make "$OUT/pagoda_t1_3roofs.nbt,$OUT/pagoda_t2.nbt,$OUT/pagoda_t3.nbt" tools/dojo/hall_t2.json "$OUT/nbt3" "$OUT/pics3" -only ki_t1
run PagodaMock corner "$HALLS" tools/dojo/hall_t2.json ki 3 "$OUT/pics/corner_ki_t3.png"
python -I -c "import sys,os
from PIL import Image
src,dst=sys.argv[1],sys.argv[2]
for t in (1,2,3):
    for v in ('front','d485_overlook','d485_street','outside'):
        f=os.path.join(src,'%s_ki_t%d.png'%(v,t))
        Image.open(f).convert('RGB').save(os.path.join(dst,'pagoda_%s_ki_t%d.jpg'%(v,t)),quality=88)
for v in ('front','d485_street','outside'):
    Image.open(os.path.join(src+'3','%s_ki_t1.png'%v)).convert('RGB').save(os.path.join(dst,'pagoda_%s_ki_t1_3roofs.jpg'%v),quality=88)
Image.open(os.path.join(src,'corner_ki_t3.png')).convert('RGB').save(os.path.join(dst,'pagoda_corner_ki_t3.jpg'),quality=88)" "$OUT/pics" "$DOCS"
echo "done: shells and plots in $OUT; pictures docs/dojo-visuals/pagoda_*.jpg"
