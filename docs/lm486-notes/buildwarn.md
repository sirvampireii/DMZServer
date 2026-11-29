# LM 4.8.6 Part B: dojo upgrades warn before they destroy the master's builds

Branch `lm-486-buildwarn` (off 988e97b6). Manifest row `lm-486-dojo-build-warning` is the lead's. Audit block
`--- § lm 4.8.6 B ---` in `sim/audit_ship_manifest.py`.

## What changed

- **New `dojo/DojoBuildRisk.java`**. This class runs the check, holds the cache and stash, and writes the warning copy.
  - `check(server, dojo, key)` takes a purchase key: `up:<upgrade>`, `style:<STYLE>` or `banner`. It runs
    `DojoPlacer.plan(was, now)` for that purchase. `was` is the built signature. `now` is the state after the
    purchase.
  - It overlays the plan's steps to get the cells the rebuild writes. These are only the room's boxes, plus the
    pieces that touch them, for a room upgrade. They are the whole plot for a hall-tier change, a style or a banner.
  - It overlays `plan(null, was)` to get what the current build placed. Then it reads the world only at the written
    cells.
  - A world block counts as at risk when all of these hold:
    - It is not air.
    - It is not what the build placed there.
    - It is not what the rebuild puts back.
    - It is not the barrier shell.
    - It is not a trophy plinth, the light over a plinth or a plinth's plaque. LM places these by code after
      every build.
    - It is not a banner on a banner spot, which is recoloured by code.
    - It does not change by itself: fluids, fire, snow layers, bamboo, sugar cane, vines, cactus, kelp or
      cave/twisting/weeping vines. Grass, dirt, farmland and path blocks also count as the same block.
  - Each at-risk block is counted under the first part whose boxes hold it, or under "hall".
  - The check is cached per (master, builtSignature, key).
  - `DojoWorldRules.onBreak`/`onPlace` drop that dojo's cache when an allowed change happens in a plot, which is
    only the master's own.
  - It returns `NONE` in these cases: the world or layout is not loaded, a build is queued or running, or the built
    signature can't be read against today's structures (no build, or an older hall shape that rebuilds whole anyway).
- **Warning lines.** Each is `UltraStyle.notice(...)`, a gold bold Notice with a plain body. It shows only when
  something is at risk.
  - Upgrade page (`openUpgrade`): computed only when the viewer can buy now. Room case: "This upgrade rebuilds the
    training hall, and your builds there will be destroyed (about N blocks)."
  - Whole-hall case on the upgrade page: the warning replaces the 4.8.4 refit line and keeps its look. "This upgrade
    refits the whole hall in the Refined look, and your builds in the dojo will be destroyed (about N blocks)."
    This keeps the page at one line.
  - An elite sees "the master's builds".
  - Style ask page (`openStyleAsk`) and the first-pick style picker (`openStylePick`): "This style change refits the
    whole hall, ..."
  - Banner picker (`DojoFounding.openPickBanner`) and banner editor (`DojoBannerEditor.openEdit`, only when Save
    is possible and the design changed): "This new banner refits the whole hall, ..."
- **The buy re-checks.**
  - Each page stashes what it showed, per player and key, with the dojo's builtSignature.
  - `DojoService.buy`, `setStyle` and `setBanner` run `DojoBuildRisk.recheck` before spending anything. The recheck
    is a fresh, uncached scan.
  - The purchase goes ahead when nothing is at risk now, or when everything at risk now was on the page for the
    same built signature. "Everything" means no new part and no part with more blocks.
  - Otherwise the purchase is refused with `STALE`, and the page reopens with the fresh warning:
    - `do:dojo_buy`: the handler already reopened `dojo_up:<id>`.
    - `do:dojo_style`: the handler now reopens the style ask page, or the picker for a first pick. The ask page
      gained a notice parameter for this.
    - `ACT_SET_BANNER`: reopens the picker.
    - Editor Save: already reopened the editor with the message.
- **Admin `/lm admin dojo rebuild`** now logs the at-risk count on its staff log line, e.g.
  `rebuild <name> (N blocks of the master's builds at risk (whole hall: {...}))`.
- **Boot self-test.** `DojoBuildRisk.selfTest()` (the covers rule, the warning copy, the block rule) runs inside
  `UltraScreenSelfTest.verifyDojoPlacement`.
- **Logout.** The stash is dropped in `DojoFounding.forget`, which already runs on logout.

## Deviation: a purchase now keeps the built signature (a behavior fix)

The brief says a room upgrade "rebuilds only the changed part". The source at a4b5b760 did not do that.

`DojoService.buy` set `d.builtSignature = ""` before `ensureBuilt` (since 4.7.68). With no pending build, `ensureBuilt`
parsed `""` as null, so `plan(null, now)` ran and **every purchase rebuilt the whole plot**. That included capacity,
which builds nothing. It contradicts the 4.7.68 manifest row ("a purchase rebuilds only its part") and the brief.

