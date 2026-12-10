# Ultra GUI protocol (KaiPath)

> **LM 4.8.2: the KaiPath bridge is gone.** Legacy Mechanics no longer registers `legacymechanics:gui`, sends no
> menu, model sync or anything else to KaiPath, and no longer reads KaiPath's feature advertisement. The
> Legacy Mechanics client is mandatory (4.8.6: with no toggle) and draws every LM menu on its own
> channel, `legacymechanics:native_ui` (the body-parts world sync is native message 5). What follows describes
> the KaiPath-era protocol: still the reference for other mods and for the Ultra GUI kit, but not what LM's
> server does today.

**Audience:** any Forge mod that wants KaiPath to render server-driven menus — not only
LegacyMechanics (LM).

| | |
|--|--|
| Channel convention | `<modid>:gui` (e.g. `legacymechanics:gui`, `mymod:gui`) |
| Forge protocol string | `"1"` (`UltraGuiProtocol.PROTOCOL_VERSION`) |
| Message 0 | GuiOpenPacket (server → client) |
| Message 1 | GuiActionPacket (client → server) |
| Message 2 | GuiFeaturesPacket (client → server, **optional**) |
| Message 3 | GuiModelSyncPacket (server → client, **optional — `bodyPartsSync` gated**) |
| Client renderer | KaiPath (dynamic — renders the packet, no hardcoded menus) |

**Principle:** the client renders what the server sends. Packet codecs must not embed a
channel namespace or mod id. New menus are added on the **server mod** side only. Optional
fields (`style`, `activeTab`) are **data**, not new hardcoded screens.

**KaiPath 1.3.7** (CurseForge latest / vendored): decodes GuiOpen fields 1–10, honors
button `style`, `layoutJson.titleAlign`, `activeTab`, and `playerModel`, and advertises
those four via `GuiFeaturesPacket`. **Still missing:** field 11 `inputsJson` /
`textInput` — reference kit
(`tools/ultra-gui-kit/kaipath-client/`) has the merge; ship a rebuild past 1.3.7 to
unblock Weight shop text entry. LM **4.6.108+** logs missing optional features via
`GuiFeaturesPacket`. (CurseForge never published 1.3.5; jump was 1.3.1 → 1.3.7.)

Implement-yourself kit: [`tools/ultra-gui-kit/`](../tools/ultra-gui-kit/).
JLDK handoff: [`docs/KAIPATH_JLDK_CLIENT_BRIEF.md`](KAIPATH_JLDK_CLIENT_BRIEF.md).

---

## Client conformance contract (JLDK)

The client **must** render what the server sends (no hardcoded screen/tab/button lists).

| Capability | Required since | **1.3.7** released | Reference kit |
|------------|----------------|--------------------|---------------|
| Decode GuiOpen fields 1–10 | 1.3.1 | yes | yes |
| Dynamic title / tabs / lines / buttons | 1.3.1 | yes | yes |
| Verbatim GuiAction echo | 1.3.1 | yes | yes |
| Any `screenId` (no whitelist) | 1.3.1 | yes | yes |
| Honor **`layoutJson.titleAlign`** | 1.3.1+ | **yes** | yes |
| Honor **`activeTab`** highlight | 1.3.1+ | **yes** | yes |
| Honor button **`style`** | 1.3.7 | **yes** | yes |
| Honor **`layoutJson.playerModel`** (+ optional `parts`) | 1.3.7 | **yes** (entity) | yes (+ parts hook) |
| Honor **`inputsJson`** text fields (field 11) | next | **no** | **yes** |
| Decode GuiOpen strings as **UTF-8** | 1.3.1 | MC `readUtf` | **yes** (explicit) |
| Send **GuiFeaturesPacket** | 1.3.7 | **yes** (4 features) | **yes** (+ `textInput`) |
| `inputsJson` `slider` / `toggle` | later | — | reserved — see [`KAIPATH_BRIDGE_GAPS.md`](KAIPATH_BRIDGE_GAPS.md) |

### Button JSON schema

Every button object in `buttonsJson`:

| Field | Required | Type | Notes |
|-------|----------|------|--------|
| `id` | yes | string | Action id (echoed verbatim on click) |
| `label` | yes | string | Display text (may include `§` colors) |
| `style` | no | string | Visual role — see table below (default `normal`) |
| `x` | yes | number | Panel-relative X |
| `y` | yes | number | Panel-relative Y |
| `w` | yes | number | Width (minimum **80** — never shrink for long labels) |
| `h` | yes | number | Height |
| `pad` | no | number | Horizontal label padding (default **8**) |
| `footer` | no | boolean | When `true`, pin this button to the **panel footer** (does not scroll with body). Server places Y at the bottom band; clients must keep footer controls visible while body content scrolls above. |
| `sound` | no | string | Registered SoundEvent RL (`ns:path`) played on click. Also accepts `{"id":"ns:path"}`. Missing registry entry → silent no-op. LM **does not** emit (default click). |
| `buttonSkin` | no | string | Non-empty valid RL **enables** chrome button skin paint (KaiPath 1.3.13+). Client does **not** load a texture from this RL. LM **does not** emit — skinned path draws flat squares instead of default chrome. |
| `accent` | no | string | Single-letter color code (optional). LM does **not** emit per-button `accent` — title / activeTab use `layoutJson.accent` only. |
| `palette` | no | string | Named theme on a button (optional). LM leaves this off buttons — panel-level `layoutJson.palette` only. |
| `tint` | no | string | Optional body fill on a button. LM does **not** emit this; buttons use KaiPath default chrome. |
| `icon` | no | string | Optional mark beside the label. **Shipped on KaiPath 1.3.22** (`UltraBridgeIcon`). See [Icon values](#icon-values). Unknown or blank ids are ignored; the button still works. LM leaves this blank — system menus do not use vanilla item icons, and no custom gear textures ship with the client. |
| `args` | recommended | object | Opaque JSON echoed to the server |

```json
{
  "id": "@difficulty:do:activate:1",
  "label": "§aActivate T1",
  "style": "confirm",
  "x": 20,
  "y": 100,
  "w": 150,
  "h": 18,
  "pad": 8,
  "args": { "screen": "difficulty", "page": "tiers" }
}
```

Pinned footer pair (every non-hub page):

```json
[
  {
    "id": "@rival:nav:home",
    "label": "Back to Rival Home",
    "style": "dim",
    "x": 16,
    "y": 272,
    "w": 150,
    "h": 18,
    "footer": true
  },
  {
    "id": "@rival:nav:hub",
    "label": "Main menu",
    "style": "dim",
    "x": 174,
    "y": 272,
    "w": 150,
    "h": 18,
    "footer": true
  }
]
```

Advertise: `fixedFooter` (shipped on KaiPath **1.3.17**). A system's Home tab emits
right-only `Main menu` (`nav:hub` — tabs are in-system nav). Sub-pages emit
contextual `Back to {destination}` (left) + `Main menu` (right). Never say "Hub" in
player-facing labels.

LM 4.8.11: Dojo and Sparring sub-pages also carry their system's tab row (the same `tab:` buttons, the parent tab
`normal`, the others `dim`), so a sub-page can have both a tab row and the `Back to {destination}` + `Main menu` footer.
The wire format is unchanged: a client that draws tab buttons and footer buttons already draws these pages. Their
sections (Members / Trophies / Dojo settings under Home, and so on) are ordinary `page:` buttons in one row above the
footer, the open one `confirm`.

#### `style` values (client must implement)

| Value | Meaning | Visual expectation |
|-------|---------|-------------------|
| `normal` | Default button | Neutral / standard themed button |
| `confirm` | Safe / positive action | **Green** (or confirm theme) |
| `danger` | Destructive / irreversible | **Red** (or danger theme) |
| `dim` | Disabled / unavailable look | **Dark gray** / muted (still clickable unless server says otherwise) |

Unknown style values → fall back to `normal`. Missing `style` → `normal`.

#### Icon values

KaiPath **1.3.22** advertises feature id `icon` and resolves the string with `UltraBridgeIcon`. Two forms, both `namespace:path` (one colon):

| Form | Example | Client behavior |
|------|---------|-----------------|
| Item registry id | `minecraft:iron_sword` | Draws that item’s icon. The id must exist in the client item registry. |
| Texture path | `minecraft:textures/item/iron_sword.png` | Binds that texture (`modid:path/to/texture.png`). |

