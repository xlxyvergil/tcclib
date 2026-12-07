# 更新日志

发布到 Modrinth / CurseForge 时优先使用本文件里的版本小节，匹配顺序：

1. tag 全名，例如 `## v0.1.1-1.20.1`
2. 去掉前导 `v` 的 tag，例如 `## 0.1.1-1.20.1`
3. gradle.properties 里的 `mod_version`，例如 `## 0.1.1`

同一段落同时用于 GitHub Release、Modrinth 与 CurseForge 的更新说明：发布前改这里就够了，不再从提交历史拼文案。

对外坐标：`com.xlxyvergil:tcclib-<minecraft_version>:<mod_version>`（编译用，不含内嵌件），
以及 `com.xlxyvergil:tcclib-<minecraft_version>-prod:<mod_version>`（生产构件，已内嵌 Fused Critical Core）。
发布文件名为 `tcclib-<mod_version>.jar`；tag 写成 `v<mod_version>-<minecraft_version>`。

## v0.1.4-1.20.1

### 中文

适用于 Forge 1.20.1。

#### 修复

- 单人游戏里的配置同步自激：客户端应用服务端下发的配置时会写盘，写盘唤醒 Forge 的 `FileWatcher`，其重载派发 `ModConfigEvent.Reloading`；本库的重载监听据此把配置再广播给所有玩家，而单人游戏里客户端与内置服务端同处一个 JVM、共用同一个 config 目录，于是「应用 → 写盘 → 重载 → 广播 → 再应用」永不终止（1.21.1 那条线因为灌 spec 时还会同步派发一次 `Reloading`，实测成 65 次/秒并刷爆日志；本线不刷屏，因为 Forge 的 `ConfigTracker` 不打印，但环一样在跑）。现在 `LibConfig.applySynced` 对同一份正文幂等：不写盘、不重读文件。
- 同步不再无条件写盘：配置正文与磁盘内容一致时跳过写入，避免无谓唤醒 `FileWatcher`。
- 饰品 tooltip 摘掉 Curios 画的槽位属性段标题（`curios.modifiers.<槽位>`，覆盖 `tcc_slot` / `tcc_tdk` / `tcc_3rd` / `tcc_kb`）：空段时它只是一条光秃秃的标题，有内容时又与内容模组自己的属性行重复，缺槽位 lang 时还会退化成原始 key。段下的原版属性修饰符行保留。

### English

Supported version: Forge 1.20.1.

#### Fixed

- Config-sync feedback loop in singleplayer: applying the server-synced config writes the file, which wakes Forge's `FileWatcher`; its reload dispatches `ModConfigEvent.Reloading`, our reload listener broadcasts the config to all players, and since singleplayer keeps the client and the integrated server in one JVM with a shared config directory, "apply → write → reload → broadcast → apply" never ends (the 1.21.1 line also dispatches a synchronous `Reloading` while applying, which turned this into 65 rounds/s and jammed the log; this line stays silent only because Forge's `ConfigTracker` does not log, but the loop runs all the same). `LibConfig.applySynced` is now idempotent for the same content: no disk write, no re-reading the file.
- The sync no longer writes the config file unconditionally: when the text already matches the file it is skipped, so the `FileWatcher` is not woken up for nothing.
- Curio tooltips no longer show Curios' slot attribute section headers (`curios.modifiers.<slot>` for `tcc_slot` / `tcc_tdk` / `tcc_3rd` / `tcc_kb`): an empty section rendered a bare header, a filled one duplicated the content mods' own attribute lines, and a missing slot lang degraded it into a raw translation key. The vanilla attribute modifier lines underneath are kept.

## v0.1.3-1.20.1

### 中文

适用于 Forge 1.20.1。

#### 修复

- 修复单机（集成服）进入世界后变体定义全部丢失的问题：客户端原本在「登出」时清空变体定义表，而建图过程中的数据包装载与登出事件之间没有先后保证，实测出现过「已装载 74 条」后 0.36 秒就被「表已清空」抹掉的时序，集成服在玩家加入时读到空表便跳过同步，于是 JEI 进化配方（48 条全部解析失败→0 条展示配方）、变体物品模型与 tooltip 都拿不到定义。
- 现在只在**连接远程服务器**时清表（登录事件），单机/局域网主机的本地数据包定义保留；换服时仍由服务端快照整体替换。

#### 构建

- 产物版本号 0.1.3；内嵌的 Fused Critical Core 仍为 1.0.3。

### English

Supported version: Forge 1.20.1.

#### Fixed

- Singleplayer (integrated server) no longer loses every variant definition after joining a world. The client used to clear the variant table on logout, but datapack loading during world creation and the logout event have no guaranteed ordering: logs showed "loaded 74" followed 0.36 s later by "table cleared", after which the integrated server read an empty table and skipped the sync, leaving JEI evolution recipes (all 48 stacks failed to resolve → 0 shown recipes), variant item models and tooltips without definitions.
- The table is now cleared only when connecting to a **remote** server (login event), so singleplayer/LAN host definitions from the local datapack survive; switching servers still replaces the table wholesale from the server snapshot.

#### Build

- Artifact version 0.1.3; bundled Fused Critical Core stays at 1.0.3.

## v0.1.2-1.20.1

### 中文

适用于 Forge 1.20.1。

#### 修复

