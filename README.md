# TCC Lib

Shared engine library for **Xlvergil’s Combat Customization (TCC)** and **XLVerGil Baubles**. TCCLib provides the weapon modification engine, datapack-defined slot groups and assignments, fusion levels and currencies, the Teshin shop, both workbenches, the Riven engine, the generic item-variant system and the client/server sync layer.

The library only registers shared facilities (workbenches, fusion vessel, the basic Riven parent fallback and unidentified Riven). Concrete modification cards, typed Rivens and affix pools belong to content mods.

## Addon developers

Want to add your own modification cards or Riven content? See the bilingual guides:

- [README_ADDON.md](README_ADDON.md) - registering ordinary `WeaponModItem` cards, mandatory `slotGroups` in variant JSON, code-registered slot groups (`WeaponModSlots.register` in the common constructor; datapack `weapon_mod_slots/*.json` is no longer read), models/predicates, optional per-variant `maxLevel` in the variant JSON, effects and troubleshooting.
- [README_RIVEN.md](README_RIVEN.md) - Riven hosts, the eight typed Riven JSON variants and affix pools, priorities, limitations and troubleshooting.
- [README_PANEL_API.md](README_PANEL_API.md) (both branches: 1.20.1 Forge and 1.21.1 NeoForge) - strict modular Modify-page slot panels: unique positive `order`, module-declared `size`, claimed slot groups, module-local `layout`, `ClientWeaponModPanelModule` drawing/input hooks, `canInstall` and `WeaponModInstallRules`, default trays for unclaimed groups, display-rank offset (`displayRankOffset`, display-only, default 0) and the 1.21.1 NeoForge event/network differences. Content mods can own an entire slot panel without Mixin or a private `MenuType`.

## Versions

| Minecraft | Branch | Loader | Artifact prefix |
|---|---|---|---|
| 1.20.1 | `1.20.1` | Forge 47.x | `tcclib-<version>-1.20.1.jar` |
| 1.21.1 | `1.21.1` | NeoForge 21.1.x | `tcclib-<version>-1.21.1.jar` |

Use the jar matching your Minecraft line. Runtime dependencies and their version ranges are declared in `src/main/resources/META-INF/mods.toml` (Forge) or `neoforge.mods.toml` (NeoForge); the loader validates them on start.

## Build from source

```sh
# Windows
gradlew.bat build
# Linux / macOS
./gradlew build
```

The first build resolves mappings/dependencies and can take a while. Output jars are written to `build/libs/`. `publishToMavenLocal` publishes the development and production coordinates used by addon mods.

In an IDE, `gradlew runClient` / `runServer` / `runData` are available; `runServer` needs `eula.txt` with `eula=true`.

## Release

Pushing a tag `v<mod_version>-<mc_version>` triggers `.github/workflows/build.yml`, which builds the jar, publishes a GitHub release and uploads to CurseForge. Release notes come from the matching section of [CHANGELOG.md](CHANGELOG.md).

## Layout

- `src/main/java/com/xlxyvergil/tcclib/` - mod entry point, weapon modification API/engine, Riven engine, workbenches and shop, variant layer, fusion and currency, networking
- `src/main/resources/` - loader metadata, shared block/item models and textures, shared language files
- `build.gradle` / `gradle.properties` - per-branch toolchain, loader and artifact configuration

## License

GPL-3.0. See [LICENSE.md](LICENSE.md).
