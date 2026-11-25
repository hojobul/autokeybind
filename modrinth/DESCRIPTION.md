# AutoKeybind

Too many mods, too many keys, and half of them are fighting over the same letter? AutoKeybind gives the
mod key bindings **you choose** a memorable key (MiniHUD → **M**, not "whatever was free"), shows you
exactly what will change, and keeps a backup so you can undo it.

It also has **Auto Actions** for survival: hold or repeat attack / use, and walk forward — with safety stops.

> **Client-side only.** Install it on your own game; it never needs to be on a server and works on
> servers and Realms. It only changes *your* controls.

## Key assignment

- **You pick the mods.** Nothing is selected by default, and only what you select is ever changed.
  Vanilla keys are never touched.
- **Preview first.** A table shows mod / category, action, current key, proposed key and why
  (no conflict, taken → Ctrl, …). Nothing changes until you press **Apply** and confirm.
- **Smart collisions.** If the mnemonic letter is taken: plain key → **Ctrl** → **Alt** → **Shift** →
  next letter of the name.
- **Backup and undo.** A backup is written *before* anything changes (if it cannot be written, nothing
  changes). *Restore Last Change* brings back the exact previous bindings.
- **Key Conflicts overview** — every key used by more than one binding, with one click to select the mods involved.
- **Presets** — save your layout under a name, load it later (through the same preview → apply → backup flow).
- **Lock** a binding to keep its key, or pick the **letter** it should try first.
- Unknown or shared bindings that cannot be tied to a mod are shown separately and are never selected automatically.

### Ctrl / Alt / Shift combinations
Vanilla can only store one plain key per binding, so AutoKeybind leaves such a binding unbound in
Minecraft's options and handles the combination itself while you play: it reacts only to the exact
combination, never while a text field or chat is open, and only swallows the key press when one of
*your* combinations matched. It also works in inventories if you switch on *Menu Modifier Keys*
(off by default, never in chat / signs / text fields).

## Auto Actions

| | |
|---|---|
| **Auto Attack / Mine** | hold the attack button, or click every 4–200 ticks |
| **Auto Use** | hold the use button, or click every 4–200 ticks |
| **Auto Walk** | walk forward (optionally sprint) |

Switch each on and off with its own key (the mod can suggest and bind them for you), or stop everything
with the **Stop All** key. Everything stops by itself — with a message saying why — when a screen opens,
you take damage, your health gets low (default 3 hearts), you are in lava or fire, you have fallen a long
way, you die, or you leave the world. Nothing is on after a restart.

> ⚠️ **Many servers forbid automation.** Use Auto Actions only where it is allowed. AutoKeybind does
> not hide anything from a server. Auto Walk does not look at the ground, so it can walk off a ledge.

## Requirements

- Minecraft **26.3**, **Fabric Loader 0.20.1+**, **Java 25**
- **Fabric API**

English and Korean (한국어) are included.

## Limitations

- Mods that read the keyboard themselves (own hotkey systems) cannot be reassigned — only registered key bindings can.
- Bindings with a modifier look "unbound" in vanilla's Key Binds screen (AutoKeybind's own table shows them),
  and mods that look at key events inside their own screens cannot see them.
- Tested in a development client with a test mod; behavior alongside many real mods is not exhaustively tested.
  Please report problems with the **Minecraft + mod list + `latest.log`** so they can be reproduced.

## Where it keeps its data

`config/autokeybind-*.json` (backup, modifier combinations, settings, presets, auto-action settings).
A corrupt file is renamed `*.corrupt-<time>`, never deleted.

Open it from **Options → Controls → AutoKeybind** (button in the top-left), or bind *Open AutoKeybind*.

License: MIT.
