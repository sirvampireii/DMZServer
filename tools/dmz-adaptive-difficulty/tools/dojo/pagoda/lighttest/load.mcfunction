forceload add -16 -16 200 32
gamerule doDaylightCycle false
time set midnight
fill 0 -60 0 10 -54 10 minecraft:stone
fill 1 -59 1 9 -55 9 minecraft:air
setblock 5 -60 5 minecraft:ochre_froglight
fill 16 -60 0 26 -54 10 minecraft:stone
fill 17 -59 1 25 -55 9 minecraft:air
setblock 21 -60 5 minecraft:ochre_froglight
setblock 21 -59 5 minecraft:white_carpet
fill 32 -60 0 42 -54 10 minecraft:stone
fill 33 -59 1 41 -55 9 minecraft:air
setblock 37 -60 5 minecraft:ochre_froglight
setblock 37 -59 5 minecraft:gray_carpet
fill 48 -60 0 58 -54 10 minecraft:stone
fill 49 -59 1 57 -55 9 minecraft:air
setblock 53 -60 5 minecraft:ochre_froglight
setblock 53 -59 5 minecraft:blue_carpet
fill 64 -60 0 74 -54 10 minecraft:stone
fill 65 -59 1 73 -55 9 minecraft:air
setblock 69 -60 5 minecraft:ochre_froglight
setblock 69 -59 5 minecraft:brown_carpet
fill 80 -60 0 90 -54 10 minecraft:stone
fill 81 -59 1 89 -55 9 minecraft:air
setblock 80 -58 5 minecraft:ochre_froglight
setblock 81 -58 5 minecraft:white_stained_glass_pane[north=true,south=true]
fill 96 -60 0 106 -54 10 minecraft:stone
fill 97 -59 1 105 -55 9 minecraft:air
setblock 96 -58 5 minecraft:ochre_froglight
say LT built
schedule function lt:check 100t
