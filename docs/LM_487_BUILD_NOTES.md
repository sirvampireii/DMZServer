# LM 4.8.7 build notes

Four parts, one build. An in-game changelog (key, `/lm changelog`, hub pages, one join chat line), 15 seconds to land
the first hit in a spar, mentor TP for PU training spars (the acceptor follows a PU post; mentor TP no longer stops at
PU 30), and DUK agents exempt from the LM client login gate.

| | |
|---|---|
| Branch | `lm-487` (off `main` at 92aa97ec) |
| Manifest rows | `lm-487-changelog`, `lm-487-spar-first-hit-grace`, `lm-487-pu-mentor-tp-maxed`, `lm-487-duk-agent-client-exemption`; checks in the `§ lm 4.8.7 A`, `B`, `C`, `D` blocks of `sim/audit_ship_manifest.py` |
| Probes | `V487Changelog`, `V487Grace`, `V487Mentor`, `V487Duk`; all with `-Duiprobe.only=v487`, each alone with `v487changelog`, `v487grace`, `v487mentor`, `v487duk` |
| Part notes | `docs/lm487-notes/` (`changelog.md` A, `grace.md` B, `mentor.md` C, `duk.md` D) |
| Rig results | `docs/lm487-rig/` (`changelog/`, `grace/`, `mentor/`, `duk/`, `all/` the combined run, `older-sets/`) |

Part A was built by an agent on `lm-487-changelog`; Parts B and C by the lead on `lm-487-grace`; both merged here. Part D
(a delta to the delivered brief) by the lead, directly on `lm-487`.

## What shipped

- **A. In-game changelog.** Built-in `assets/legacymechanics/changelog/changelog.json` (releases 4.8.5, 4.8.6, 4.8.7)
  plus staff overrides in `config/legacymechanics/changelog/entries/*.json` (same id replaces, `hidden` hides,
  `/lm changelog reload`). Hub pages What's new (list), version notes and categories; a What's new tile on hub More;
  the "Open the LM changelog" key (Controls > Legacy Mechanics, unbound by default); `/lm changelog [version | search
  <text>]`, staff `reload`, `status`, `notice <player>`, `forget <player>`. One clickable chat line at the first login
  after an update (5 s after login, real players only, never a menu). Anti-rot audit: every manifest row introduced at
  4.8.5 or newer needs a changelog release, and no entry may name a version newer than the jar.
- **B. First-hit grace.** A damage lapse before either fighter has landed a hit gets 15 s (`sparFirstHitGraceMs`); once
  a hit lands the 6 s grace applies (a running 15 s grace drops to 6 s from the hit). Distance 4 s, movement, PU
  exemption and the 5-minute timeout unchanged.
- **C. Mentor TP for PU spars.** Accepting a PU post trains the acceptor (no opt-out; ranked never trains). Mentor TP
  (50 per event) pays for every event that passes the gates, even when the earner's PU is at 30; no PU accrues then.
  The level-up bonus is unchanged.
