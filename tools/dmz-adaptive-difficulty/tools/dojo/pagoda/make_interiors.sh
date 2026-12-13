#!/usr/bin/env bash
# LM dojo look rework, Phase 1 interior mockups (PC-side; nothing here ships, make.sh does not call it). Needs the pagoda
# shells from make_pagoda.sh (build/pagoda) and today's shells (BuildKit of tools/dojo/hall_t<n>.json, built here).
#   bash tools/dmz-adaptive-difficulty/tools/dojo/pagoda/make_interiors.sh
# InteriorMock (tools/fx) builds today's Ki showcase plot and the mockup (DojoKit's build, rooms re-furnished per
# docs/dojo-visuals/STYLE_SPEC.md "Interiors") at masterwork (rooms L3) and basic (rooms L1), renders the same cameras on
# both, and writes the light / block-entity / sightline stats. Pictures: docs/dojo-visuals/pagoda_int_*.jpg.
set -euo pipefail
LM="$(cd "$(dirname "$0")/../../.." && pwd)"
REPO="$(cd "$LM/../.." && pwd)"
cd "$LM"
run() { powershell -NoProfile -ExecutionPolicy Bypass -File tools/fx/run.ps1 "$@"; }
P=build/pagoda
OUT=build/interior
DOCS="$REPO/docs/dojo-visuals"
for t in 1 2 3; do [ -f "$P/orig_t$t.nbt" ] || run BuildKit build "tools/dojo/hall_t$t.json" "$P/orig_t$t.nbt"; done
OLD="$P/orig_t1.nbt,$P/orig_t2.nbt,$P/orig_t3.nbt"
NEW="$P/pagoda_t1.nbt,$P/pagoda_t2.nbt,$P/pagoda_t3.nbt"
run InteriorMock make "$OLD" "$NEW" tools/dojo/hall_t2.json "$OUT" 3,1
NO_RENDER=1 run InteriorMock make "$OLD" "$NEW" tools/dojo/hall_t2.json "$OUT/t2" 2
run InteriorMock te "$OLD" "$NEW" tools/dojo/hall_t2.json "$OUT/te.txt"
run InteriorMock carpet "$OUT/carpet_offline.txt"
python -I -c "import sys,os
from PIL import Image
src,dst=sys.argv[1],sys.argv[2]
rooms=['training','meditation','trophy','quarters','hall','rings','balcony','garden','tealoft']
for t in (3,1):
    for v in rooms+(['meditation_focal','quarters_focal','trophy_focal','training_focal'] if t==3 else []):
        Image.open(os.path.join(src,'new_%s_ki_t%d.png'%(v,t))).convert('RGB').save(os.path.join(dst,'pagoda_int_%s_ki_t%d.jpg'%(v,t)),quality=88)
# old vs new sheet: rows rooms, columns today t1 | mockup t1 | today t3 | mockup t3
W,H=550,320
sheet=Image.new('RGB',(W*4,H*len(rooms)),(30,33,38))
for r,v in enumerate(rooms):
    for c,(who,t) in enumerate([('today',1),('new',1),('today',3),('new',3)]):
        sheet.paste(Image.open(os.path.join(src,'%s_%s_ki_t%d.png'%(who,v,t))).convert('RGB').resize((W,H)),(c*W,r*H))
sheet.save(os.path.join(dst,'pagoda_int_compare_ki.jpg'),quality=85)
" "$OUT" "$DOCS"
cat "$OUT"/stats_ki_t3.txt "$OUT"/t2/stats_ki_t2.txt "$OUT"/stats_ki_t1.txt "$OUT"/te.txt "$OUT"/carpet_offline.txt > "$DOCS/pagoda_int_stats.txt"
echo "done: docs/dojo-visuals/pagoda_int_*.jpg, pagoda_int_stats.txt"
