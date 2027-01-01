# XLVLib

[简体中文](#简体中文) · [English](#english)

## 简体中文

XLVLib 是面向 Minecraft 武器改装卡的通用库，负责安装规则、槽组、容量与极性、融合升级、泰辛与裂罅工作台，以及客户端和服务端的数据同步。各内容模组自行提供卡牌、美术、武器限制和奖励池。

XLVLib 不依赖特定内容模组。通用卡牌 API 无需 TaCZ 或 Tacz Attribute Add；TaCZ 枪械钩子是可选集成。可参考 [XLCustom](https://github.com/xlxyvergil/xlcustom) 的通用武器卡牌和 [Xlvergil’s Combat Customization](https://github.com/xlxyvergil/TaczCurios) 的 TaCZ 枪械卡牌。

### 安装与升级

从 [CurseForge](https://www.curseforge.com/minecraft/mc-mods/xlvlib) 或[下方的发布表](#install-xlvlib-050)下载与游戏版本及加载器匹配的 **XLVLib 0.5.1**，与要使用的内容模组一起放入 `mods/`。本分支为 **Forge 1.20.1（Java 17）**；另有 **NeoForge 1.21.1（Java 21）**。联机时客户端和服务端均需安装匹配版本。

发布 JAR 已内嵌 Fused Critical Core 和 SimpleBedrockModel，无需为 XLVLib 单独下载。JEI 为客户端可选项。

**升级前请备份存档，并同步更新内容模组。** 旧碎银物品 ID、旧数据包格式和已有裂罅不会自动迁移。详见 [0.5.1 更新日志](CHANGELOG.md#v051-1201)。

### 开发内容模组

按[下方的 Gradle 示例](#develop-a-content-mod)添加 CurseMaven，只选对应加载器的依赖行。将 `xlvlib` 声明为必需依赖；使用 0.5.1 格式时，版本范围应包含 0.5.1，且不要把未经兼容验证的后续版本纳入范围。内容模组应独立分发，不要将 XLVLib 打进自己的 JAR。

1. **卡牌与变体：** 注册继承 `com.xlxyvergil.xlvlib.weapon.api.WeaponModItem` 的宿主物品，在 `data/<namespace>/weapon_mods/<path>.json` 定义变体，并用 `ItemVariantStacks` 创建对应物品栈。数据包可以配置变体，但不能注册新的物品宿主或效果类型。
2. **槽组和融合：** 默认槽组由代码注册：`xlvlib:normal`（8 槽）、`xlvlib:special`（1 槽）、`xlvlib:arcane`（1 槽）。自定义槽组也须在代码中注册；旧 `weapon_mod_slots/*.json` 不再读取。用 `xlvlib_modding` 定义安装元数据，`maxLevel` 决定融合等级上限。
3. **静态属性和触发效果：** 卡牌变体 JSON 的顶层字段 `xlvlib_attribute_modifiers`、`xlvlib_triggered_effects` 均支持随融合等级缩放。内置触发类型：`on_owner_kill`（持有者击杀）、`on_owner_hurt`（持有者造成伤害）、`on_equip`（玩家服务端主手装备/切换）、`on_headshot`、`on_gun_kill`、`on_headshot_kill`（后三者使用可选的 TaCZ 集成）。内容模组可用 `TriggeredEffects.registerType(typeId, displayName)` 注册专属类型并在自己的触发入口调用 `TriggeredEffects.apply`；弓弩命中/爆头专属类型另调 `BowEngine.registerHitTriggerType(typeId)` / `BowEngine.registerHeadshotTriggerType(typeId)`，由弓弩引擎在命中/爆头通用事件点分发，开火时快照卡牌定义并随箭矢持久化。
4. **裂罅池：** 在 `data/<namespace>/riven_pools/<path>.json` 定义奖池。每个池都须在 `result` 中声明宿主物品 ID `item` 和卡牌变体 ID `variant`。工作台按实际抽中的池揭示结果。
5. **共享裂罅碎银：** 在 `data/<namespace>/rift_silver/entries.json` 的 `entries` 数组中提供 `item`、`variant` 和正整数 `weight`。每次使用 `xlvlib:rift_silver`，从已安装内容包贡献的有效条目中按权重抽取一次。
6. **爆头与弱点规则：** 在 `data/<namespace>/xlvlib_headshot/<path>.json` 配置弓弩爆头/弱点判定：多方块实体可按父实体类型用 `parts.names`、`parts.classes`（含父类链）或 `parts.indices` 指定弱点部件，内置规则还会把部件名称或部件类简单名含 `head`/`core` 的部件视为弱点；普通实体可用 `head_ranges` 指定弱点范围盒，每项可选 `space` 字段：`"aabb"`（默认，按目标 `getBoundingBox()` 真实碰撞箱归一化的 `[0,1]` 比例，越界截断）或 `"local"`（相对实体脚底 `position()` 的方块坐标，+Y 向上、+Z 为身体朝向、+X 为侧向，命中偏移按 `getYRot()` 绕 Y 轴旋转），未命中任何范围盒即非爆头；未配置范围盒时，真实碰撞箱最大边长小于 1.0 格（小于 1×1×1 块）的实体整个碰撞箱都视为弱点，其余实体命中真实碰撞箱上部 1/3 即为爆头。库内置原版生物规则：`slime`、`shulker`、`ghast`、`guardian`、`elder_guardian`、`cod`、`salmon`、`tropical_fish`、`pufferfish`、`silverfish`、`vex`、`endermite`、`cave_spider`、`chicken`、`rabbit`、`cat`、`ocelot`、`wolf`、`fox`、`parrot`、`bat`、`bee`、`allay`、`axolotl`、`frog`、`tadpole`、`dolphin`、`squid`、`glow_squid`、`spider`、`turtle` 全身命中均为弱点；`villager`、`wandering_trader`、`piglin`、`zombified_piglin`、`enderman`、`iron_golem`、`snow_golem` 使用位于实际头部的 `local` 局部盒；末影龙、九头蛇（头+颈）以及 Cataclysm / EEEAB's Mobs / Legendary Monsters 的多部件 Boss 使用内置部件规则，详见[数据包 JSON 参数参考](README_DATAPACK.md)。未列入上述规则的原版生物没有内置规则文件，按默认判定：真实碰撞箱最大边长小于 1.0 格时整个碰撞箱为弱点，否则命中真实碰撞箱上部 1/3 即为爆头。多个文件对同一实体取并集，格式错误的文件整体跳过。字段与示例见[数据包 JSON 参数参考](README_DATAPACK.md)。**可选 TaCZ 集成：** 安装 TaCZ 时，TaCZ 枪械子弹在服务端也使用同一套 `xlvlib_headshot` 规则判定爆头（多方块部件启发式与数据包部件选择器、`head_ranges`（含 `local` 局部盒），否则按小碰撞箱整箱规则或真实碰撞箱上部 1/3），并据此更新 TaCZ 的爆头事件标记与爆头伤害倍率；在此期间，TACZ 自带的 `HeadShotAABB` 配置不再决定爆头判定。未安装 TaCZ 时，该兼容 Mixin 及配置会被跳过，不会加载任何 TaCZ 类，XLVLib 正常启动。**调试可视化：** 客户端开启原版 F3+B 调试碰撞箱时，会在可见实体上叠加黄色线框标出当前生效的爆头/弱点区域：配置了 `head_ranges` 的实体逐个显示其 `aabb`/`local` 范围盒（`local` 盒随 `getYRot()` 旋转），未配置范围的生物在真实碰撞箱最大边长小于 1.0 格时显示整个碰撞箱、否则显示真实碰撞箱上部 1/3，多部位实体不显示整体范围盒而只让弱点部件显示该部件自身的碰撞箱，其余部件与非生物不绘制；实体不可见或开启精简调试信息时不绘制，原版碰撞箱保持不变。**规则同步：** 服务端在玩家加入以及每次 `/reload` 时，把当前生效的爆头/弱点规则表（内置规则与已加载数据包规则合并后的结果，按实体 id 排序）下发给该玩家；客户端收到后先严格校验全部条目，再以单个不可变快照原子替换本地保存的服务端快照，F3+B 叠加层优先读取这份同步快照；断开连接时清除同步快照，没有服务端快照时回退到客户端本地规则表。同步数据只用于客户端调试叠加层，爆头/弱点的实际判定始终只在服务端使用服务端本地规则表完成。

[数据包 JSON 参数参考](README_DATAPACK.md)列出了五类配置的中英双语字段说明、必填项、默认值和示例。[卡牌开发指南](README_ADDON.md)和[裂罅指南](README_RIVEN.md)保留了旧版说明；0.5.1 的依赖与揭示规则以首页和新的参数参考为准。自定义界面见[槽位面板 API](README_PANEL_API.md)。

### 构建与许可

本分支使用 JDK 17。在 Linux/macOS 运行 `./gradlew build`，在 Windows 运行 `gradlew.bat build`。安装用 JAR 为 `build/libs/xlvlib-0.5.1-1.20.1.jar`；若下游项目需要本地官方映射开发包，运行 `devJar` 后取 `build/devlibs/` 中的产物，不要将开发包发给玩家。

推送 `v<mod_version>-<mc_version>` 标签会触发发布流程，发布说明取自[更新日志](CHANGELOG.md)中的对应章节。项目采用 GPL-3.0，见[许可证](LICENSE.md)。

## English

XLVLib is a reusable Minecraft library for weapon modification cards. It provides the installation rules, slot groups, capacity and polarity, fusion upgrades, the Teshin and Riven workbenches, and the client/server synchronization that ties them together. Content mods supply their own cards, art, weapon restrictions, and reward pools.

XLVLib does not require a particular content mod. The generic card API works without TaCZ or Tacz Attribute Add; TaCZ gun hooks are an optional integration. For examples, see [XLCustom](https://github.com/xlxyvergil/xlcustom) for general weapon cards and [Xlvergil’s Combat Customization](https://github.com/xlxyvergil/TaczCurios) for TaCZ gun cards.

## Install XLVLib 0.5.1

Download the JAR for your Minecraft version and loader from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/xlvlib) or GitHub Releases. Put it in `mods/` alongside any content mods you want to use. For multiplayer, install the matching builds on both the client and server.

| Minecraft | Loader | Java | Source branch | GitHub release |
| --- | --- | --- | --- | --- |
| 1.20.1 | Forge 47.x | 17 | **`1.20.1` (this branch)** | [xlvlib-0.5.1-1.20.1.jar](https://github.com/xlxyvergil/xlvlib/releases/tag/v0.5.1-1.20.1) |
| 1.21.1 | NeoForge 21.1.x | 21 | `1.21.1` | [xlvlib-0.5.1-1.21.1.jar](https://github.com/xlxyvergil/xlvlib/releases/tag/v0.5.1-1.21.1) |

The release JAR includes Fused Critical Core and SimpleBedrockModel; neither needs a separate download for XLVLib. JEI is optional and client-side.

**Upgrading to 0.5.1:** Back up your world and update your content mods at the same time. The library does not automatically migrate old Rift Silver item IDs, old datapack formats, or existing Rivens to the new format. See the [changelog](CHANGELOG.md#v051-1201).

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
    implementation fg.deobf("curse.maven:xlvlib-1853695:10679742")

    // NeoForge 1.21.1 (ModDevGradle): use this instead on that branch.
    // implementation "curse.maven:xlvlib-1853695:10679711"
}
```

Declare `xlvlib` as a required mod in your loader metadata. If you use the 0.5.1 formats, require a version range that includes 0.5.1 and only the later versions you support. Distribute your content mod separately rather than embedding XLVLib in it.

1. Register a host item extending `com.xlxyvergil.xlvlib.weapon.api.WeaponModItem` for a generic card. Add its variant under `data/<namespace>/weapon_mods/<path>.json` and create the configured stack with `ItemVariantStacks`. A datapack can configure variants but cannot register a new item host or a new effect type.
2. Use the code-registered slot groups `xlvlib:normal` (8 slots), `xlvlib:special` (1), and `xlvlib:arcane` (1), or register your own in code. Old `weapon_mod_slots/*.json` files are ignored. Use `xlvlib_modding` for install metadata and `maxLevel` for the fusion-rank cap.
3. Use `xlvlib_attribute_modifiers` and `xlvlib_triggered_effects` as top-level fields in the card variant JSON. Both support fusion-rank scaling. Built-in trigger types are `on_owner_kill` (owner kill), `on_owner_hurt` (owner deals damage), `on_equip` (server-side player main-hand equip/switch), `on_headshot` (gun headshot), `on_gun_kill` (gun kill), and `on_headshot_kill` (gun headshot kill); the last three use optional TaCZ integration. Content mods register exclusive types with `TriggeredEffects.registerType(typeId, displayName)` and call `TriggeredEffects.apply` from their own trigger entry; bow/crossbow hit and headshot types also call `BowEngine.registerHitTriggerType(typeId)` or `BowEngine.registerHeadshotTriggerType(typeId)` so the bow engine dispatches them at its generic hit/headshot event points, snapshots card definitions at shot time and persists them with the arrow.
4. Define Riven pools under `data/<namespace>/riven_pools/<path>.json`. Each pool must declare `result` with both `item` (the registered host ID) and `variant` (the card variant ID). The Riven workbench reveals the result of the pool it rolls.
5. To add rewards to the shared `xlvlib:rift_silver`, provide `data/<namespace>/rift_silver/entries.json` with an `entries` array of `{ "item": "…", "variant": "…", "weight": 1 }` entries. Use a positive integer weight. One use makes one weighted draw across eligible contributions from installed packs.
6. **Headshot and weak-point rules:** Configure bow/crossbow headshot classification in `data/<namespace>/xlvlib_headshot/<path>.json`. For multipart entities, name weak-point parts by parent entity type with `parts.names`, `parts.classes` (superclass chain included) or `parts.indices`; the built-in heuristic also treats a part whose extracted name or class simple name contains `head` or `core` as a weak point. For regular entities, `head_ranges` defines weak-point boxes with an optional per-range `space` field: `"aabb"` (the default; `[0,1]` fractions normalized to the target's real `getBoundingBox()` collision box, out-of-range coordinates clamped) or `"local"` (block coordinates relative to the entity's feet `position()`, +Y up, +Z along the body facing direction, +X to the side, with the hit offset rotated around Y by `getYRot()`); missing every range box means no headshot; without configured ranges, an entity whose real collision box has its largest dimension below 1.0 blocks (smaller than 1×1×1) has its whole collision box counted as a weak point, and every other entity has the upper third of the collision box as a headshot. Built-in vanilla rules ship for `slime`, `shulker`, `ghast`, `guardian`, `elder_guardian`, `cod`, `salmon`, `tropical_fish`, `pufferfish`, `silverfish`, `vex`, `endermite`, `cave_spider`, `chicken`, `rabbit`, `cat`, `ocelot`, `wolf`, `fox`, `parrot`, `bat`, `bee`, `allay`, `axolotl`, `frog`, `tadpole`, `dolphin`, `squid`, `glow_squid`, `spider`, `turtle` (the entire body is a weak point) and `villager`, `wandering_trader`, `piglin`, `zombified_piglin`, `enderman`, `iron_golem`, `snow_golem` (local head boxes at the actual head); the ender dragon, hydra (heads and necks) and the multipart bosses from Cataclysm / EEEAB's Mobs / Legendary Monsters use built-in part rules; see the datapack reference. Vanilla mobs not listed above ship without a built-in rule and use the default rule: a real collision box whose largest dimension is below 1.0 blocks is a whole-body weak point, otherwise a hit in the upper third of the real collision box is a headshot. Files for the same entity are merged as a union, and a malformed file is skipped as a whole. See the [Datapack JSON Reference](README_DATAPACK.md) for fields and examples. **Optional TaCZ integration:** when TaCZ is installed, TaCZ gun bullets also evaluate headshots on the server with the same `xlvlib_headshot` rules (multipart part heuristic and datapack part selectors, `head_ranges` including `local` head boxes, otherwise the small-hitbox whole-box rule or the upper third of the real collision box), which drives TaCZ's headshot event flags and headshot damage multiplier; while this compatibility applies, TaCZ's built-in `HeadShotAABB` config no longer decides headshot classification. When TaCZ is absent, the compatibility mixin and its config are skipped, no TaCZ class is loaded, and XLVLib starts normally. **Debug visualization:** with the vanilla F3+B hitbox debug overlay enabled, the client adds yellow wireframes over visible entities to show the active headshot/weak-point regions: entities with configured `head_ranges` show each `aabb`/`local` box (`local` boxes rotate with `getYRot()`), creatures without configured ranges show their whole real collision box when its largest dimension is below 1.0 blocks and otherwise the upper third of it, multipart entities draw no whole-entity range box and only their weak-point parts show that part's own bounding box, while other parts and non-living entities without configured ranges draw nothing. Nothing is drawn for invisible entities or with reduced debug info, and vanilla's hitboxes stay untouched. **Rule syncing:** when a player joins and on every `/reload`, the server sends that player the effective headshot/weak-point rule table (the built-in rules merged with the loaded datapack rules, sorted by entity id). After strictly validating every entry, the client atomically replaces its stored server snapshot with one immutable map, and the F3+B overlay reads that synced snapshot first. The snapshot is cleared on disconnect; without a server snapshot, debug display falls back to the client's local rule table. Synced data only feeds the client debug overlay: actual headshot/weak-point classification always runs on the server with the server's local rule table.

### Reference guides

- [Datapack JSON Reference](README_DATAPACK.md): bilingual field definitions, requirements, defaults, and examples for modifiers, triggered effects, headshot/weak-point rules, Riven pools, and Rift Silver rewards.
- [Card Author Guide](README_ADDON.md): host registration, variants, assets, and optional gun hooks. The guide still contains 0.4.x references; use the dependency coordinates above.
- [Riven Guide](README_RIVEN.md): historical background on hosts and affixes. For current reveal behavior, use the 0.5.1 JSON reference.
- [Slot Panel API](README_PANEL_API.md): custom Modify-page slot layouts and rendering for this loader.

## Build from source

Use JDK 17 for this branch. Run `./gradlew build` on Linux/macOS or `gradlew.bat build` on Windows. The installable JAR is `build/libs/xlvlib-0.5.1-1.20.1.jar`. For local development against an official-mapped library JAR, run the `devJar` task and use the artifact in `build/devlibs/` instead; do not distribute that JAR to players.

Pushing a `v<mod_version>-<mc_version>` tag runs the release workflow. The matching [changelog](CHANGELOG.md) section supplies the release notes.

## License

GPL-3.0. See [LICENSE.md](LICENSE.md).
