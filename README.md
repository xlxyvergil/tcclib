# TCC Lib

> 想把自己的改装件接入 TCCLib？请看中英双语 [改装件扩展指南](README_ADDON.md) 与 [裂罅（Riven）开发指南](README_RIVEN.md)。
>
> Adding your own weapon modification cards? See the bilingual [Addon Development Guide](README_ADDON.md) and [Riven Development Guide](README_RIVEN.md).

Shared library for **TaczCurios** and **XLVerGil Baubles**. It holds everything the two mods have in common: the
curio variant system, rarity tiers, attribute and mob-effect helpers, the reward/loot plumbing and the client-server
sync layer. It ships no content on its own - install it because one of those two mods requires it.

## Requirements

| | Version |
|---|---|
| Minecraft | 1.21.1 |
| Mod loader | NeoForge 21.1.x |
| Java | 21 |
| Required mods | Curios, TACZ (Timeless and Classics Zero), TAA (TACZ Attribute Add) |
| Optional | JEI (variant subtypes in the recipe viewer) |

The bundled **Fused Critical Core** (1.0.2) is shaded into this jar, so do not install it separately.

## Install

1. Install the loader for 1.21.1.
2. Drop `tcclib-0.1.4-1.21.1.jar` and the required mods above into your `mods/` folder.
3. Launch the game once, then tune `config/tcclib-common.toml` if needed.

The same jar works on a dedicated server; nothing is client-only.

## Versions

| Minecraft | Branch | Loader | Artifact |
|---|---|---|---|
| 1.20.1 | `1.20.1` | Forge 47.x | `tcclib-<version>-1.20.1.jar` |
| 1.21.1 | `1.21.1` | NeoForge 21.1.x | `tcclib-<version>-1.21.1.jar` |

Every artifact is named `<mod_id>-<mod_version>-<minecraft_version>.jar`, so the file name alone says
which Minecraft line it belongs to. Do not drop a 1.21.1 jar into a 1.20.1 instance.

## Build from source

```sh
# Windows
gradlew.bat build
# Linux / macOS
./gradlew build
```

The first build downloads NeoForm/MCP mappings and takes a while. Output: `build/libs/tcclib-0.1.4-1.21.1.jar`.

In an IDE, run `gradlew runClient` / `runServer` / `runData`. `runServer` needs `eula.txt` with `eula=true`.

## Release

Pushing a tag `v<mod_version>-<minecraft_version>` (for example `v0.1.4-1.21.1`) triggers
`.github/workflows/build.yml`, which builds the jar, publishes a GitHub release, and uploads to CurseForge.
Modrinth upload is currently disabled (`if: false`).

Release notes are taken verbatim from the matching section of [CHANGELOG.md](CHANGELOG.md) - edit that file, not
the release body.

## Layout

- `src/main/java/com/xlxyvergil/tcclib/` - `@Mod` entry point, variant system, attributes, effects, networking
- `src/main/resources/` - `META-INF/neoforge.mods.toml` and `assets/tcclib/lang/`
- `build.gradle` - moddev, Java 21 toolchain

## License

GPL-3.0. See [LICENSE.md](LICENSE.md).

---

TCC Lib 是 TaczCurios 与 XLVerGil Baubles 共用的基础库，本身不提供游戏内容，必须配合这两者之一使用。