I removed that one line, so a purchase builds from the real built signature. A room upgrade now rebuilds the room,
and the whole plot is rebuilt only across a hall-tier threshold, which `plan` already handles. Without this fix, every
upgrade page would have needed the whole-hall warning, and the "unaffected room shows no warning" case could not
hold. Reopen and staff rebuild still clear the signature (unchanged). The audit pins it ("a purchase keeps the built
signature"). **The lead should confirm this.** If it is reverted, the check must use `was = null` for buys or the
warning undercounts.

## Other deviations

- **Stale-buy message.** The page reopens by itself with the fresh warning, so the text is "The builds in your dojo
  changed since this page opened. The page now shows what this will destroy - check it before you buy." It says
  "builds in your dojo" so it also reads right for an elite. The brief's example text said "reopen the upgrade".
- **"Differs" is read as "not covered".** A buy whose fresh risk is a subset of what the page showed goes ahead,
  for example when the master removed some builds after opening the page. Nothing unwarned is ever destroyed.
- **No scan when the viewer can't buy.** The upgrade page computes the check only when the viewer can buy now (enough
  points, master or elite, not maxed). There is nothing to warn before when Buy is locked.
- **First-pick style picker.** One check, for the first style, is stashed for every style button. Any style places
  the whole plot. This avoids four whole-plot scans with four template sets.
- **Banner page check.** It uses a placeholder "new banner" key, because any new banner places the whole plot,
  whatever the design.
- **Reopen confirm page.** Not covered (out of scope per the brief).
- **Entities.** Not counted (out of scope per the brief).

## Performance

- A room upgrade scans only the cells its plan writes. A refit, style or banner scans the whole plot (119 x 58 x 113).
- Measured on the rig, across two runs:
  - The page's first open took 13 ms, and a cached reopen took 0 ms.
  - A room scan took 7 to 16 ms, and a whole-plot scan took 13 to 14 ms. The templates are already cached, so the
    whole-plot scan is about as fast as a room scan.

## Probe / rig

- `tools/lm-ui-probe/src/com/dbzlegacy/uiprobe/V486BuildWarn.java`, sets `v486buildwarn` and `v486`, and the full crawl
  after `V484Menus.run`.
- A stand-in master gets a real plot. The probe places emerald blocks in air cells of a room, then reads the pages and
  buys through the real button actions.
- Results: `docs/lm486-rig/buildwarn/uiprobe-script.txt`, **23 PASS / 0 FAIL**. The run used
  `-Duiprobe.only=v486buildwarn -Duiprobe.norender=1` and is also at
  `DMZRig/results/v486-buildwarn/v486buildwarn/`. It covers:
  - boot self-test
  - a fresh hall reads 0 at risk on every check, including the whole plot, so the exclusions hold with no false
    positives
  - no warning on any page with no builds
  - 3 blocks in the training hall: that room is named with the count, and an unaffected room shows nothing
  - the style, banner picker and editor pages show the whole-hall warning
  - a one-tap buy goes ahead, rebuilds only the room, and the 3 blocks are gone
  - blocks in the quarters survive a training-hall buy
  - a stale-page buy is refused (nothing spent, nothing queued), reopens with "about 2 blocks", and the next tap
    buys and removes them
  - a hall-tier crossing (capacity) gives one merged whole-hall line with the new look
  - the admin rebuild count
  - 20 pages within the 300 px budget
- The first run had 4 FAILs. They were probe-only: the line extractor dropped the trailing full stop. The extractor was
  fixed, and there was no code change.
- **Not verified:**
  - No screenshots (norender run). The 300 px fit was measured by `UltraScreenSelfTest.overBudgetPages` with the LM
    client's picture features.
  - The real place/break events did not drive the cache drop. The probe places blocks into the world directly and
    calls `DojoBuildRisk.touched` itself.
  - The style picker's first-pick path and the elite wording were not exercised.
  - Older probe sets (v484, v485) were not rerun. Per the owner's rule, only the edited menus were checked, but the
    buy flow change (keeping the built signature) touches every upgrade purchase.

## Ultra GUI kit

No wire-format change. The added line is an ordinary body line that appears only when builds are at risk. The kit
corpus (`tools/ultra-gui-kit/test/fixtures/lm-specs.jsonl`) is refreshed from a full matrix run at release.

## Concept doc updates

- §10 (upgrades): "Buying an upgrade rebuilds its part of the hall (the whole hall when the purchase changes the
  hall's look, the style or the banner). When that would destroy blocks the master built there, the upgrade page (and
  the style page and banner picker) says so before the Buy button, with the room and about how many blocks. Buy re-checks
  and refuses once if the builds changed since the page opened."
