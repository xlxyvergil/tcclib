# TCCLib

[简体中文](#简体中文) · [English](#english)

## 简体中文

TCCLib 是面向 Minecraft 武器改装卡的通用库，负责安装规则、槽组、容量与极性、融合升级、泰辛与裂罅工作台，以及客户端和服务端的数据同步。各内容模组自行提供卡牌、美术、武器限制和奖励池。

TCCLib 不依赖特定内容模组。通用卡牌 API 无需 TaCZ 或 Tacz Attribute Add；TaCZ 枪械钩子是可选集成。可参考 [XLCustom](https://github.com/xlxyvergil/xlcustom) 的通用武器卡牌和 [Xlvergil’s Combat Customization](https://github.com/xlxyvergil/TaczCurios) 的 TaCZ 枪械卡牌。

### 安装与升级

从 [CurseForge](https://www.curseforge.com/minecraft/mc-mods/tcc-lib) 或[下方的发布表](#install-tcclib-050)下载与游戏版本及加载器匹配的 **TCCLib 0.5.0**，与要使用的内容模组一起放入 `mods/`。本分支为 **Forge 1.20.1（Java 17）**；另有 **NeoForge 1.21.1（Java 21）**。联机时客户端和服务端均需安装匹配版本。

发布 JAR 已内嵌 Fused Critical Core 和 SimpleBedrockModel，无需为 TCCLib 单独下载。JEI 为客户端可选项。

**升级前请备份存档，并同步更新内容模组。** 旧碎银物品 ID、旧数据包格式和已有裂罅不会自动迁移。详见 [0.5.0 更新日志](CHANGELOG.md#v050-1201)。

### 开发内容模组

按[下方的 Gradle 示例](#develop-a-content-mod)添加 CurseMaven，只选对应加载器的依赖行。将 `tcclib` 声明为必需依赖；使用 0.5.0 格式时，版本范围应包含 0.5.0，且不要把未经兼容验证的后续版本纳入范围。内容模组应独立分发，不要将 TCCLib 打进自己的 JAR。

1. **卡牌与变体：** 注册继承 `com.xlxyvergil.tcclib.weapon.api.WeaponModItem` 的宿主物品，在 `data/<namespace>/weapon_mods/<path>.json` 定义变体，并用 `ItemVariantStacks` 创建对应物品栈。数据包可以配置变体，但不能注册新的物品宿主或效果类型。
2. **槽组和融合：** 默认槽组由代码注册：`tcclib:normal`（8 槽）、`tcclib:special`（1 槽）、`tcclib:arcane`（1 槽）。自定义槽组也须在代码中注册；旧 `weapon_mod_slots/*.json` 不再读取。用 `tcclib_modding` 定义安装元数据，`maxLevel` 决定融合等级上限。
3. **静态属性和触发效果：** 卡牌变体 JSON 的顶层字段 `tcclib_attribute_modifiers`、`tcclib_triggered_effects` 均支持随融合等级缩放。触发类型有 `on_owner_kill`、`on_headshot`、`on_gun_kill`，后两者使用可选的 TaCZ 集成。
4. **裂罅池：** 在 `data/<namespace>/riven_pools/<path>.json` 定义奖池。每个池都须在 `result` 中声明宿主物品 ID `item` 和卡牌变体 ID `variant`。工作台按实际抽中的池揭示结果。
5. **共享裂罅碎银：** 在 `data/<namespace>/rift_silver/entries.json` 的 `entries` 数组中提供 `item`、`variant` 和正整数 `weight`。每次使用 `tcclib:rift_silver`，从已安装内容包贡献的有效条目中按权重抽取一次。

[数据包 JSON 参数参考](README_DATAPACK.md)列出了四类配置的中英双语字段说明、必填项、默认值和示例。[卡牌开发指南](README_ADDON.md)和[裂罅指南](README_RIVEN.md)保留了旧版说明；0.5.0 的依赖与揭示规则以首页和新的参数参考为准。自定义界面见[槽位面板 API](README_PANEL_API.md)。

### 构建与许可

本分支使用 JDK 17。在 Linux/macOS 运行 `./gradlew build`，在 Windows 运行 `gradlew.bat build`。安装用 JAR 为 `build/libs/tcclib-0.5.0-1.20.1.jar`；若下游项目需要本地官方映射开发包，运行 `devJar` 后取 `build/devlibs/` 中的产物，不要将开发包发给玩家。

推送 `v<mod_version>-<mc_version>` 标签会触发发布流程，发布说明取自[更新日志](CHANGELOG.md)中的对应章节。项目采用 GPL-3.0，见[许可证](LICENSE.md)。

## English

TCCLib is a reusable Minecraft library for weapon modification cards. It provides the installation rules, slot groups, capacity and polarity, fusion upgrades, the Teshin and Riven workbenches, and the client/server synchronization that ties them together. Content mods supply their own cards, art, weapon restrictions, and reward pools.

TCCLib does not require a particular content mod. The generic card API works without TaCZ or Tacz Attribute Add; TaCZ gun hooks are an optional integration. For examples, see [XLCustom](https://github.com/xlxyvergil/xlcustom) for general weapon cards and [Xlvergil’s Combat Customization](https://github.com/xlxyvergil/TaczCurios) for TaCZ gun cards.

## Install TCCLib 0.5.0

Download the JAR for your Minecraft version and loader from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/tcc-lib) or GitHub Releases. Put it in `mods/` alongside any content mods you want to use. For multiplayer, install the matching builds on both the client and server.

| Minecraft | Loader | Java | Source branch | GitHub release |
| --- | --- | --- | --- | --- |
| 1.20.1 | Forge 47.x | 17 | **`1.20.1` (this branch)** | [tcclib-0.5.0-1.20.1.jar](https://github.com/xlxyvergil/tcclib/releases/tag/v0.5.0-1.20.1) |
| 1.21.1 | NeoForge 21.1.x | 21 | `1.21.1` | [tcclib-0.5.0-1.21.1.jar](https://github.com/xlxyvergil/tcclib/releases/tag/v0.5.0-1.21.1) |

The release JAR includes Fused Critical Core and SimpleBedrockModel; neither needs a separate download for TCCLib. JEI is optional and client-side.

**Upgrading to 0.5.0:** Back up your world and update your content mods at the same time. The library does not automatically migrate old Rift Silver item IDs, old datapack formats, or existing Rivens to the new format. See the [changelog](CHANGELOG.md#v050-1201).

## Develop a content mod

Add CurseMaven and use **only** the dependency line for your loader:

```groovy
repositories {
    maven {
        url = 'https://cursemaven.com'
        content { includeGroup 'curse.maven' }
    }
}

dependencies {
    // Forge 1.20.1 (ForgeGradle)
    implementation fg.deobf("curse.maven:tcc-lib-1853695:10638494")

    // NeoForge 1.21.1 (ModDevGradle): use this instead on that branch.
    // implementation "curse.maven:tcc-lib-1853695:10638477"
}
```

Declare `tcclib` as a required mod in your loader metadata. If you use the 0.5.0 formats, require a version range that includes 0.5.0 and only the later versions you support. Distribute your content mod separately rather than embedding TCCLib in it.

1. Register a host item extending `com.xlxyvergil.tcclib.weapon.api.WeaponModItem` for a generic card. Add its variant under `data/<namespace>/weapon_mods/<path>.json` and create the configured stack with `ItemVariantStacks`. A datapack can configure variants but cannot register a new item host or a new effect type.
2. Use the code-registered slot groups `tcclib:normal` (8 slots), `tcclib:special` (1), and `tcclib:arcane` (1), or register your own in code. Old `weapon_mod_slots/*.json` files are ignored. Use `tcclib_modding` for install metadata and `maxLevel` for the fusion-rank cap.
3. Use `tcclib_attribute_modifiers` and `tcclib_triggered_effects` as top-level fields in the card variant JSON. Both support fusion-rank scaling. Trigger types are `on_owner_kill`, `on_headshot`, and `on_gun_kill`; the last two use optional TaCZ integration.
4. Define Riven pools under `data/<namespace>/riven_pools/<path>.json`. Each pool must declare `result` with both `item` (the registered host ID) and `variant` (the card variant ID). The Riven workbench reveals the result of the pool it rolls.
5. To add rewards to the shared `tcclib:rift_silver`, provide `data/<namespace>/rift_silver/entries.json` with an `entries` array of `{ "item": "…", "variant": "…", "weight": 1 }` entries. Use a positive integer weight. One use makes one weighted draw across eligible contributions from installed packs.

### Reference guides

- [Datapack JSON Reference](README_DATAPACK.md): bilingual field definitions, requirements, defaults, and examples for modifiers, triggered effects, Riven pools, and Rift Silver rewards.
- [Card Author Guide](README_ADDON.md): host registration, variants, assets, and optional gun hooks. The guide still contains 0.4.x references; use the dependency coordinates above.
- [Riven Guide](README_RIVEN.md): historical background on hosts and affixes. For current reveal behavior, use the 0.5.0 JSON reference.
- [Slot Panel API](README_PANEL_API.md): custom Modify-page slot layouts and rendering for this loader.

## Build from source

Use JDK 17 for this branch. Run `./gradlew build` on Linux/macOS or `gradlew.bat build` on Windows. The installable JAR is `build/libs/tcclib-0.5.0-1.20.1.jar`. For local development against an official-mapped library JAR, run the `devJar` task and use the artifact in `build/devlibs/` instead; do not distribute that JAR to players.

Pushing a `v<mod_version>-<mc_version>` tag runs the release workflow. The matching [changelog](CHANGELOG.md) section supplies the release notes.

## License

GPL-3.0. See [LICENSE.md](LICENSE.md).