Blank, missing, or malformed values are omitted. An unknown id does not hide the button or tab. LM normalizes the string to lowercase before sending.

LM does not send `icon` on hub tiles or tab buttons. Vanilla items (swords, totems, stars) are not the gear marks those menus use, and the client has no per-system gear textures to bind. The field stays in the protocol so other mods can set it.

Any mod on the bridge may set `icon` on its own buttons and tabs. LM leaves `tabsJson` empty and paints tabs as buttons under the title. Partners that use the tab strip put the same field on each `tabsJson` entry.

KaiPath **1.3.1** ignores `style`: all buttons render identically (no green/red/dim
distinction).

### `activeTab` (GuiOpenPacket field 5)

| | |
|--|--|
| Wire field | #5 `activeTab` (string) |
| Meaning | Id of the **currently open** tab |
| Client must | Visually distinguish that tab from the others (highlight / selected state) |

`tabsJson` entries use `{id,label}` and may include optional `icon` (item id or texture path — same rules as buttons; **shipped on KaiPath 1.3.22**). Match `activeTab` against the tab’s **unqualified**
key when the server sends keys like `tiers`, or against the full `id` when that is what
`activeTab` contains. LM builders set `activeTab` to the short key (e.g. `home`, `tiers`).

KaiPath **1.3.1** ignores `activeTab`: the active tab is not highlighted.

### GuiFeaturesPacket (C→S) — message 2

Optional capability advertisement. **Backward compatible:** a client that never sends it
is treated as supporting **nothing beyond the 1.3.1 baseline** (dynamic UI, but no
`style` / `activeTab`).

| # | Field | Type | Notes |
|---|--------|------|--------|
| 1 | `featuresJson` | string | JSON **array** of feature ids |

Known optional feature ids:

