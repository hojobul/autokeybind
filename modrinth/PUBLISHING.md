# Publishing AutoKeybind on Modrinth

Uploading needs **your** Modrinth account, so it is done by hand on the website (about 10 minutes).
Everything you need is in this folder.

## 0. Before you start
- Build the release jar: `.\gradlew.bat clean build` (JDK 25). The file to upload is
  `build/libs/autokeybind-<version>.jar`. The `-sources.jar` is optional (Modrinth accepts it as an extra
  file marked "sources").
- Optionally run `.\gradlew.bat runClientGameTest` once more; it must finish with `BUILD SUCCESSFUL`.
- Check the copyright name in `LICENSE` and `authors` in `src/main/resources/fabric.mod.json`
  (currently `HOJOBUL`). Change them if you want another name, then rebuild.

## 1. Create the project (https://modrinth.com/mods → *Create a project*)
| Field | Value |
|---|---|
| Name | AutoKeybind |
| URL / slug | `autokeybind` (if taken, pick another) |
| Summary | Auto-assign memorable keys to the mod key bindings you select, with preview, backup and undo — plus auto attack / use / walk with safety stops. |
| Project type | Mod |
| Client side | **Required** |
| Server side | **Unsupported** |
| Categories | Utility, Game mechanics (pick what fits) |
| License | MIT (the text is in `LICENSE`) |
| Icon | `modrinth/icon-512.png` |
| Description | paste `modrinth/DESCRIPTION.md` |

Links (source, issues) are optional, but people trust a mod more when the source is public. A public
GitHub repository is the usual choice; the project is not in a git repository yet.

## 2. Create the first version
| Field | Value |
|---|---|
| Version number | `0.2.0` (must match `mod_version` in `gradle.properties`) |
| Version title | AutoKeybind 0.2.0 |
| Release channel | **Beta** — it has only been tested in a dev client with one test mod |
| Loaders | Fabric |
| Game versions | 26.3 |
| Dependencies | Fabric API — **Required** |
| Changelog | paste `modrinth/CHANGELOG.md` |
| File | `build/libs/autokeybind-0.2.0.jar` as the **primary** file |

Then *Submit for review*. Modrinth moderators check new projects; this usually takes a few days.

## 3. For later versions
1. Raise `mod_version` in `gradle.properties`, add a section to `modrinth/CHANGELOG.md`.
2. `.\gradlew.bat clean build runClientGameTest`.
3. Create a new version on the project page with the new jar.

Tokens: never put a Modrinth API token into the repository or paste it into a chat.
Automatic upload from Gradle is possible later (the "Minotaur" plugin, token from an environment
variable), but it is not set up here.