- **D. DUK agents pass the LM client gate.** `rejectWithoutClient` asks DUK's own `Agents.isAgent` (reflective, cached,
  fails closed; no DUK import) before the client check, logs "exempting DUK agent <name>" and lets the agent in.
  `mustReject`, the hello check and displayTest are unchanged; real players without the client or on another version
  are still turned away, and so are Forge FakePlayers. The logout slot capture skips agents (the live "could not save
  VampireIII's character slot 1 at logout" WARN). The changelog join notice now keys on `hasNativeClient`, so agents
  never get one. Changelog entry `487-duk-agent-exemption` (Admin).

## Deviations and things to know

- **A** (details in `changelog.md`): menu copy uses " - " for the em dashes in the seed text (menus are ASCII);
  version notes step through pages with one button row ("Previous / Next page", "Newer: x" / "Older: x" at the ends);
  list pages hold at most two releases with three changes each ("+N more in the notes") to keep 300 px; search and
  category filters are page ids (one extra registry entry `changelog:categories:*`); the menu's standard Close is used.
- **B:** the brief's "once the first hit lands the 6 s grace applies" needed one rule the brief did not spell out: a
  one-sided first hit leaves the failure reason unchanged, so the running 15 s grace is cut to 6 s from that hit
  (never lengthened).
- **C:** the mentor call moved from just after `calculatePoints` to just before it (pure), so it precedes all accrual
  as the audit pin asks. Older pins that encoded "each fighter's own want" (4.8.6 D, 4.7.68 audit checks;
  V486Challenge's three PU checks) now follow the new accept rule.
- **Probes:** V486Challenge's no-damage plain bout now expects the 15 s first-hit grace. The rig cannot drive a
  two-sided exchange (a stand-in takes no hits through the damage path); the pure-rule self-tests pin those cases.
- **D:** the no-client login warning ("the login gate was bypassed") also skips DUK agents. It was not in the delta;
  the rig showed it firing for the exempt agent. The extra 4.8.7 entry pushes 4.8.6 to page 2 of the What's new list
  (pages are cut by height), and V487Changelog follows (16 entries, page 1 holds 4.8.7). The rig's DUK is the local
  0.3.1 jar (live runs 8.5.8; same `Agents.isAgent` / `AgentPlayer extends ServerPlayer`). Its agent AI needs FTB Teams,
  so the `v487duk` run adds FTB Teams, FTB Library and Architectury.
- `ConfigFieldHelp.class` re-baselined in `reference/prestige-shop-228.1/` for the merged help lines (A's four, B's one).

## Verification

Per the owner's rule, only the edited menus (the three changelog pages, the hub More tile, the bout result's Potential
Unlock line) and the changed flows were checked.

- build.sh: every audit passes, including `§ lm 4.8.7 A` (17), `B` (7) and `C` (8).
- Parts alone: `v487changelog` 32/0 (with screenshots, real key press on the client), `v487grace` 11/0,
  `v487mentor` on the Part C jar, `v486challenge` 26/0 on the Part C jar, `v486` 128/0 on the Part A jar.
- Before Part D, on the A+B+C jar: combined `v487` 53 / 0 (`all/`), `v485` 98 / 0, `v484` 151 / 0 (`older-sets/`).
- On the final jar with Part D (`all-d/`, `older-sets-d/`, `duk/`): `v487duk` **9 / 0** (a real DUK agent spawned
  through DUK's own spawn: exempted once, online past the gate, still online after 310 s, no notice, no slot warning at
  DUK's despawn). A client with no LM was still turned away ("turning away LTProbe (no LM client)"), and so was a 4.8.6
  client ("version mismatch ... client 4.8.6 server 4.8.7"). `v486` **128 / 0**, `v485` **98 / 0**, `v484` **151 / 0**.
  Combined `v487` **55 / 1**. The one failure is V487Grace EARLY: the probe read 12 s of grace left just after the
  first hit on the busier combined server. In that same run the bout still ended 7.2 s after the hit (the next check
  passed). `v487grace` alone, rerun twice on the same jar: **11 / 0** both times (5.8 s and 6.0 s left). So this is
  probe timing, not the rule.
- Not verified: a real relog across a restart for the join notice; clicking the chat line in the client; Mohist's
  command bridge; live `/lm admin reload` of the new settings; the mentor subtitle on a real client; world PvP outside a
  session; a real two-sided exchange and a real "Recover within 15s" chat line (the probe player has the HUD). Part D:
  the live DUK 8.5.8 agent (VampireIII) rejoining after the deploy; a Forge FakePlayer is pinned by the probe and
  self-test, not by a real mod's fake player login.

## Deploy (when the owner asks)

Upload the 4.8.7 jar to the server `mods/` and the modpack together (clients must match exactly), full restart, then
confirm the boot line (4.8.7). Every player sees the join notice once at their next login. No live config edits: the
new defaults ship in the jar and the override folder is empty.

## Final jar

`LegacyMechanics-4.8.7.jar`, SHA-256 `6db9550f204610af4eb615dd3dea443dd17073545df4641a8fde7c6c9b8e4ce7` (with Part D;
the A+B+C jar was `6e4f2568…f077`). Version 4.8.7 in
`AdaptiveDifficultyMod.VERSION`, mods.toml, MANIFEST.MF and plugin.yml.
