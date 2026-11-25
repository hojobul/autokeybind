# AutoKeybind

Minecraft Java **26.3** / Fabric **client-only** mod. It assigns memorable keys to the mod key
mappings *you select*, shows a preview first, and keeps a backup so every change can be undone.
It also has **Auto Actions**: hold or repeat attack/use and walk forward, with safety stops.
Because it only changes local controls, it works on Realms and servers.

> **Servers:** many servers forbid automation (auto-clicking, AFK walking). Auto Actions are off
> until you press their key, but whether they are *allowed* is up to the server's rules. Use them
> only where they are. The mod does not try to hide anything from a server.

## Build and test status
Run on this source tree with JDK 25.0.5 and Gradle 9.9.1:

- `gradlew build` finished with `BUILD SUCCESSFUL`: the mod compiles against the real 26.3 sources and
  all **79 unit tests** pass. It produced `build/libs/autokeybind-0.2.0.jar`.
- `gradlew runClientGameTest` finished with `BUILD SUCCESSFUL`. It starts a real 26.3 client with a
  fake third-party mod ("GameTest": two mappings sharing vanilla's inventory key plus one unbound
  mapping), opens the screens, presses the buttons and takes screenshots. It checks:
  - key assignment: the Controls-screen button, conflict overview, preview, apply (backup written,
    vanilla untouched), Ctrl/Alt key events reaching only their own mapping through the keyboard-handler
    mixin, the menu option (off by default, works in the inventory when on, never in chat), presets
    (save / restore / load), lock and preferred letter;
  - Auto Actions: "Suggest Keys" → preview → Apply binds the four toggle keys; the toggle keys switch
    things on and off through real key events; **Auto Walk really moves the player** and shows the HUD
    text; opening a screen stops it and it does not resume; an instant-damage effect stops it with the
    message "you took damage"; hold mode holds the real attack button and releases it; click mode sent
    about one click per 5 ticks and vanilla consumed every click; the stop key stops everything.

**Not verified:**
- Only the dev client with one fake mod was used. Behavior alongside real third-party mods and in
  a normal launcher install is untested, as is any real server or anti-cheat.
- Attack and use clicks were counted and consumed by vanilla, but the game test never aimed at a mob or
  block, so "hits a mob" / "mines a block" is not covered. The safety stops for lava, fire, long falls,
  low health and refusing to start at low health are covered by unit tests only, not in a running game.
  "Sprint while walking" was not exercised in the game.
- The game test runs in English; the Korean UI was not looked at on screen.
- The game test's own `pressKey` always sends modifiers = 0, so key events with Ctrl/Alt are sent
  straight into `KeyboardHandler.keyPress` with SDL modifier bits (Ctrl = 0xC0, Alt = 0x300, Shift = 0x3).
  A physical keyboard was not used.

