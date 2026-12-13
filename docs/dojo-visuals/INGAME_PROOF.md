# Dojo look in game (test server)

`ingame_<name>.jpg` is the shipped dojo on the test rig, shot from the same camera as the approved render `<name>.jpg`.
The basic-tier exterior shots (`front_ki_t1`, `d485_street_ki_t1`) compare with the `_3roofs` renders, because the owner
picked three roofs for basic.

How the shots were made: rig set `dojolook` (`tools/lm-ui-probe/src/com/dbzlegacy/uiprobe/DojoLook.java`). It builds a
Ki Masters dojo at each hall tier with every part at that tier and 2 × tier rings, the same state as the renders. The
cameras come from `DojoCams` (`build/p2/cams.txt`). The FOV is the render's, with FOV effects off (spectator flight
widens the view otherwise). The server view distance is 12 during the shots and set back to 4 after. Shot on the
4.8.15-numbered test jar; that jar is rig-only and must never ship.

## What the set checks (2026-12-13 run: 7 PASS, 0 FAIL)

- Each tier is built from the shipped pieces, every index check matches the generator, and LM's own build check is
  "OK": the floor under each ring, the open rings, and the landing point and the balcony spectate point clear.
- Walking on foot from the Visit landing point over the placed blocks reaches every ring, all four room floors, the
  meditation and quarters lofts, the training gallery and the balcony spectate point, at all three tiers. Doors and
  gates count as passable. The walk covers 11 638 to 11 754 standing cells, and it needs the corridor, the stairs and
  the doors to get there.
- The blocks at the landing point after each build: a floor block under the feet and air at the feet and head (path at
  basic, gravel at refined, polished andesite at masterwork).

## The pairs

What differs in every pair, and why:
- Interiors look brighter in game. The dojo dimension has `ambient_light` 0.6 and the game uses smooth lighting; the
  renders use plain block light.
- Interior frames are a little wider in game, because the window is 16:9 and the renders are 1100 × 604.
- The game adds clouds, campfire smoke and trophies on the plinths. LM places the trophies at runtime; they are not
  part of the structure.

| Pair | Verdict |
|---|---|
| front t1 (vs `_3roofs`), t2, t3 | Match: the roofs, porch, torii, trees, path and lanterns. The gravel courts beside the porch are the approved engawa design from the interior phase; the exterior renders were approved before that phase. |
| street t1 (vs `_3roofs`), t2, t3 | Match: porch roof, eaves lanterns, wing banners, deck. The gravel court at the bottom right is the same engawa court as in the approved garden interior render. |
| overlook t1, t2, t3 | Match: the training room furniture, the rail and the hanging lanterns. The render's foreground is near black; in game it is lit. |
| hall t1, t3 | Match: tokonoma frame, stairs, ring borders, centre aisle lanterns. In game the ceiling beams show at the top edge. |
| rings t1, t3 | Match: ring borders, ki panels, pillars, braziers (smoking in game). |
| balcony t1, t3 | Match: benches, the aisle and the rail. The bench row leaves a 3-wide gap at the spectate point (see below). |
| garden t1, t3 | Match: the engawa deck, gravel court, boulders, the tsukubai, lanterns and the porch. |
| training t1, t3, focal t3 | Match: dummies and pads, the target wall, the weapon rack, mats and banners. |
| meditation t1, t3, focal t3 | Match: the basin, floor lanterns, cushion benches, the alcove with its scroll and the bamboo. |
| trophy t1, t3, focal t3 | Match: the runner, pedestals, amethyst, the lantern beam and the back wall. In game there are small dark blocks on the plinth row that the renders do not have. I take them for what LM places at runtime (the plinth spots are air in the structure, and DojoTrophies places after every build); not confirmed block by block. |
| quarters t1, t3, focal t3 | Match: the bed, side table and lantern, cabinets, the tokonoma, mats and the rack. |
| tea loft t1, t3 | Match: the low table, cushions, bookshelves and hanging lanterns. |

## Fixed because of this run

LM's build check failed on the first run: "landing point not safe". The interior design's balcony bench (spruce
stairs) stood on the balcony spectate point, where LM lands visitors once the balcony is built. The bench row now
leaves the spectate point and its neighbours clear. The export lint checks that point too, so this cannot ship again
unnoticed.
