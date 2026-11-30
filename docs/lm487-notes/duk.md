# LM 4.8.7 Part D: DUK agents exempt from the LM client gate (lead)

Reported case (live log 2026-11-30, 11:57 and 12:50 EST): "LM client required: turning away VampireIII (no LM client)",
then about five minutes later "could not save VampireIII's character slot 1 at logout: InvocationTargetException". A DUK
agent is a server-side player: it fires `PlayerLoggedInEvent` (DUK's `Agents.spawn` calls `PlayerList.placeNewPlayer`
with its own `AgentConnection`) but never does the Forge network handshake, so the 4.8.6 login gate always turned it
away, and the logout that followed hit LM's slot capture.

## What changed

- **`LmNativeNetwork.isDukAgent(ServerPlayer)`** calls DUK's own `com.dmzlegacy.ultimatekey.agent.Agents.isAgent(Entity)`
  reflectively. The class and method names are string constants. The `Method` is cached; a failed lookup is remembered
  so it is not retried on every login. Any failure (DUK absent, method missing or changed, the call throws) answers
  false, so an agent that cannot be detected is turned away exactly as in 4.8.6. LM has no DUK import (audit pin).
  It is not `instanceof FakePlayer`: DUK's `AgentPlayer` extends `ServerPlayer` directly (javap on the live 8.5.8 jar and
  the local 0.3.1 jar).
- **`rejectWithoutClient`**: null → pass (as before); a DUK agent → logs "LM client required: exempting DUK agent <name>
  (no LM client)" and passes; then the unchanged `mustReject(hasNativeClient(player))` turn-away. `mustReject` is still
  pure `return !hasLmClient`. The exempt agent runs the rest of `onLogin`; `hasNativeClient` stays false for it, so its
  LM menus still never open.
- **No-client login warning** (`LmGuiNetwork.logClientGuiCapability`): skipped for DUK agents (they are in by design;
  the exemption line already says so). Found on the rig: it said "the login gate was bypassed" for the agent.
- **Hello check**: no change. A comment at `onServerHello` says no exemption is needed there, since an agent never
  sends a packet.
- **`SlotRecordCapture`**: `beforeLogout` and `onStopped` skip DUK agents beside Forge FakePlayers (no Ultra slot record to
  save, so no failing `SlotService.record` call).
- **Changelog join notice** (Part A interaction): `ChangelogNotice.onLogin` now keys on
  `LmNativeNetwork.hasNativeClient(player)` (it was `instanceof FakePlayer`), not on passing the gate. An agent never gets
  a notice queued and no `lm_changelog_seen_version` write.
- **Wording**: "server-side fake players never handshake" / "log in without any network handshake" now say they fire the
  login event but never do the Forge network handshake (`DifficultyEvents.onLogin`, the `rejectWithoutClient` javadoc,
  `docs/LM_CLIENT.md` layer 1, `changelog.md`).
- **Self-test** (`LmNativeSelfTest`, beside the gate pin): `isDukAgent(null)` is false and the target is exactly
  `Agents.isAgent` (true only for DUK's AgentPlayer, so a Forge FakePlayer is never exempt). Without DUK, the lookup
  fails closed and `mustReject(false)` still holds. With DUK loaded, it must resolve to `Agents.isAgent(Entity)`, so the
  boot log says so if DUK ever renames it. The `mustReject` and hello pins are unchanged.
- **Changelog**: entry `487-duk-agent-exemption` (Admin, client update) in the 4.8.7 release. The release's em dash is
  " - " (menus are ASCII). The list and categories counts are now 16 entries (V487Changelog follows).

## Records that followed

- The 4.8.6 A audit check pinned `if (player == null || !mustReject(hasNativeClient(player))) {`; it now pins the null
  pass and `if (!mustReject(hasNativeClient(player))) {`.
- The 4.8.7 A notice check pinned the FakePlayer guard; it now pins the `hasNativeClient` guard.
- `§ lm 4.8.7 D` has 13 checks: the no-client warning skips agents, the row, gate order and log wording, pure `mustReject`, the reflective lookup, no DUK
  reference, the comments, the hello comment, the slot skips, the notice guard, the self-test, the four 4.8.7 entries,
  and the probe.

## Probe

`V487Duk` (set `v487duk`, also in `v487` and the crawl, after V487Mentor). With DUK on the rig server only
(`RIG_SERVER_ONLY`; DUK has no network channel), it spawns a real agent through DUK's `Agents.spawn` and logs it out
through DUK's `Agents.despawn` (`PlayerList.remove`). These are the same login and logout paths live uses. Without DUK,
the agent part prints "skipped" and only the self-test, real-player and FakePlayer lines run.

## Rig results

`docs/lm487-rig/duk/` (final jar `6db9550f…4ce7`):

- `v487duk` 9 / 0: the agent is a DUK AgentPlayer with no LM client, online with onLogin run past the gate. The log
  has "exempting DUK agent V487Agent" once and no turn-away; no notice is queued or written. Still online after
  310 s; no "could not save/read ... character slot" line after DUK's despawn. No "gate was bypassed" warning.
- Clientless client: still "turning away LTProbe (no LM client)" (`srv-reject-excerpt.txt`). 4.8.6 client: still
  "version mismatch: turning away LTProbe (client 4.8.6 server 4.8.7)" (`srv-mismatch-excerpt.txt`).
- The rig uses DUK 0.3.1 (local; live 8.5.8, same API) with FTB Teams, FTB Library and Architectury, which its agent AI
  needs. The first run without them crashed the rig server on the agent's first AI tick (after the four AGENT checks
  had passed).

Not verified: the live VampireIII driver retrying against the deployed jar; a real mod's FakePlayer login (pinned by
the probe's FakePlayer and the self-test).
