# TCC Lib

Shared engine library for **Xlvergil’s Combat Customization (TCC)** and **XLVerGil Baubles**, current release **0.4.0**. It provides the generic weapon-modification engine, card bases and installation rules, code-registered slot groups, capacity/polarity metadata, Orokin Catalyst and Forma, both workbenches, the Riven engine, generic item variants and the client/server sync layer. Workbench and altar-support FX/UI use TCCLib's own runtime; no third-party VFX/GUI library is required.

## Card authors: start here

- **[README_ADDON.md](README_ADDON.md)** — the complete bilingual card-author guide for **0.4.0**. It covers the generic `WeaponModItem`, registration, attributes, variant JSON, `tcclib_modding`, `maxLevel`, models/predicates, `ItemVariantStacks`, restrictions and optional TaCZ hooks.
- **[README_RIVEN.md](README_RIVEN.md)** — Riven hosts, typed variants and affix pools.
- **[README_PANEL_API.md](README_PANEL_API.md)** — modular Modify-page slot panels and custom slot-group rendering.

Key boundaries:

- **`com.xlxyvergil.tcclib.weapon.api.WeaponModItem`** is the generic card base. It has no TCC or TaCZ compile dependency. Third-party cards extend it directly; no extra `LibWeaponModItem` layer is needed.
- **`com.xlxyvergil.tcclib.compat.tacz.TaczWeaponModItem`** adds TaCZ gun hooks. Its hook contexts reference TaCZ types, so only use it when TaCZ is installed and those classes can load. Isolate optional gun cards when TaCZ is optional.
- **TCC is a content mod, not a required API.** Third-party cards do not depend on TCC classes or config. TCC itself is an example of content built on TCCLib's optional TaCZ base.
- A card needs a registered Java `WeaponModItem` host and a variant JSON under `data/<your-namespace>/weapon_mods/<path>.json`. Pure datapacks cannot register items or new effects.
- Built-in slots are **code-registered** as `tcclib:normal` (8), `tcclib:special` (1), `tcclib:arcane` (1). Old `weapon_mod_slots/*.json` are ignored. Metadata uses the `tcclib_modding` key and `maxLevel` is the only fusion-rank cap source.

## Dependency

Published on CurseForge as project `1853695`; 0.4.0 artifacts include the Fabulous terrain-occlusion fix.

| Minecraft | Loader | CurseMaven dependency |
|---|---|---|
| 1.20.1 | Forge 47.x | `implementation fg.deobf("curse.maven:tcc-lib-1853695:10559219")` |
| 1.21.1 | NeoForge 21.1.x | `implementation "curse.maven:tcc-lib-1853695:10559175"` |

Add the CurseMaven repository (`https://www.cursemaven.com`) and declare `tcclib` as a required mod in your loader metadata. For 1.20.1, `gradlew devJar` in the library project also builds an official-mapped development jar for local linking.

## Versions

| Minecraft | Branch | Loader | Artifact |
|---|---|---|---|
| 1.20.1 | `1.20.1` | Forge 47.x | `tcclib-0.4.0-1.20.1.jar` |
| 1.21.1 | `1.21.1` | NeoForge 21.1.x | `tcclib-0.4.0-1.21.1.jar` |

Use the jar matching your Minecraft line. Runtime dependencies and ranges are declared in `src/main/resources/META-INF/mods.toml` (Forge) or `neoforge.mods.toml` (NeoForge).

## Build from source

```sh
# Windows
gradlew.bat build
# Linux / macOS
./gradlew build
```

The first build resolves mappings/dependencies and can take a while. Output jars are written to `build/libs/`. In an IDE, `gradlew runClient` / `runServer` / `runData` are available; `runServer` needs `eula.txt` with `eula=true`.

## Release

Pushing a tag `v<mod_version>-<mc_version>` triggers `.github/workflows/build.yml`, which builds the jar, publishes a GitHub release and uploads to CurseForge. Release notes come from the matching section of [CHANGELOG.md](CHANGELOG.md).

## Layout

- `src/main/java/com/xlxyvergil/tcclib/` — entry point, weapon-mod API/engine, card/slot/capacity framework, Riven engine, workbenches, variants, fusion and networking
- `src/main/resources/` — loader metadata, shared assets, data and language files
- `build.gradle` / `gradle.properties` — per-branch toolchain, loader and artifact configuration

## License

GPL-3.0. See [LICENSE.md](LICENSE.md).