- 变体定义改为服务端权威下发：客户端不再读取本地 `data/`（此前客户端重载器按 `assets` 根枚举，永远读不到变体定义，导致多人服与客户端资源重载后变体恒为 0 条）。
- 修复空表覆盖：客户端资源重载或收到空表时不再清空已同步的变体表。
- 修复 tooltip 缺键显示原始语言键的问题；清理语言文件里的注释伪键。
- 网络协议升级到 5（旧版客户端会被拒绝连接，需与下游 mod 同批升级）。

#### 构建

- 产物版本号 0.1.2；内嵌的 Fused Critical Core 仍为 1.0.3。

### English

Supported version: Forge 1.20.1.

#### Fixed

- Variant definitions are now pushed by the server; the client no longer reads local `data/` (its reload listener enumerated the `assets` root, so variants were always empty on multiplayer servers and after client resource reloads).
- An empty variant snapshot no longer overwrites a populated table after a client resource reload.
- Tooltips no longer show raw translation keys; comment pseudo-keys were removed from the language files.
- Network protocol bumped to 5 (old clients are rejected; update all mods together).

#### Build

- Artifact version is 0.1.2; the bundled Fused Critical Core stays at 1.0.3.

## v0.1.1-1.20.1

### 中文

适用于 Forge 1.20.1。

#### 修复

- 补回「全属性加成黑名单」（`attribute_bonus_blacklist`）的默认属性清单：拆库时漏迁，导致全属性饰品会把后坐力、扩散、移动速度等一起当成加成。
- 新增 `golden_buff_blacklist` 与 `discipline_buff_blacklist` 两个配置段，并接入增益 / 减益效果池的过滤。
- 新增 `rarity.tcclib_rift` 与 `rarity.tcclib_rift_legacy` 语言键，第三方 tooltip 渲染器不再显示成裸键名。

#### 构建

- 产物版本号改为取自 `mod_version`，不再在 `build.gradle` 里写死。
- 内嵌的 Fused Critical Core 仍为 1.0.3。

### English

Supported version: Forge 1.20.1.

#### Fixed

- Restored the default attribute list for the all-attribute bonus blacklist (`attribute_bonus_blacklist`); it was lost when the library was split out, which let all-attribute curios boost recoil, spread and movement speed as if they were buffs.
- Added the `golden_buff_blacklist` and `discipline_buff_blacklist` sections and wired them into the beneficial / harmful effect pools.
- Added the `rarity.tcclib_rift` and `rarity.tcclib_rift_legacy` language keys so third-party tooltip renderers no longer print raw keys.

#### Build

- The artifact version now comes from `mod_version` instead of being hardcoded in `build.gradle`.

## v0.1.0-1.20.1

### 中文

适用于 Forge 1.20.1。

#### 新增

- 首个版本：把 TACZ Curios 与 XLVerGil Baubles 共用的基础代码抽成独立库。
- 变体系统：`data/<命名空间>/curio_variants/*.json` 描述每个变体的档位、稀有度、栏位、贴图与属性；`VariantStacks` 负责造栈、`ItemVariantKey` 统一取键，变体标记写进物品数据（1.20.1 写 NBT 的 `tcc_variant` / `tcc_series`，1.21.1 写 `minecraft:custom_data` 的同名字段）。
- 客户端表现：模型谓词 `tcclib:variant` 驱动双层贴图（底层图标 + 稀有度边框），`VariantSubtypeInterpreter` 让 JEI 把不同变体识别为不同子类型。
- 变体定义由客户端与服务端各自读取本地的 jar 内资源，不依赖服务端下发；新增变体只需加数据包条目。
- 稀有度扩展：新增 `tcclib:rift` 与 `tcclib:rift_legacy` 两档。
- 天火系列状态效果，以及针对这些效果的移除保护。
- 网络层、配置框架，以及枪械 / Curios 的兼容工具。

#### 注意

- 本库不提供独立的游戏内容，需配合 TACZ Curios 1.6.0+ 或 XLVerGil Baubles 0.1.0+ 使用。
- 必需依赖：Curios、TACZ、TACZ Attribute Add；JEI 为可选。
- Fused Critical Core 已内嵌（1.20.1 为 1.0.3），无需单独安装。

### English

Supported version: Forge 1.20.1.

#### Added

- First release: the shared base code of TACZ Curios and XLVerGil Baubles, extracted into a standalone library.
- Variant system: `data/<namespace>/curio_variants/*.json` describes each variant's tier, rarity, slot, texture and stats. `VariantStacks` builds the item stacks, `ItemVariantKey` is the single source for variant keys, and the variant markers live in the item data (`tcc_variant` / `tcc_series` in NBT on 1.20.1, the same fields in `minecraft:custom_data` on 1.21.1).
- Client side: the `tcclib:variant` model predicate drives the two-layer texture (base icon plus rarity border), and `VariantSubtypeInterpreter` makes JEI treat each variant as its own item subtype.
- Variant definitions are read from the mod jar on both sides; nothing is pushed by the server, so adding variants only means adding datapack entries.
- New rarities: `tcclib:rift` and `tcclib:rift_legacy`.
- The Heaven Fire status effects, plus protection against having them removed.
- Networking, a config framework, and gun / Curios compatibility helpers.

#### Notes

- The library ships no standalone content; it is used by TACZ Curios 1.6.0+ and XLVerGil Baubles 0.1.0+.
- Required dependencies: Curios, TACZ, TACZ Attribute Add. JEI is optional.
- Fused Critical Core (1.0.3 on 1.20.1) is bundled and needs no separate install.