| Id | Means the client honors… |
|----|--------------------------|
| `style` | Button `style` values above |
| `activeTab` | GuiOpenPacket field 5 highlight |
| `titleAlign` | `layoutJson.titleAlign` (`center` / `left`) |
| `playerModel` | `layoutJson.playerModel` entity preview, including `subject` (`local` or a player UUID) |
| `textInput` | GuiOpenPacket field 11 `inputsJson` text fields + `bindInput` |
| `headerBottom` | `layoutJson.headerBottom` / `tabsUnderTitle` |
| `accent` | `layoutJson.accent` + button/tab `accent` |
| `palette` | Named palette themes (also drives title tint) |
| `sound` | Button `sound` click RL |
| `buttonSkin` | Button `buttonSkin` chrome |
| `frame` | `layoutJson.frame` panel chrome |
| `pagedBook` | Advertise spelling (camelCase) for `inputsJson` **`type=paged_book`** (snake_case on the wire) |
| `portraitFrame` | `playerModel.portraitFrame` enable token (**advertised on 1.3.17**) |
| `fixedFooter` | Button `footer:true` pinned chrome (**shipped on KaiPath 1.3.17**) |
| `combined.forms.v1` | One preview combines the base entity with optional `playerModel.parts.headBones` and `playerModel.parts.form` string ids. The strings are generic (race, group, form, stack). Any mod may send its own ids. A client that lacks the feature still draws the entity and ignores `parts.form`. |
| `icon` | Optional button/tab `icon` (item id or texture path). **Advertised by KaiPath 1.3.22.** A client that omits it is `missingShipped=icon`, not `pendingNext`. |
| `bodyParts` | `playerModel.parts.bodyParts` — explicit pieces (`id`, `source`, `slot`) attached to that same preview. Any mod may send its own ids. A client that lacks the feature still draws the entity and ignores the array. Unknown ids are skipped. **Advertised by KaiPath 1.3.29.** A client that omits it is `missingShipped=bodyParts`, not `pendingNext`. LM sends worn form pieces plus the player's Body Parts Shop pieces; a form preview sends the previewed form's pieces plus the viewer's shop pieces (see [Form preview body parts](#form-preview-body-parts)). |
| `bodyPartsSync` | **Message 3** `GuiModelSyncPacket` — authoritative equipped body-parts state for *world* rendering (outside menus). **Advertised by KaiPath 1.3.31+** (live: 1.5.1). A client that omits it is `missingShipped=bodyPartsSync`. LM only sends message 3 to clients that advertise this id; a client that never registered message 3 must never advertise it (unregistered message id drops the connection). See [`#GuiModelSyncPacket`](#guimodelsyncpacket-s-client--message-3). |

Advertise (KaiPath **1.5.1**, live — eighteen ids; the first fifteen shipped on 1.3.17, `icon` on 1.3.22, `bodyParts` on 1.3.29, `bodyPartsSync` on 1.3.31; see [`KAIPATH_BRIDGE_GAPS.md`](KAIPATH_BRIDGE_GAPS.md)):

```json
["style","activeTab","titleAlign","playerModel","textInput","headerBottom","accent","palette","sound","buttonSkin","frame","pagedBook","portraitFrame","fixedFooter","combined.forms.v1","icon","bodyParts","bodyPartsSync"]
```

LM native client, 4.7.62: message 3 (server to client, `NativePrefsPacket`: skin id, backgrounds, Lite) carries the
player's menu skin; it is sent only to an LM client whose hello listed `menuSkins`, so the protocol string stays "1".
Over the KaiPath bridge a skin never adds a field: Saiyan Royal keeps the 4.7.57 bytes, and another skin only rewrites
color letters at send time (its primary letter as the layout `accent` on menus without a system accent, and Zeno
Omni's text letter, dark aqua, on body lines). Backgrounds are native only.

LM 4.7.66 (Custom menu skin): the custom look still rides message 3. Its skin string is a palette token
(`custom.d.banner.160b0d.e23b3b.f0b429.f6e8e4.3faf55`: dark or light, motif, then panel, primary, trim, text and
confirm, at most 50 characters), so the wire and the protocol string are unchanged; an LM client before 4.7.66 reads
an unknown id and draws Saiyan Royal. A 4.7.66 LM client also lists `customSkin` and `colorWheel` in its hello. Over
the bridge a custom skin only rewrites color letters, as the presets do: the Minecraft letters nearest its primary
and text that read on the dark bridge panel; untouched starting tones keep the Saiyan Royal bytes.

LM 4.7.66 additive, ignorable elements (the bridge never needs them):
- `inputsJson` `type=color_wheel` (`id`, `x`, `y`, `w`, `h`, `target` = a text field id): a hue ring around a
  saturation/value square; a tap fills the target field with `#rrggbb`. KaiPath skips input types it does not know
  (the kit's `LmDynamicScreen` does), and LM sends it only to LM clients that list `colorWheel`, so a bridge page has
  the hex field alone. It is never a reason to route a page.
- Button `args.bindInputs` (`id|id|...`): the LM client copies each listed field into `args.<field id>` on click.
  `args.onEnter: true`: Enter in one of those fields clicks this button. Text field `colorPreview: true`: the LM
  client draws a small square of the typed color. KaiPath keeps reading `bindInput` (one field) and ignores these.

LM 4.7.68 additive, ignorable element (the bridge never needs it):
- layoutJson `pictures` (`line`, `rows`, `side`, `items`): pictures the LM client draws over body rows `line` to
  `line + rows - 1`. `side` 0: they take the full width and the LM client hides those rows' text, which is the
  fallback (the dojo upgrade pages put a text map of the hall there); `side` > 0: they take that many thousandths of
  the width on the right and the rows' text stays. Each item: `c` caption, `a` width/height x 1000, `l` layers
  `[texture, texW, texH, u, v, uW, vH, x, y, w, h]` (texture under `legacymechanics:textures/gui/`, x..h in
  thousandths of the item), `m` marks `[x, y, w, h, rgb]`. LM sends it only to LM clients that list `pictures` in
  their hello, so a bridge page carries the text lines alone; KaiPath ignores unknown layout keys. It is never a
  reason to route a page.

LM 4.7.71 additive, ignorable element (the bridge never needs it):
- layoutJson `breadcrumb`: `[[title, action], ...]`, the main menu first and this page last (its action `""`). The LM
  client draws it in the header strip under the title, each crumb but the last a link that sends its action
  (`nav:hub` or `go:<screen>|<page>`) like a button. LM sends it only to LM clients that list `nav` in their hello and
  only on pages deeper than a system Home; a bridge page never carries it.
- Actions `nav:back` and `go:<screen>|<page>` (the hub Search results). A bridge page's Back is still an ordinary
  `nav:hub`, `open:<system>`, `nav:home` or `page:<id>` (from the page registry, see below), so KaiPath never needs
  to send `nav:back`; if it does, LM treats it as Back to the page's registry parent.

LM native client (channel `legacymechanics:native_ui`, LM 4.7.61): its hello lists the eighteen ids in
`LmNativeProtocol.CLIENT_FEATURES`, plus `combined.forms.v1` when DragonMineZ is installed and `bodyParts`
when DMZUltra's FormParts is installed. With both, Character Services > Preview forms (a made-up figure in a
form) opens natively; without them it falls back to KaiPath as before.

`icon` is no longer pending. Stock 1.3.17 stops before it and is reported as a shipped-client gap. The reference kit (`tools/ultra-gui-kit/`) also advertises `"bodyParts"` after `icon`, and official KaiPath 1.3.29 does too. A missing `bodyParts` advertisement (pre-1.3.29 clients) is now a shipped-client warning (`missingShipped=bodyParts`). Clients that never advertise `bodyParts` still draw the base entity.

**Spelling split:** GuiFeatures advertise uses camelCase **`pagedBook`**; the widget `type` string is snake_case **`paged_book`**.

**When to send:** after login (`ClientPlayerNetworkEvent.LoggingIn`) on every registered
`<modid>:gui` channel, and again on each `GuiOpenPacket` (cheap; covers a login send the server
missed). A send at client setup does nothing: there is no server connection yet, and
`isRemotePresent` is false. Extra ids are ignored. Extra wire fields after #1 are ignored.

The client's advertisement reaches the server a moment **after** the server's own login event.
LM ≥ **4.7.8** therefore checks about **10 seconds after login**: a player whose client still has
not advertised is reported then (`context=login+10s`); an advertisement that arrives is checked
when it arrives (`context=GuiFeaturesPacket`). Before 4.7.8 LM checked at the login event itself
and reported every KaiPath player as a gap, even ones whose full advertisement arrived a moment
later.

LM logs a **warning** when a player’s feature set lacks expected optionals, naming:

- player
- KaiPath version if known
- missing features
- player-visible impact (e.g. “all buttons render identically…” / “active tab is not highlighted”)

`/lm admin guitest` includes the reported features in staff chat and the open packet body.

### GuiModelSyncPacket (S→C) — message 3

Authoritative sync of a player's equipped body parts for **world rendering** (the model the
player walks around with), as opposed to the menu preview in `layoutJson.playerModel.parts`.
LM ≥ **4.6.209** sends it; KaiPath **1.3.31+** receives it (live: 1.5.1). Any mod can send it on
its own `<modid>:gui` channel with the same schema.

| | |
|--|--|
| Wire id | `<modid>:gui` message **3** (`UltraGuiProtocol.MSG_MODEL_SYNC`) |
| Direction | server → client |
| Feature gate | **Only sent to clients that advertised `bodyPartsSync`** via message 2. Clients that never registered message 3 (KaiPath ≤ 1.3.29) must not advertise it — an unregistered message id aborts the connection. `LmGuiNetwork.supportsModelSync` / `sendModelSync` enforce this server-side. |
| Trigger: login | Once per session, ~40 ticks after the client's first `bodyPartsSync` advertisement (deferred so DMZ character data — race tail, forms — has loaded). Covers the initial state **plus a backfill**: every other online player's snapshot is sent to the new viewer, because their track-start events fired before the advertisement reached the server and were gated off. |
| Trigger: equip/unequip | Every Body Parts Shop change (`unlock`/`toggle`/`clear`) and every head-bone equip change — sent right after the server persists the change. |
| Trigger: track start | When a player starts seeing another (`PlayerEvent.StartTracking`): login into range, respawn, dimension change, walking back into range. `reason: track`, sent **to that tracker only** — re-broadcasting would spam every other viewer. |
| Trigger: logout | Client drops its cached state for the player on disconnect (state is per-session; the next login re-syncs). |
| Delivery | Equip/login sends go to the owner and to every player in the owner's world whose client advertised `bodyPartsSync`, **one gated send per recipient** (LM ≥ 4.7.10; before, a blanket `TRACKING_ENTITY_AND_SELF` broadcast also reached trackers that never registered message 3). Each snapshot carries `subject uuid:<owner-uuid>`, so every receiver binds it to the owner's entity; a receiver out of range just caches it. The track-start trigger and the login backfill are single-viewer sends. The login sync is marked done only once it was sent, so a skipped attempt is retried on the client's next advertisement. |
| Size | `partsJson` ≤ **8192** chars: KaiPath 1.5.1 rejects a longer snapshot (`DecoderException`, which drops the connection). Every shop piece plus the largest form is about 7,000 chars. An oversized payload drops `headBones`, `form`, `extras`, `colors`, then other fields; the equipped `bodyParts` are kept (LM ≥ 4.7.10 never sends an empty array for a player who has pieces). |
| Server-authoritative | The client **replaces** (never merges) its cached parts for the named `subject` **on that channel** with each received snapshot. An empty `bodyParts` array clears all of that channel's extra pieces. No client-side guessing. A uuid subject that resolves to the receiver itself feeds its local state. |
| Several mods | Each `<modid>:gui` channel owns its own snapshot per subject, so two mods syncing pieces for one player never wipe each other. The world render shows the union in the order channels first synced: the single-tail rule holds across channels (the first channel's tail wins), `suppressNaturalTail` holds if any channel sets it, and `colors` come from the first channel that sends them. With one channel this is exactly that channel's snapshot. |

Wire format (append-compatible — unknown trailing fields ignored):

| # | Field | Type | Notes |
|---|--------|------|--------|
| 1 | `partsJson` | string | The playerModel **parts object** — byte-identical schema to `layoutJson.playerModel.parts` (see [playerModel parts schema](#4-layout-json)). Always valid JSON, ≤ 8192 chars (oversized payloads drop `headBones`, then `form`, then degrade to a minimal empty-parts object — never a mid-JSON cut; the degraded object **keeps the original `subject`**, or an observer would clear its own parts on a broadcast). |
| 2 | `reason` | string | Trigger token: `login` / `equip` / `unequip` / `clear` / `track`. **Diagnostics only** — rendering must not depend on it. |

`partsJson` field reference (same as the menu preview's `parts` — menu and world rendering
read identical data):

| Field | Type | Meaning |
|-------|------|---------|
| `schema` | int | Parts schema version (`1`) |
| `subject` | string | **`uuid:<owner-uuid>`** on this message — the sync is broadcast to the owner and every tracker, so each receiver binds the snapshot to the owner's entity (a `local` subject would draw the owner's parts on every observer). A receiver whose own UUID matches the subject treats it as its own state. The menu preview (`layoutJson.playerModel.parts`) still uses `local` / bare UUID as documented below. |
| `headBones` | object? | `{token, pieces[]}` DMZUltra head-bone state; absent when none |
| `form` | object? | `{race, group, form, stackGroup, stackForm}` worn-form identity; absent in base |
| `bodyParts` | array | Explicit pieces `{id, source, slot}` — **always present** (empty array = no extras). Slot ids: `tail`, `wings`, `horns`, `ears`, `extra_arms`, `body`. LM guarantees the **single-tail rule**: the array never carries two `tail`-slot entries — a form tail beats a shop tail, and the natural `saiyan_tail` is only sent when no other tail slot is occupied. |
| `suppressNaturalTail` | bool | **Always present.** The resolved `bodyParts` carries a *chosen* tail piece (any `tail`-slot entry whose id is not `saiyan_tail`), so the client must hide the natural race tail. The single-tail rule only dedupes **inside** the array, but the race tail is not drawn from it at all — it is the player model's own bones (`tail1` / `tail1m` in DMZ, shown from `isHasSaiyanTail()`), so a shop tail otherwise renders *alongside* it as two tails. Goes back to `false` the moment the piece is unequipped, and the natural tail then renders exactly as before. |
| `colors` | object? | Explicit model colors — see [playerModel.parts.colors](#playermodelpartscolors). Prefer these over a reflective `FormParts$Look` read, which comes back gray for a **remote** player. |
| `extras` | array | Open extension slot — always present, iterate without null checks |

Sample payload (Saiyan with the natural tail, no shop pieces, base form):

```json
{"schema":1,"subject":"uuid:0f8b4c1e-9a2d-4e6f-8c3a-1b2d3e4f5a6b","bodyParts":[{"id":"saiyan_tail","source":"dmzultra","slot":"tail"}],"suppressNaturalTail":false,"colors":{"skin":16777215,"second":16777215,"hair":2105380,"own":4870248,"trim":15320170,"horn":15722191,"light":16777215},"extras":[]}
```

Same player, now wearing a shop tail. `bodyParts` names only the shop piece (single-tail
rule), and `suppressNaturalTail` is what tells the client to stop drawing the natural one —
without it this player shows two tails, because the race tail is never in the array to
dedupe against:

```json
{"schema":1,"subject":"uuid:0f8b4c1e-9a2d-4e6f-8c3a-1b2d3e4f5a6b","bodyParts":[{"id":"tail_lion","source":"dmzultra","slot":"tail"}],"suppressNaturalTail":true,"extras":[]}
```

After `/bodyparts clear` the server sends the authoritative empty state:

```json
{"schema":1,"subject":"uuid:0f8b4c1e-9a2d-4e6f-8c3a-1b2d3e4f5a6b","bodyParts":[],"suppressNaturalTail":false,"extras":[]}
```

Client contract (JLDK):

1. Advertise `bodyPartsSync` in `GuiFeaturesPacket` **only** if message 3 is registered.
2. On receive: parse `partsJson` with the existing parts pipeline (`BodyPartWire` /
   `BodyPartPreview`) and **replace** the cached world-render parts **for the player named
   by `subject`, on the channel it arrived on** (`BodyPartPreview.applySync(channelId, …)`) —
   `uuid:<id>` keys the cache by that player; when the id is the receiver's own UUID, feed the
   local state too (the server broadcasts one payload to owner + trackers). Render the
   combination of every channel's snapshot for that player (see "Several mods" above).
3. Apply to the world model via the same merge used by `FormPartsPreviewMixin`
   (`FormParts.of` + cached meshes) — the menu preview path is unchanged. When `colors` is
   present, **prefer its values over the reflective `FormParts$Look` read**: for a remote
   player that read resolves against the observer's own capability data and comes back gray
   (`0x808080` matches none of the fallbacks).
4. **When `suppressNaturalTail` is `true` and the entity still has the natural race tail,
   hide the race bones (`tail1` / `tail1m`) so only the chosen piece renders.** The two are
   drawn by different systems — the chosen piece is a `part.<mesh>` bone in the FormParts
   look, the race tail is the model's own bones — so `bodyParts` alone cannot reconcile them.
   Re-evaluate per frame from the cached snapshot: unset, unequipped, or absent (an older
   server) must all leave the natural tail rendering untouched. The kit does this in
   `RaceTailSuppressMixin`, which re-hides the bones after DMZ's bone-visibility pass and is
   skipped when DMZ is absent. Also drop `tail_fur` from the look before unioning the chosen
   pieces, so the FormParts path cannot re-add it.
5. Drop the cache on disconnect / dimension change reset if you key by session.

---

## For other mod developers

### 1. Channel naming

```java
new ResourceLocation(YOUR_MOD_ID, "gui")  // → "mymod:gui"
```

Protocol `"1"`. Message 0 open, 1 action, 2 features (optional).

KaiPath discovers partner mods. It always seeds `legacymechanics`, then:

1. Every mod Forge loaded on the client that contains `META-INF/kaipath-ultra.txt` (jar-in-jar and dev mods included; `mods/` is also scanned). The first non-comment line is the Forge mod id. An empty marker falls back to `modId` in `META-INF/mods.toml`.
2. Extra ids in `config/kaipath-ultra-partners.txt` (one id per line, `#` comments).
3. **Announced by the server** (kit, not yet in an official KaiPath): a server-only mod has no jar on the
   client, so it sends one custom payload on the fixed channel `kaipath:partners` at login. The payload is
   `FriendlyByteBuf.writeUtf(modId)` (VarInt byte length, UTF-8), one per mod id
   (`UltraGuiAnnounce.payload`). KaiPath then reads that mod's `<modid>:gui` packets directly for the
   session (one unsigned byte `SimpleChannel` message index, then the message, exactly what the partner's
   Forge channel sends) and sends clicks and the features advertise back the same way. The partner's
   channel needs no change, but its client-acceptance predicate must accept a client without it
   (`remote -> true`). Clients without KaiPath drop the unknown payload.

A new server mod does not need a KaiPath release. Copy [`tools/ultra-gui-kit/server/META-INF/kaipath-ultra.txt.example`](../tools/ultra-gui-kit/server/META-INF/kaipath-ultra.txt.example) into your jar as `META-INF/kaipath-ultra.txt`
when your mod is also installed on clients, and send the announce when it is server-only.

**One channel per name per game.** Where KaiPath runs (any game with a client: singleplayer, a LAN host, a
client with your mod installed), KaiPath owns `<modid>:gui`. Registering it there too crashes the game at
startup. Link instead (kit `UltraGuiLink`, reflection, no compile dependency): `link(modId, onAction,
onFeatures)` returns true when KaiPath owns the channel, and you send with `sendOpen(modId, player, bytes)`
(your codec's bytes). It returns false on a dedicated server (KaiPath is installed there for `kaipath:main`
but owns no partner channels): register your own channel then.

### 2. GuiOpenPacket (S→C) — 11 fields

| # | Field | Type | Notes |
|---|--------|------|--------|
| 1 | `screenId` | string | Any string (not a whitelist) |
| 2 | `title` | string | May include `§` colors |
| 3 | `pageId` | string | Page within the system |
| 4 | `tabsJson` | string | JSON array of `{id,label}` |
| 5 | `activeTab` | string | **Active tab key — client must highlight** |
| 6 | `linesJson` | string | JSON array of body lines |
| 7 | `buttonsJson` | string | JSON array of button objects (incl. **style**) |
| 8 | `panelWidth` | varint | Default **350** |
| 9 | `panelHeight` | varint | Default **300** (grows toward **420** when needed) |
| 10 | `layoutJson` | string | JSON object (panel + body/button metrics + optional `playerModel`) |
| 11 | `inputsJson` | string | JSON array of input elements (`type=text` / `type=paged_book`; LM-native `type=color_wheel`, 4.7.66, skip it); default `[]` |

Missing trailing fields → defaults. Bytes after the last understood field ignored.

### 3. GuiActionPacket (C→S) — 3 fields

| # | Field | Type | Notes |
|---|--------|------|--------|
| 1 | `screenId` | string | Echo open `screenId` verbatim |
| 2 | `actionId` | string | Echo button/tab/input `id` verbatim |
| 3 | `argsJson` | string | Echo button `args` (+ `value` when submitting a text field) |

#### `inputsJson` (field 11)

```json
[{
  "id": "@config:input:difficulty|some.path",
  "type": "text",
  "x": 16, "y": 200, "w": 318, "h": 18,
  "value": "current",
  "placeholder": "Type a value…",
  "maxLength": 128,
  "args": { "screen": "config", "page": "detail:…", "system": "config" }
}]
```

| `type` | Status | Notes |
|--------|--------|-------|
| `text` | **Shipped** (LM 4.6.108+) | Config TEXT / NUMBER / ENUM detail editors |
| `paged_book` | **Shipped** (LM 4.6.153+ / KaiPath 1.3.13+) | Multi-page book widget. Advertise feature id is **`pagedBook`**. Shape: `{ "id", "type":"paged_book", "x","y","w","h", "pages":[{"title","lines":[…]}], "page":0, "args" }` |
| `toggle` | Reserved | Not on wire yet — BOOLEAN uses styled buttons |
| `slider` | Reserved | Not on wire yet — see [`KAIPATH_BRIDGE_GAPS.md`](KAIPATH_BRIDGE_GAPS.md) |

Buttons that apply a field include `args.bindInput` set to that input’s `id`. On click (or
Enter in the field), the client must set `args.value` to the typed string before sending
`GuiActionPacket`.

**UTF-8:** All GuiOpen string fields (title, lines, labels, placeholders, …) are encoded and
decoded by LM with explicit `StandardCharsets.UTF_8`. Clients must decode the same way;
platform-default charset causes mojibake on accents (é/à).

### 4. Layout JSON

```json
{
  "panelWidth": 350,
  "panelHeight": 300,
  "width": 350,
  "height": 300,
  "center": true,
  "margin": 10,
  "titleAlign": "center",
  "tabsUnderTitle": true,
  "headerBottom": 28,
  "accent": "c",
  "frame": "legacymechanics:panel",
  "lineHeight": 16,
  "lineGap": 8,
  "bodyTop": 42,
  "bodyPad": 10,
  "bodyMaxHeight": 140,
  "scrollBody": true,
  "buttonPad": 8,
  "buttonGap": 6,
  "buttonMinWidth": 80,
  "buttonHeight": 18,
  "playerModel": {
    "x": 248,
    "y": 60,
    "width": 86,
    "height": 120,
    "scale": 1.0,
    "rotate": true,
    "subject": "local",
    "parts": {
      "schema": 1,
      "subject": "local",
      "headBones": {
        "token": "hair+ears1+horns2",
        "pieces": ["hair", "ears1", "horns2"]
      },
      "form": {
        "race": "saiyan",
        "group": "super_saiyan",
        "form": "ssj",
        "stackGroup": "",
        "stackForm": ""
      },
      "bodyParts": [
        { "id": "saiyan_tail", "source": "dmzultra", "slot": "tail" }
      ],
      "extras": []
    }
  }
}
```

Panel at `((screenW - panelWidth) / 2, (screenH - panelHeight) / 2)` when `center` is true;
honor `margin`. Button `x`/`y` are panel-relative.

#### Centered menus (LM 4.7.55)

Every LM player menu (Hub, Staff Admin, Difficulty, Rival, Sparring and the Weights shop,
Prestige, Character Services, Progression, Skill Check) is a **centered panel sized to its
page**, in GUI pixels: `center` **true**, `margin` **10**, no `fillScreen` and no design box.
LM 4.7.52-4.7.54 sent them with `fillScreen` over a 426x240 box, which filled the window; 4.7.55
went back to the centered look.

- **Width:** **426** (LM 4.7.57; 4.7.55-4.7.56 used 350), with or without a player model; wider only when the tab row,
  the title or a row of 80 px buttons needs it, never over **460** (1080p at GUI scale 4 is
  480x270, less the margin on each side).
- **Height:** the header, the whole body text (`scrollBody` **false**, `bodyMaxHeight` is its full
  height), the rows, the footer row, **6** px, then KaiPath's **28** px Close band. A short page
  gets a small panel and a long page a tall one.
- **Nothing is pinned.** Back / Main menu are sent as a normal last row, **without**
  `footer:true`. KaiPath 1.5.6 caps the panel at the window less its margin and scrolls
  everything in its content band (body, rows and that footer row together), so at GUI scale 3
  and 4 the footer is always reachable and is never pinned off-screen. Only KaiPath's own Close
  button stays in the bottom band.
- **The model preview is pinned** to the panel by KaiPath while the page scrolls, so LM keeps
  every row left of it, and the model column (box and spin toggle) ends by y **195**, inside the
  smallest panel's scroll area (`250 - 28 = 222`). On a page taller than **250** (it scrolls at 1080p GUI
  scale 4) the spin toggle joins the left rows above the footer, so it never scrolls behind the model.
- Menu metrics (LM 4.7.57): buttons **16** tall, **6** px apart; body lines **11 + 2**, pad **6**; tabs at
  y **28**; content from y **46** with tabs, **42** without; content **10** px from each side;
  footer row **6** px under the content, Back on the left, Main menu ending **10** px from the
  right edge.
- The model preview sits on the right (`ModelPreview.MENU_STANDARD` 330,46 86x120 and
  `MENU_FORMS` 317,46 99x128 in a 426-wide menu; a wider menu moves them right).

LM builders still lay out on the legacy 350-wide grid; `UltraScreenSpec.fitMenu()` reflows that
into the panel when the packet is built (columns widened to the content width, rows packed under
the body). The wire is unchanged: no new keys, protocol `"1"`.

```json
"center": true,
"margin": 10,
"panelWidth": 350,
"panelHeight": 214,
"scrollBody": false
```

#### Fullscreen design box (staff config editor)

Only the staff config editor sets `fillScreen` (its own 426x240 layout with a **148** px
category rail). `designWidth` and `designHeight` are the coordinate space the server laid out.
Scale every button and input `x`/`y`/`w`/`h`, the `playerModel` rectangle, and the header/body
metrics from that box onto the panel after it has been inset by `margin`. `panelWidth` and
`panelHeight` are a separate clamp request (**1920x1080**), with `margin` **0** and `center`
**false**; clients that do not know `fillScreen` clamp that rectangle to the window.

```json
"fillScreen": true,
"panelWidth": 1920,
"panelHeight": 1080,
"margin": 0,
"center": false,
"designWidth": 426,
"designHeight": 240
```

#### `refreshOnly` (LM 4.8.6)

A page the server re-sends on its own, not because the player clicked (LM 4.8.6: the Spar Board when a post leaves
it), carries `"refreshOnly": true`. The server cannot tell whether the player still has the menu open, so the client
draws such a packet **only over the same page**: the screen showing now has the same `screenId` and the same page id
apart from a trailing `:<digits>` page index (a board page that emptied comes back as the last page). With no menu
open, or another page open, the client drops the packet; it never opens a menu. Packets without the key behave as
always. LM's own client does this in `LmClient.open` (`MenuRefresh.keep`); the kit's `LmScreens.open` does the same.

```json
"refreshOnly": true
```

#### Shared body / button metrics

| Field | Meaning |
|-------|---------|
| `titleAlign` | **`center`** (LM default) or `left` — **must** position the title; do not assume left |
| `tabsUnderTitle` | When `true`, LM placed tab controls as regular buttons under the header (not KaiPath's native title-chrome tab strip). Honor `headerBottom`. |
| `headerBottom` | **Panel-relative Y where client header chrome must end.** Title text + yellow divider stay **strictly above** this line. When `tabsUnderTitle` is true, LM places the tab row at this Y (default **28**); when false, default **42** (`bodyTop`). This is the geometry contract that keeps tabs under the yellow divider. |
| `accent` | Optional single-letter Minecraft color code (`c`, `5`, `6`, `b`, `a`, `e`, `4`, …) for **system accent**. Paint the title (and `activeTab` highlight) with this color. Do **not** expect section-sign in the title string — titles stay plain ASCII to avoid mojibake. Omit or ignore when blank. |
| `palette` | Optional named theme (`red`, `gold`, `aqua`, …). When set, overrides accent for title tint. |
| `frame` | Optional RL (`ns:path`). Non-empty valid RL **enables** framed panel chrome (tinted border). LM emits `legacymechanics:panel`. No texture bind from the RL. |
| `lineHeight` | Body line height in GUI pixels (do **not** squeeze below this) |
| `lineGap` | Extra gap between body lines |
| `bodyTop` | Panel-relative Y where the body/scroll region starts |
| `bodyPad` | Vertical padding inside the body scroll region |
| `bodyMaxHeight` | Vertical room for body text inside the panel (grows with `panelHeight`) |
| `scrollBody` | When `true`, long body content **scrolls** instead of compressing |
| `buttonPad` | Horizontal padding inside buttons (default **8**) |
| `buttonGap` | Vertical gap between button rows |
| `buttonMinWidth` | Minimum button width (**80**) — never shrink for long labels |
| `buttonHeight` | Standard button height |

#### Chrome RL fallback (KaiPath 1.3.13, verified)

These fields look like asset ids but KaiPath treats most as **enable tokens**:

| Field | Client behavior without the named asset / without DMZUltra |
|-------|------------------------------------------------------------|
| `sound` | Registry lookup; missing → **silent no-op** (no exception) |
| `buttonSkin` | Valid `ns:path` → boolean skin paint (GuiGraphics tint outline) |
| `frame` | Valid `ns:path` → boolean panel border paint |
| `portraitFrame` | Valid `ns:path` → boolean preview border paint |

LM therefore uses vanilla sound + `legacymechanics:` enable tokens so a KaiPath-only client never depends on DMZUltra being installed. (Server-side `mods/kaipath-*.jar` does not affect client rendering.)

#### Client-internal (not LM wire fields) — adoption eval post-4.6.153

KaiPath 1.3.13 computes these locally — **do not send** them from the server:

| Client field | Derived from | Adopt as LM wire? |
|--------------|--------------|-------------------|
| `titleTint` | `layoutJson.palette` / `layoutJson.accent` via `UltraBridgeChrome.tint` | **No** — already covered by `accent`/`palette` |
| `contentTop` | Panel Y + cursor after header/tabs | **No** — covered by `headerBottom` / `bodyTop` |
| `contentBottom` | Client band above pinned footer (1.3.17+) | **No** — derived from `footer:true` / `fixedFooter`, not a server wire field |
| `contentScroll` | Mouse-wheel offset inside the content band | **No** — client scroll state |
| `contentScale` | Superseded by `fillScreen` + `designWidth`/`designHeight` — the client derives `scale = panel / design` | **No** — **deprecated**: zero references jar-wide in KaiPath **1.3.31**; LM never sent it. Residual handling may be removed. |

LM already emits the geometry contract as `headerBottom`, `bodyTop`, `bodyMaxHeight`, `scrollBody`, and button `footer:true`. Adopting `contentTop`/`contentBottom`/`contentScroll` as wire fields would fight packing and duplicate the footer pin. KaiPath **1.3.17** honors `footer:true` / `fixedFooter` so the content band sits above the pinned footer.

Buttons carry per-button `pad` (same default) and optional **`accent`** for active-tab /
hub-tile highlight. LM does **not** emit per-button `palette` or `tint` — buttons use
KaiPath default chrome. Per-system color stays on **`layoutJson.palette`** (panel frame /
title). Labels stay plain ASCII. Overlong labels truncate with ASCII `...`; pages scroll
rather than squeezing buttons.

**System accent map (LM example — replace with your own letters):** Difficulty `c` · Rival `f` ·
Sparring `4` · Prestige `b` · Character `a` · Skill Check `e` · Staff Admin `4`. Main hub
omits `accent` (shared gold title chrome). Another mod picks its own letters; the protocol
only requires a single Minecraft color code.

#### `playerModel` (optional, client-rendered)

| Field | Type | Notes |
|-------|------|-------|
| `x`, `y` | number | Panel-relative origin |
| `width`, `height` | number | Bounds for the preview |
| `scale` | number | Entity scale (default `1.0`) |
| `rotate` | boolean | Slow turntable when `true`. `false` = front-facing: the character's front toward the viewer, never the back or a stale angle (contract since LM 4.7.60; kit `PreviewFacing`) |
| `subject` | string | Who to draw. **`local`** (or omitted) is the player who has the screen open. Another player is their UUID (`550e8400-e29b-41d4-a716-446655440000`) or the same id as **`uuid:<uuid>`**. Any mod may set this. The client draws that player's model, skin, and synced parts. It must not substitute the viewer when the UUID is someone else. |
| `portraitFrame` | string | Optional RL; non-empty valid RL enables preview frame chrome. LM omits this so the model has no border. Advertised + honored on KaiPath **1.3.17**. |
| `parts` | object | Optional cosmetics snapshot for that subject — see below |

**Backward compatible:** clients that do not know `playerModel` ignore it; the rest of the
layout still works. Clients that draw `playerModel` but do not know `subject` keep drawing
the local player. KaiPath **1.3.20** honors `subject` for every partner mod on the bridge,
not only LegacyMechanics. The server declares position, size, who to draw, and (when
present) equipped custom parts. Screen builders opt in per screen (LM Character Services
uses it; others default off).

##### `playerModel.parts` (optional, schema 1)

Any mod may send this so the client can draw extra pieces on the same preview. Omit the
whole `parts` object when nothing extra is equipped. Clients that only honor bounds still
work; unknown sub-fields are ignored.

**LM example — replace with your own.** The `headBones` shape, the form ids, and the
`saiyan_tail` entry below are how LegacyMechanics fills the generic fields from DMZ.
Another mod omits `headBones` and sends its own `bodyParts` ids (any `source` mod id).
Do not treat those DMZ names as required protocol.

##### `combined.forms.v1`

Advertising `combined.forms.v1` means the client draws **one** preview that combines:

1. the base entity,
2. optional `parts.headBones`,
3. optional `parts.form` string ids (`race`, `group`, `form`, `stackGroup`, `stackForm`).

The strings are generic. LM fills them from DMZ transformations; another mod sends its own
ids. A client that does not advertise the feature still draws the entity and ignores
`parts.form`. This is not a second storage map and not a DMZ-only channel.

| Field | Type | Required | Notes |
|-------|------|----------|-------|
| `schema` | number | yes | **`1`** for this document. Bump only on breaking shape changes. |
| `subject` | string | no | Same token as top-level `playerModel.subject`. Use it when the cosmetics snapshot and the render target travel together. Top-level `subject` wins when both are set. **`local`** is the viewing player. A UUID or **`uuid:<uuid>`** is another player. Message 3 (world sync) always ships `uuid:<owner-uuid>`. |
| `headBones` | object | no | Equipped DMZ `activeHeadBone` cosmetics. Omit when empty. |
| `headBones.token` | string | yes* | Authoritative DMZ token (`+`-joined). Same string DMZ stores on the character. |
| `headBones.pieces` | string[] | yes* | Atomic bone ids split from the token (stable shop order when known). Prefer this list when iterating geo bones. |
| `form` | object | no | Worn identity string ids. LM fills these from DMZ so a client can attach form pieces. Another mod sends its own ids. Omit when fully base. |
| `form.race` | string | no | Race id (lowercase), e.g. `saiyan`. |
| `form.group` | string | no | Active form group. |
| `form.form` | string | no | Active form name. |
| `form.stackGroup` | string | no | Stack form group (empty when none). |
| `form.stackForm` | string | no | Stack form name (empty when none). |
| `bodyParts` | array | no | Explicit pieces to attach. Omit when empty. Each entry is `{ "id", "source", "slot" }`. See below. |
| `colors` | object | no | Explicit model colors. Omit only when unknown. See [playerModel.parts.colors](#playermodelpartscolors). |
| `extras` | array | no | Open extension list. Each entry is `{ "kind": string, "id": string, … }`. Unknown `kind` values **must** be ignored. LM currently sends `[]`. |

##### `playerModel.parts.colors`

Per-category model colors as **packed RGB ints** (`0xRRGGBB`, decimal on the wire). LM
emits this on message 3 (world sync) so every observer renders the owner with the same
colors the owner sees. **Coordinate key names with JLDK — do not rename without a
protocol bump:** the keys mirror the DMZUltra accessor names (`FormParts$Look` /
`FormParts$Design`), so a client maps them 1:1.

| Key | Source | Fallback when absent |
|-----|--------|----------------------|
| `skin` | Active-form `bodyColor1` override, else the character's body color | white `16777215` |
| `second` | Active-form `bodyColor2` override, else the character's second body color | computed `skin` |
| `hair` | Active-form `hairColor` override, else the character's hair color | `2105380` (`0x202024`) |
| `own` | Player shop override, else form-constant design color (DMZUltra design table key `a`) | base palette `skin` |
| `trim` | Player shop override, else form-constant design color (key `b`) | base palette `second` |
| `horn` | Player shop override, else form-constant design color (key `c`) | base palette `hair` |
| `light` | Player shop override, else form-constant design color (key `g`) | base palette `second` |

`skin`/`second`/`hair` mirror DMZUltra `FormParts.of` byte-for-byte (same override chain
and fallbacks). Since LM 4.6.223 `own`/`trim`/`horn`/`light` resolve **per key**: a
per-player body-parts-shop override (picked on Character Services > Body parts >
Part colors) wins in every form — ultras included — else the form-constant design color
from the shipped `designs` map (keyed `race/group/form`) while the form has one, else the
base-form palette (`own`=skin, `trim`=second, `horn`=hair, `light`=second). The four keys
are now always present once the character is known; the client rule below is unchanged.
A cape samples one of these channels, so it follows the same resolution with no special
case.

Client rule: for each key **present** in `colors`, use it; for keys absent, fall back to
the reflective `FormParts$Look` / `FormParts$Design` read as before. `colors` never
replaces the parts pipeline — it only overrides the color inputs.

##### `playerModel.parts.bodyParts`

Any mod may send this array. The client attaches each known piece to the same preview
entity. `form` stays on the wire for older clients that only understand form string ids.

| Field | Type | Required | Notes |
|-------|------|----------|-------|
| `id` | string | yes | Piece id in the `source` mod's catalog. Not an LM-only token. |
| `source` | string | yes | Mod id that owns the model (`dmzultra`, `myshop`, …). |
| `slot` | string | yes | Where it anchors. Standard slots: `tail`, `wings`, `horns`, `ears`, `extra_arms`. Other values (including `body`) still attach by `id` when the catalog knows the piece. |

Example (LM — a Saiyan who still has the race tail):

```json
{ "id": "saiyan_tail", "source": "dmzultra", "slot": "tail" }
```

Wings use the same shape with the catalog piece id, for example
`{ "id": "wings_feather", "source": "dmzultra", "slot": "wings" }`.

**Client rules:**

- When `source` is `dmzultra` and that mod is installed, load its FormParts catalog
  (`assets/dmzultra/form_parts/forms.json`) and the model
  `dmzultra:geo/entity/form_parts.geo.json`. Bones are named `part.<id>`.
- `saiyan_tail` is the race tail. Its DMZUltra mesh is `tail_fur` (`part.tail_fur`).
  If the preview entity already draws that race tail from its own character, do not
  stack a second one.
- Another mod's ids resolve the same way against `assets/<source>/form_parts/forms.json`
  when that mod is installed. Ids that are not in the loaded catalog are skipped.
- If the source mod is absent, or every id is unknown, draw the base entity and do not
  throw. `form` is unchanged.

\* When `headBones` is present, both `token` and `pieces` are required. `pieces` may be empty
only if `token` is empty (do not send `headBones` in that case).

**Client render contract (JLDK):**

1. Resolve `playerModel.subject` (else `parts.subject`, else `local`). Draw that player inside
   `x/y/width/height` at `scale`, with turntable when `rotate` is true. Use the tracked player
   when the client has them, so their skin and synced parts render. If they are not loaded,
   draw a remote player from their tab-list profile so the skin still loads. Do not draw the
   viewer in place of a different UUID.
2. If `parts.headBones` is present, apply those pieces. LM's example is DMZ
   `activeHeadBone` (split `token` on `+`, or iterate `pieces`). Other mods replace or omit
   this object.
3. If `parts.form` is present **and** the client advertises `combined.forms.v1`, draw those
   form string ids on the same preview. LM resolves them through DMZUltra FormParts; another
   mod resolves its own catalog. Missing the feature: skip `parts.form`.
4. If `parts.bodyParts` is present **and** the client advertises `bodyParts`, attach each
   entry whose `source` catalog contains that `id`. Skip unknown ids and missing source
   mods. Do not replace the base entity when the array is empty or fully unknown.
5. If `parts.colors` is present, use each key it carries (`skin`, `second`, `hair`, `own`,
   `trim`, `horn`, `light`) in place of the reflective `FormParts$Look` / `Design` value —
   this is the gray-parts fix; a remote player's reflective read comes back `0x808080`.
   Keys the object omits keep the reflective fallback.
6. Iterate `parts.extras`; skip unknown `kind`s.
7. If `parts` is missing entirely, draw the local player with whatever the client already
   knows from entity sync (no server cosmetics hint).

**`extras` entry shape (forward-compatible):**

```json
{ "kind": "dmzultra.formPart", "id": "example_accessory", "meta": {} }
```

| Field | Type | Notes |
|-------|------|-------|
| `kind` | string | Namespaced role (`dmz.headBone` is redundant with `headBones`; prefer the typed object). |
| `id` | string | Piece id within that kind. |
| `meta` | object | Optional opaque bag (tint, slot, …). Ignore unknown keys. |

LM server helper: `PlayerModelParts.snapshot(ServerPlayer)` → Gson object attached under
`playerModel.parts`.

### 5. Action verb contract (recommended)

Optional `@<screen>:` prefix, then bare id or `open:` / `do:` / `tab:` / `nav:` / `page:`.
Client never validates action ids — echo verbatim.

LM enforces this at packet **build** time via `UltraScreenIds.requireValidActionId`
(malformed ids never reach the client).

### 6. Hello world

```java
String buttons = "["
    + "{\"id\":\"@myshop:do:ping\",\"label\":\"§aPing\","
    + "\"style\":\"confirm\",\"x\":20,\"y\":80,\"w\":150,\"h\":18,"
    + "\"pad\":8,\"args\":{\"screen\":\"hello\",\"page\":\"main\"}}"
    + "]";
GuiOpenPacket open = new GuiOpenPacket(
    "hello", "§6My Shop", "main",
    "[{\"id\":\"home\",\"label\":\"Home\"}]",
    "home",
    "[\"Welcome.\"]",
    buttons, 350, 300,
    "{\"center\":true,\"margin\":10,\"titleAlign\":\"center\",\"lineHeight\":16,\"lineGap\":8,"
        + "\"bodyTop\":42,\"bodyPad\":10,\"bodyMaxHeight\":140,\"scrollBody\":true,"
        + "\"buttonPad\":8,\"buttonGap\":6,\"buttonMinWidth\":80,\"buttonHeight\":18}");
CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), open);
```

Client: `UltraGuiConsumerRegistry.registerClientChannel("mymod")` then send
`GuiFeaturesPacket` with `["style","activeTab","titleAlign","playerModel"]` once
implemented.

---

## Shared channel convention (KaiPath)

| Rule | Detail |
|------|--------|
| Format | `<modid>:gui` |
| Registry key | Full channel id |
| Multi-mod | Clicks return on the channel that opened the screen |
| Protocol | `"1"` |
| Discovery | Seed, jar marker, client config, or the server's `kaipath:partners` announce |
| Same game | KaiPath owns the channel; partners link (`UltraGuiLink`) instead of registering it |

---

## LegacyMechanics notes

**LM 4.7.58:** players who also run the LM client get LM menus on LM's own channel
(`legacymechanics:native_ui`, see [`LM_CLIENT.md`](LM_CLIENT.md)) and KaiPath receives no LM menu
for them, except a menu the LM client cannot fully draw. Everyone else is unchanged on this bridge.

LM channel: `legacymechanics:gui`. Startup aborts on catalog errors or encode/decode
round-trip failure (including **style** / **activeTab** survival and `GuiFeaturesPacket`).

With KaiPath **1.3.1+** dynamic-any screen ids, hub wire shim is off
(`UltraScreenIds.KAIPATH_DYNAMIC_ANY_SCREEN_ID`).

Smoke: `/lm admin guitest` → reports client features → click **Ping server**.

### Made-up preview figures (LM 4.7.48)

LM's **Preview forms** page (Character Services) and the rival profile's "you" view send
`subject uuid:<id>` for a made-up player (one fixed id per viewer) plus a schema-1 `form`, so
KaiPath draws a stand-in of that race and form. No new wire fields. Spin on/off is the existing
`rotate` boolean, flipped by `do:model_rotate:<page>`. Seen on KaiPath 1.5.3 (Ultra 0.4.0), all
client-side and outside LM's reach:

- Only race and form are copied onto the stand-in, so colors are the race defaults.
- Races whose DragonMineZ body comes from the Minecraft skin (Saiyan, Human) show a default
  vanilla skin under the DragonMineZ hair and form pieces.
- A "player" name tag can show above the stand-in.
- `subject local` with a `form` the player is not wearing keeps the base form in the preview and
  turns the HUD portrait to that form while the screen is open. LM never sends that combination.
- With `rotate:false`, a `local` model follows the player's facing in the world; a stand-in holds still.

### Sparring and Dojo split, Difficulty rework (LM 4.7.78)

- New `screenId` `dojo` (title "Dojo", tabs `home|Home`, `dojo_upgrades|Upgrades`, `dojo_wars|Wars`). Every dojo page
  (My dojo, upgrades, style and bonus, elites, wars, the leaderboard, roster, training bonds and the founding pages
  `found`, `found_style`, `found_banner`, `found_confirm`, `dojo_banner`, `dojo_rename`) is sent with `screenId`
  `dojo`. An old `open:spar` link to a dojo page still works: the page arrives as `dojo`.
- Sparring tabs are now `home|Home`, `leaderboard|Leaderboard`, `sparboard|Spar Board` (no Dojo tab).
- Main menu tiles: `open:spar` ("Sparring") and `open:dojo` ("Dojo") replace the Spar Board and My dojo tiles.
- The main menu's search row moved from Home to the top of the More tab; results still land on the Search tab.
- Difficulty: Home has no Change tier, Clear active tier or Rival teams buttons; the Rival teams page and its
  `do:mode` / `do:team` actions are gone.
- The founding name and rename pages use a text field bound to their button (`args.value`), like the hub search.

### Native HUD (LM 4.7.72): no bridge change

The native HUD is LM-client only (native message 4, hello feature `hud`; `docs/LM_CLIENT.md`). A KaiPath player keeps
the Underdog boss bar, the TP and death penalty boss bars and the Instinct chat lines exactly as before; nothing new is
sent on `legacymechanics:gui`. The one visible change on the bridge is the main menu's More tab: a line
`HUD: rival, TP and penalty info on screen` (or `boss bars and chat lines`), the line "The HUD needs the
Legacy Mechanics client." and a button `do:hud_toggle` labelled `HUD - ON` / `HUD - OFF`. On KaiPath the button only
saves the choice for when the player uses the LM client.

### Form previews in the viewer's look (LM 4.7.71)

Additive fields on the made-up figure's `playerModel.parts` (subject stays `uuid:<id>`, never `local`):

- `colors`: the same object a real player's snapshot carries, resolved for the previewed form: the viewer's skin,
  second, hair, eye and own/trim/horn/light colours with that form's overrides, same precedence as the real player.
- `headBones`: the viewer's own head bones (same `{token, pieces}` shape as a real player).
- `appearance`: DragonMineZ's appearance record of the viewer (`Character#saveAppearance`), gzip NBT in base64.
  The LM client loads it onto the stand-in before it sets race and form.
- `skinOwner`: the uuid whose Minecraft skin the stand-in wears (the viewer).

KaiPath can apply `colors` and `headBones` as it already does for real players, which fixes "colors are the race
defaults" above; `appearance` and `skinOwner` are optional. No change to the real-player snapshot, world model sync
or the rival figure.

### Form preview body parts

A form preview (`ModelPreview.formFigure`, made-up `uuid:` subject) and the real player's snapshot build
`parts.bodyParts` with one method, `PlayerModelParts.bodyPartsFor(owner, race, group, form, stackGroup, stackForm,
candidatePart)`:

- the form's catalog pieces (`BodyPartCatalog`, the DMZUltra FormParts mirror), then the owner's equipped Body Parts
  Shop pieces, deduped by id; single-tail rule (a form tail beats a shop tail); `suppressNaturalTail` is derived from
  that array as before;
- the live snapshot passes the worn form; a form preview passes the previewed form (no stack form), so the figure
  wears the viewer's shop pieces in every form it previews;
- an empty group and form is the base form and resolves as `<race>/base/base`, as DMZUltra `FormParts.body` keys a
  player with no active form (catalog entries exist for sekhari, makaijin, soulreaper, bleach_hollow, bleach_quincy,
  shadowdragon). Colours keep their own base palette; only pieces use this key.

Before this, a form preview sent only the previewed form's catalog pieces, and the base form always sent an empty
array (which `LmNativeProtocol.analyze` then dropped), so no renderer drew shop pieces on a preview.

Client side, two things must hold for the pieces to draw on a made-up subject:

1. The stand-in wears `parts.form` for the draw. A client-only `RemotePlayer` has a blank DragonMineZ `Character`;
   KaiPath 1.5.6 sets race, active form, stack form and head bone from `parts.form` / `parts.headBones` for the draw
   and restores them after (`PreviewAppearance`). The kit now carries the same class.
2. `FormParts.of` returns null for a form with no design, set or extras (base form, SSJ). The merge must then build a
   Look rather than bail: KaiPath 1.5.6 does (`createDesign` / `createLook`: the widest public constructor of
   `FormParts$Design` and `FormParts$Look`, pieces and sent colours, DMZUltra defaults elsewhere). The kit's
   `BodyPartPreview.mergeLook` and the LM client's do the same (`newLook`).

**KaiPath 1.5.6 already meets this contract; it needs no change.** The kit test `PreviewAppearanceTest` covers a
made-up subject: Saiyan base form plus one shop piece (`wings_feather`).

Open: whether DragonMineZ draws the race model on a `RemotePlayer` whose `hasCreatedCharacter` is false. KaiPath 1.5.6
does not set it; the LM client sets it on its own stand-in (`NativeFormLook`). Not verified in game.

### Page registry, Back and breadcrumbs (LM 4.7.71)

Every LM menu page has one entry (title, parent page, system) in `gui/ultra/PageRegistry.java`. A bridge page's Back
goes to the registry parent: the hub (`nav:hub`), a system Home (`open:<system>` / `nav:home`) or the parent page
(`page:<id>`); a system Home still shows one "Back to main menu". Some pages built from run-time state (paged lists,
the rival profile's list page) now return to the first page of their list on the bridge; the LM client keeps the
exact page through its own history. The main menu tabs are `home|Home`, `search|Search`, `more|More`. The Search tab
works on the bridge like any page: a text field (`hub_search`) bound to `do:hub_search`, results as ordinary buttons
whose ids are `go:<screen>|<page>`; send them back as-is. A client without text fields gets one line pointing to Home.
Only LM's own client gets the search row on Home.

### Spin stop is front-facing (LM 4.7.60)

No wire change. When a packet arrives with `rotate:false`, the preview resets to front-facing: the
character's front toward the viewer, never the back, whatever angle the spin had reached and wherever the
mouse is. A later `rotate:true` starts turning from the front. LM's own client renderer does this
(`LmNativeProtocol.PREVIEW_FRONT_YAW`, body yaw 180 under the in-GUI renderer's roll). The kit carries the
same rule for KaiPath in `PreviewFacing` (tested by `PreviewFacingTest`); KaiPath 1.5.6 still follows the
world facing or the mouse until JLDK merges it.

### Saiyan Royal skin (LM 4.7.60)

No wire change for the bridge. LM's menus keep the 4.7.57 color letters: headers gold + bold (`§6§l`),
labels gray (`§7`), values white (`§f`), system accents as before (Difficulty `c`, Rival `f`, Sparring `3`,
Prestige `b`, Character `a`, SkillCheck `e`, Admin and config `4`). The LM client draws the skin natively:
panel `#160b0d`, crimson `#e23b3b` (Difficulty's accent), gold trim `#f0b429`, text `#f6e8e4`, rounded panel
(12px) and buttons (8px), soft shadow, 1px gold-trim border. KaiPath may adopt those hex values and shapes
for LM's channel later; nothing in the packet asks for them, and KaiPath's square look stays correct.

### Header groups and the hub (LM 4.7.64)

No wire change for the bridge. The main menu (`screenId` `hub`) now has three tabs, `home|Home`,
`goals|Goals`, `more|More` (4.7.71: `search|Search` replaces Goals); tab clicks come back as `tab:<id>` like every other system. Pages with two or more
header lines (`§6§l...`) are meant to read as cards: the LM client draws each header on the panel and the lines
under it in their own box. KaiPath may do the same; drawing them flat in one body is correct. New hub action
`page:wars` (the Dojo wars tile) and Sparring actions `do:spar_list`, `do:spar_unlist`, `do:spar_want`,
`do:spar_ask:<uuid>`, `do:spar_yes:<uuid>` are ordinary actions: send them back as-is. See `docs/LM_HUB.md`.

---

## Packaging checklist (LM jar)

1. Clean compile output before packaging (`build.sh` does this).
2. Scan jar for missing/referenced classes and inner classes
   (`audit_jar_inner_classes.py`).
3. Scan every `@Mixin` class for non-private helper methods
   (`audit_mixin_visibility.py` — helpers must be `private`).
4. Version pins match: `AdaptiveDifficultyMod.VERSION` == `mods.toml` `version`
   (== `plugin.yml` when a GUI plugin is shipped).
5. Fail-closed audits in `build.sh` (Ultra actions, forge GUI backend, ship manifest, …).