## Build
Requires **JDK 25** (set `JAVA_HOME`) and uses the bundled Gradle wrapper (9.9.1; Loom 1.19.4 needs Gradle ≥ 9.8).

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-25"
.\gradlew.bat build              # compiles, runs unit tests, writes build/libs/autokeybind-0.2.0.jar
.\gradlew.bat runClientGameTest  # real client + fake mod, clicks through the GUI, screenshots in build/run/clientGameTest/screenshots
.\gradlew.bat runClient          # optional: start a dev client by hand
```
The game test code lives in `src/gametest` and is **not** part of the shipped jar.

## Install
Put `build/libs/autokeybind-0.2.0.jar` (not the `-sources` jar) into `.minecraft/mods` together
with Fabric Loader ≥ 0.20.1 and Fabric API 0.166.0+26.3.

## Quick start in survival
1. Open **Options → Controls** (or **Key Binds**) and press the **AutoKeybind** button (top-left),
   or bind "Open AutoKeybind" (unbound by default).
2. **Auto Actions → Suggest Keys**, check the preview, press **Apply**. That binds four keys
   (suggested letters K attack, U use, H walk, Z stop; if a letter is taken the usual Ctrl → Alt → Shift
   order applies). You can also bind them by hand under Controls → AutoKeybind.
3. In the world press a toggle key. A line "Auto Walk: ON" appears and a small orange status line at
   the top centre stays visible while anything is running. Press the key again, or the **Stop All** key,
   to switch off. Opening any screen (inventory, pause menu, chat) switches everything off.

## Use
| Button | What it does |
|---|---|
| **모드 선택** (Select Mods) | Pick mod categories (multi-select), then fine-tune single mappings: **Lock** keeps a mapping's key, **Letter** sets the letter it should try first. Nothing is selected by default. |
| **키 충돌 현황** (Key Conflicts) | Lists every key that more than one mapping uses. Click mod mappings to select them, or select all conflicting mods at once. |
| **프리셋** (Presets) | Save the selected mappings' keys under a name; load one later. Loading only produces a preview. |
| **자동 배정 미리보기** | Computes the plan. Table columns: mod/category, action, current key, proposed key, collision status. Changes nothing. |
| **적용** | Enabled after a preview with changes. Asks for confirmation, writes the backup, then applies exactly the previewed plan. If bindings changed since the preview, it shows the new preview instead of applying. |
| **마지막 변경 복원** | Undoes the most recent apply/reset/preset load from `config/autokeybind-backup.json`. |
| **선택 항목 기본값으로** | Manual reset of the selected mappings to their default keys (backed up first, also undoable). |
| **메뉴 수정키** (Menu Modifier Keys) | Off by default. See "How modifier bindings really work". |
| **자동 동작** (Auto Actions) | Settings for the automations below, and **Suggest Keys**. |

### Auto Actions
| Action | What it does |
|---|---|
| **Auto Attack / Mine** | *Hold*: keeps the attack button down (mines blocks). *Click*: one attack click every N ticks. |
| **Auto Use** | *Hold*: keeps the use button down (eat, draw a bow, place blocks). *Click*: one use click every N ticks. |
| **Auto Walk** | Holds "forward". Optional: also hold sprint. |

Click intervals are chosen from 4, 5, 6, 8, 10, 12, 15, 20, 30, 40, 60, 100, 200 ticks (20 ticks = 1 s);
nothing faster than 4 ticks is possible, even by editing the file. Settings are in
`config/autokeybind-auto.json`. An automation is **never on after a restart** and never switches itself
back on.

Everything stops, with a message saying why, when:
- any screen opens, you leave the world, or you die;
- you take damage (option, on by default);
- health drops to the low-health limit (default 3 hearts; off / 2 / 3 / 4 / 5 / 6 hearts);
- you stand in lava or are on fire, or you have fallen more than 3.5 blocks.

Starting is refused in those situations too (for example at low health). Auto Walk does **not** look
at the ground: it can walk off a ledge or into water; it only reacts once you are hurt or burning.

### Rules
- Only selected mappings are ever changed. Vanilla mappings are never offered. Unselected vanilla
  and mod bindings count as **occupied** — except vanilla's F3 debug shortcuts (F3+H, F3+A, ...): they are
  stored on letters but only act while F3 is held, so they do not block the plain letter.
- Collision order per letter: plain → Ctrl → Alt → Shift. If a letter is fully taken, the next
  letter of the name is tried (mod name, category, action; then the mapping id; then A–Z).
- **Locked** mappings keep their key even when selected; they still occupy it and show as "Locked" in the preview.
- A **preferred letter** is tried first and such mappings are planned before the others, so your pick
  wins its letter. If it is fully taken the usual Ctrl → Alt → Shift order and next letters apply.
- **Presets** store each mapping's key and modifier. Loading shows a preview; a key another mapping
  already uses is flagged "Preset (key in use)" and the confirmation says how many. Mappings that no
  longer exist (mod removed) and vanilla entries are skipped and counted. Locked mappings are kept.
  Saving under an existing name asks before replacing; deleting asks first and cannot be undone.
- Mod attribution uses the **category namespace**, trusted only if that namespace is a loaded mod.
  Anything else (e.g. a third-party mapping inside a vanilla category) is shown as
  **Unknown / shared**, is never part of the "all mods" or "select all conflicting" buttons, and must be picked explicitly.
- Nothing is silently overwritten: preview → confirmation → backup → apply. If the backup cannot be
  written, nothing is changed. The newest 10 snapshots are kept; a corrupt backup, preset, settings or
  auto-action file is renamed `*.corrupt-<time>`, never deleted.

### Files in `config/`
| File | Content |
|---|---|
| `autokeybind-backup.json` | Undo snapshots (max 10). |
| `autokeybind-modifiers.json` | Ctrl/Alt/Shift combos that vanilla cannot store. |
| `autokeybind-settings.json` | Locked mappings, preferred letters, the menu option. The selection itself is never saved. |
| `autokeybind-presets.json` | Named presets. |
| `autokeybind-auto.json` | Auto Action modes, intervals and safety settings. |

### How modifier bindings really work
Vanilla `KeyMapping` stores exactly one key, so `Ctrl+M` cannot be stored in it. For such assignments:
1. the mapping is left **unbound** in Minecraft's options (so no plain key fires it),
2. the real combination is saved in `config/autokeybind-modifiers.json`,
3. a client-side dispatcher (`KeyboardHandlerMixin` → `ModifierDispatcher`) fires that mapping on the
   exact combination, using a one-field mixin accessor to bump that single mapping's click counter.

Safety: in the game with **no screen open** a combination works. With a screen open it works only if
**Menu Modifier Keys** is switched on (off by default) **and** the screen is an inventory-like
container screen **and** no text field has focus **and** a world is loaded. Chat, sign/book editors, the
creative inventory (search box), the Controls screens, AutoKeybind's own screens and every other
screen are never affected. Modifiers are matched exactly, a key event is swallowed only when a
combination you assigned matched, and releases are never swallowed. A manual rebind in vanilla's Key
Binds screen always wins over a stored combination.

A press inside a menu counts as one click for one tick. It reaches mods that poll their mapping on
client ticks (`consumeClick()` / `isDown()`); a click nobody consumed within a tick is dropped so it
cannot fire later when the menu closes.

## Limitations (please read)
- Some mods hard-code keyboard handling (their own GLFW/SDL listeners, or their own hotkey systems)
  and **cannot** be reassigned through `KeyMapping`. AutoKeybind can only change registered key mappings.
- Mappings that carry a modifier look **unbound** in vanilla's Key Binds screen; AutoKeybind's table shows them.
- Mods that test `mapping.matches(keyEvent)` inside their own screens never see a modifier combo,
  because the mapping stays unbound for vanilla. Menu Modifier Keys only helps tick-polling mods.
- Ctrl/Shift/Alt are also ordinary keys in vanilla (sprint/sneak): holding them fires those actions.
- Keys are SDL scancodes (physical positions): the letter is chosen from names, but the key is the
  position, which matters on non-QWERTY layouts.
- The conflict overview compares exact keys (plain `M` and `Ctrl+M` are different keys). A mod that
  reads keys itself can conflict without showing up.
- Auto Actions press vanilla's attack/use/forward buttons only. They cannot see mobs, blocks, hunger,
  durability or a full inventory, and they stop only for the reasons listed above. If you physically
  hold a mouse button at the moment an automation ends, that button counts as released until you press it again.
- The health check uses the displayed health. Damage fully absorbed by absorption hearts does not
  change health, so it does not stop anything.

## Code map
- `core/` — Minecraft-free logic with unit tests: `AutoAssignEngine` (unchanged allocator),
  `PreviewPlanner` + `PlanOptions` (locks, preferred letters), `PresetPlanner` + `PresetStore`,
  `ConflictAnalyzer`, `SettingsStore`, `ApplyService`, `BackupStore`, `ModifierBindings`,
  `DispatchPolicy`, `Attribution`, `SelectionState`, and the automations: `AutoEngine` (state machine
  and safety stops), `AutoSettings`, `AutoAction`.
- `client/McKeys` — the 26.3 adapter. Discovery uses `Options.keyMappings`; the single reflective
  part is detecting which mappings are vanilla (public `KeyMapping` fields of `Options`), because no
  public API exposes that. `client/ModifierDispatcher` and `client/ScreenPolicy` handle the key events;
  `client/AutoRuntime` feeds `AutoEngine` every tick, applies holds/clicks and draws the HUD line.
- `mixin/` — `KeyboardHandlerMixin` and `KeyMappingAccessor` (the only mixins).
- `ui/` — `AutoKeybindScreen`, `CategorySelectScreen`, `MappingSelectScreen`, `ConflictScreen`,
  `PresetScreen`, `AutoActionsScreen`.
- Translations: `assets/autokeybind/lang/en_us.json`, `ko_kr.json`.
- `src/gametest/` — the in-game test and its fake mod.

## Notes on the allocator
`AutoAssignEngine` was **not modified**. Its `preferredKey` field is not consulted by the engine
(it derives candidates from the display name itself); `PreviewPlanner` therefore controls the
preference by building the display name as "[preferred letter] + mod name + category + action", so
the letters are tried in exactly that order.

## AI disclosure
Most of this mod's code, tests, translations and texts were written with an AI assistant (Claude by
Anthropic). It was tested as described under "Build and test status"; the limits listed there still apply.

## License
MIT, see `LICENSE`.

## Releasing
`modrinth/` holds everything for a Modrinth page: `DESCRIPTION.md` (project text), `CHANGELOG.md`,
`icon-512.png` and `PUBLISHING.md` (field-by-field upload guide). The mod is MIT licensed (`LICENSE`,
also packed into the jar). Version = `mod_version` in `gradle.properties`.

## Build file changes from the starter
- `settings.gradle`: removed `FAIL_ON_PROJECT_REPOS` (Loom registers project repositories itself).
- `build.gradle`: `modImplementation` → `implementation` (26.x is unobfuscated); JUnit dependencies and
  `useJUnitPlatform()` added; `fabricApi.configureTests` adds the `gametest` source set and `runClientGameTest`.
- Added the Gradle wrapper (9.9.1).
