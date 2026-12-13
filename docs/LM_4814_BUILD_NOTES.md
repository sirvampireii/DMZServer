# LM 4.8.14 build notes: Royal Proving foes pay 0.5% of DMZ's kill TP

Branch `lm-4814` off `main` at `0c942155` (LM 4.8.13 merged and live). Manifest row: `lm-4814-proving-kill-tp`.
Changelog entry: `4814-proving-kill-tp`.

## Why

Ultra 0.5.7's Royal Proving on Planet Vegeta is a repeatable run of 16 foes whose max HP Ultra fits to the strongest
challenger's blow. DMZ pays kill TP on max HP with no Proving exclusion, so a run paid billions of TP and grew with
every run (spent TP raises the blow, which raises the next run's foe HP). Ultra's own payout for each rank
(`RoyalProving.pay`) is capped and is not the problem.

## The fix

- Checked in the live Ultra jar (`dmzultra-0.5.7-noscale-placefix-podfix.jar`, same size on live and on the rig):
  `RoyalProving.FOE = "dmzultra_vegeta_proving_foe"`, set as a boolean on the mob's persistent data at its one spawn
  site (`stepIn`). Every rank goes through it, the moon bout's Great Ape (`saga_ozaru`) included.
- `ChamberKillTp.deposit`, called by the 4.8.13 redirect `ChamberKillTpMixin`, now also scales that tag, using the new
  config `provingKillTpMultiplier` (default 0.005, clamp 0 to 1, applies on `/lm admin reload`).
- Same rules as 4.8.13: `floor(final TP x multiplier)`, 0 skips the deposit, 1 or more is vanilla. The party (200%)
  and fusion (50%) shares follow the deposit.
- A victim with a chamber tag and the Proving tag is scaled once, by the chamber key.
- Not changed: chamber tags (still `chamberKillTpMultiplier`), Ultra's rank payout, untagged victims, per-hit TP,
  planet conquest spoils, menus.
- `ConfigRegistry` and `ConfigFieldHelp` re-baselined in `reference/prestige-shop-228.1` (one new key and its help
  line).

## Tests (jar sha256 `3863dc82…`)

Probe `V4814Proving` (set `v4814`, and the full run): 12/0. Regressions on the same jar: v4813chamber 18/0, v4813 8/0,
v4812 47/0, v487 53/0.

- A 1,000,000 HP mob, untagged: earner 505,993, party 1,011,986, fusion 252,996. With the Proving tag (a boolean, as
  Ultra sets it): 2,529 / 5,058 / 1,264. Proving key 1 equals untagged; 0 posts nothing for anyone.
- The two keys are independent: a chamber foe ignores the Proving key, and a Proving foe ignores the chamber key.
- Both tags, chamber 2% and Proving 0.5%: 10,119 (2%, once), not 50 (stacked).
- 0.03 written to the file applies after `lm admin reload`.
- Not covered on the rig: a real Royal Proving run (the probe tags a mob the way Ultra does), real party or fusion
  players, live Mohist.

## In-game check

1. Note your TP, run the Royal Proving and check each kill pays a small amount: a strong duo run should land in the
   tens of millions, not billions. The rank reward still arrives as before.
2. Run a Popo chamber wave and check its kills still pay the small 4.8.13 amount.
