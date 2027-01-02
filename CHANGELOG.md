# 更新日志

发布到 CurseForge 时优先使用本文件里的版本小节，匹配顺序：

1. tag 全名，例如 `## v0.1.1-1.21.1`
2. 去掉前导 `v` 的 tag，例如 `## 0.1.1-1.21.1`
3. gradle.properties 里的 `mod_version`，例如 `## 0.1.1`

同一段落同时用于 GitHub Release 与 CurseForge 的更新说明：发布前改这里就够了，不再从提交历史拼文案。

对外坐标：`com.xlxyvergil:xlvlib-<minecraft_version>:<mod_version>` 与
`com.xlxyvergil:xlvlib-<minecraft_version>-prod:<mod_version>`（1.21.1 运行期即官方映射，两者是同一个 jar）。
自 0.2.0 起重新以 jarJar 内嵌 Fused Critical Core（1.0.4）与 SimpleBedrockModel（2.6.2）。
发布文件名为 `xlvlib-<mod_version>-<minecraft_version>.jar`；tag 写成 `v<mod_version>-<minecraft_version>`。

## v0.5.8-1.21.1

### 中文

适用于 NeoForge 1.21.1。

- **存储键与命名迁移（不兼容旧存档）**：改装状态、装配列表、变体/系列、裂罅数据、工作台赤毒、融合容器池与网络通道等旧的第三方内容命名空间标识统一改为 `xlvlib_*` / `xlvlib:*`，不提供旧存档迁移，请备份世界后使用新存档或重新获取相关物品。
- 清理剩余的旧内容模组命名注释、示例与文档，统一为通用 XLVLib 表述；裂罅开发指南按当前数据包与宿主结构重写。

### English

For NeoForge 1.21.1.

- **Storage key and naming migration (no save compatibility)**: legacy third-party content-namespace identifiers for modding state, installed mods, variant/series, Riven data, workbench Kuva, fusion vessel pool and network channels are now `xlvlib_*` / `xlvlib:*`. Old saves are not migrated; back up worlds and use new saves or reacquire affected items.
- Removed the remaining legacy content-mod naming from comments, examples and docs in favor of generic XLVLib wording, and rewrote the Riven developer guide for the current datapack and host structure.

## v0.5.6-1.21.1

### 中文

适用于 NeoForge 1.21.1。

- 新增统一护盾系统与 HUD：所有活体可通过 `xlvlib:shield_capacity`、恢复倍率、恢复延迟和破盾额外延迟等属性获得护盾，支持受击吸收、破盾门控、延迟恢复、恢复峰值、实体持久化与 `ShieldApi` / `ShieldListener` 公共接口；护盾直接承受 `CombatRule` 处理后的伤害，规则减免对护盾同样生效。NeoForge 护盾在 `LivingDamageEvent.Pre`（金心之前、扣血之前）结算，HUD 与快捷栏左侧对齐并隔离持枪姿态影响。
- 扩充武器改装框架：重构改装件完整定义 ID 与卡牌数据，新增 `SlotProvider`、跨模组套装定义与逐槽套装查询、套装可选翻译键，改装卡、tooltip 与催化材料支持下游扩展；新增泰辛工作台原生页面与共享改装会话，并修正工作台 tooltip 的物品栈上下文与重复出售行。
- 统一展示与排序规则：普通道具由 Lib 统一渲染 tooltip 并声明稀有度，商店名称颜色改用稀有度色码，创造页物品栈按宿主分组与稀有度统一排序；新增裂罅类型定义管理与校验，修正近战武器口径与可改装判定。
- 扩充爆头与弱点规则：支持跨模组多部件 Boss、末影龙与九头蛇颈部及 SRG 部件名回退，新增钢铁守护者弱点规则；更新碰撞箱显示、小碰撞箱判定与 F3+B 弱点部件绘制。

### English

For NeoForge 1.21.1.

- Added a unified shield system and HUD: all living entities can use `xlvlib:shield_capacity`, regeneration multiplier, regeneration delay and break extra delay attributes for shield absorption, break gating, delayed regeneration, peak tracking, entity persistence and the public `ShieldApi` / `ShieldListener` interfaces. Shields take damage after `CombatRule` processing, so combat mitigation also applies to shields. On NeoForge, shields settle in `LivingDamageEvent.Pre` (before golden hearts, before health); the HUD aligns to the left edge of the hotbar and ignores held-item HUD pose transforms.
- Expanded the weapon modification framework: reworked full definition IDs and mod card data, added `SlotProvider`, cross-mod set definitions with per-slot set queries and optional set translation keys, and made mod cards, tooltips and catalyze materials extensible for addons. Added native Teshin workbench pages and shared modding sessions, and fixed workbench tooltip stack context and duplicate sell lines.
- Unified display and sorting rules: standard items now use Lib tooltips with rarity declarations, shop name colors follow rarity colors, and creative tab stacks are sorted by host group and rarity. Added riven type definition management and validation, and corrected melee weapon categories and modifiable checks.
- Expanded headshot and weak-point rules: support for cross-mod multipart bosses, the Ender Dragon, hydra necks and SRG part-name fallback, plus a Steel Guardian weak-point rule. Updated hitbox overlay geometry, small-hitbox detection and F3+B weak-point part rendering.

## v0.5.5-1.21.1

### 中文

适用于 NeoForge 1.21.1。

- 奥罗金催化剂与 Forma 增加 tooltip 功能说明：催化剂写明催化效果（每把武器一次，改装容量上限由 30 提升至 60，状态永久保留），Forma 写明极化规则（为空改装槽设置极性，同极性容量消耗 -50%、异极性 +25%，每个空槽消耗 1 个），两者均标注使用入口为泰辛工作台的改装面板。
- 两个材料改为独立物品类（`modding.OrokinCatalystItem`、`modding.FormaItem`），注册表中的全限定类名改为显式 import。

### English

For NeoForge 1.21.1.

- The Orokin Catalyst and Forma tooltips now explain what they do. The Catalyst line states that it permanently catalyzes the current weapon (once per weapon, modding capacity cap raised from 30 to 60, the state is kept forever); the Forma lines state the polarization rules (sets the polarity of an empty mod slot, matching polarity costs 50% capacity, mismatched polarity costs 125%, one Forma per empty slot). Both point to the Teshin Workbench modding panel as the place to use them.
- Both materials now use dedicated item classes (`modding.OrokinCatalystItem`, `modding.FormaItem`), and the registry references them through explicit imports instead of fully-qualified names.

## v0.5.4-1.21.1

- 修复玩家异常断线时，工作台强化栏、改装栏和出售暂存区的物品可能丢失的问题。正常关闭界面时，物品优先放回背包，放不下的部分掉在脚下；断线或死亡时，物品按原版规则掉落在玩家所在位置。
- 已安装的改装件随武器一起归还或掉落，不会单独再掉一份。本次修复不包含服务端崩溃或进程被强制结束后的物品恢复。

## v0.5.3-1.21.1

- JSON 药水效果保持两类通用机制：`xlvlib_triggered_effects` 触发时即时读取卡牌等级计算并施加等级；`xlvlib_stack_effects` 使用 `effects_by_rank` 显式映射卡牌等级到具体 Buff，按原生 amplifier 叠层并封顶刷新。
- 普通触发效果与弓命中改为按当前装备卡牌读取实时等级，不再使用射出瞬间的最终强度快照；移除旧箭矢效果快照字段。
- 连击 HUD：连击倍率与连击数改为同排显示、统一颜色并放大 30%，计时条移至文本下方并限制在文本宽度内、固定颜色且无背景；连击计数上限 220（最高 12×）。
- 新增裂罅碎银的 JEI 产出页：一页列出使用后可能获得的全部改装件，按稀有度与权重分组显示每组概率，悬停产物显示概率与数量；在裂罅碎银上按 U 或在产物上按 R 均可打开。
- 裂罅碎银的有效条目由服务端同步给客户端（登录与 `/reload`），展示概率与实际抽取口径一致。
- 修复玩家退出服务器时的连击状态清理：移除退出清理监听，连击事件统一复用已取得的状态。

## v0.5.2-1.21.1

- 15 个属性型药水效果改用原版属性修饰符，便于兼容的界面显示「当生效后」加成。每级数值固定为原默认值，旧配置中的 `effect_value` 不再生效。
- 补齐全部 16 个保留效果的中英文说明，包括气息遮蔽的 64 格脱战范围和造成伤害后的 5 秒时长限制。
- 移除天火流血、延迟判定及对应配置与资源，保留天火强化。升级前请检查引用这两个旧效果的脚本和数据包，客户端与服务端同步更新。

## v0.5.1-1.21.1

### 中文

适用于 NeoForge 1.21.1。

- modid 由 `tcclib` 改为 `xlvlib`：资源命名空间（`assets/xlvlib`、`data/xlvlib`、`xlvlib:` 物品／方块／效果／属性／槽组 id）、翻译键前缀（`xlvlib.*`）、配置文件（`xlvlib-common.toml`）、Maven 坐标与产物（`xlvlib-<mc>`、`xlvlib-<version>-<mc>.jar`）、mixin／refmap 名、数据包与 NBT 字段（`xlvlib_*`、`xlcc_*`）、网络 payload id，以及 Java 包／类（`com.xlxyvergil.xlvlib`、`Xlvlib`）一并迁移。
- CurseForge 项目 slug 改为 `xlvlib`：<https://www.curseforge.com/minecraft/mc-mods/xlvlib>。
- 依赖本库的内容模组需同步更新 modid／命名空间／包名引用；旧存档中的 `tcclib:` 物品、旧配置与旧数据包不自动迁移，请先备份。
- 泰辛工作台更换极性不再要求槽位为空；改后若容量不足，只自动卸下被改极性槽位的改装件到玩家背包，放不下则掉落在玩家身边。

### English

For NeoForge 1.21.1.

- The mod id changed from `tcclib` to `xlvlib`: resource namespaces (`assets/xlvlib`, `data/xlvlib`, `xlvlib:` item/block/effect/attribute/slot-group ids), translation key prefixes (`xlvlib.*`), config file (`xlvlib-common.toml`), Maven coordinates and artifacts (`xlvlib-<mc>`, `xlvlib-<version>-<mc>.jar`), mixin/refmap names, datapack and NBT fields (`xlvlib_*`, `xlcc_*`), network payload ids, and Java packages/classes (`com.xlxyvergil.xlvlib`, `Xlvlib`) were migrated together.
- CurseForge project slug is now `xlvlib`: <https://www.curseforge.com/minecraft/mc-mods/xlvlib>.
- Content mods depending on this library must update their mod id / namespace / package references; old `tcclib:` items, configs and datapacks are not migrated automatically. Back up saves first.
- Changing a slot's polarity in the Teshin workbench no longer requires an empty slot; if the build exceeds capacity afterwards, only the card in the changed slot is uninstalled to the player's inventory (or dropped next to the player if the inventory is full).

## v0.5.0-1.21.1

### 中文

适用于 NeoForge 1.21.1。

- 新增卡牌静态属性 `xlvlib_attribute_modifiers` 和触发 Buff `xlvlib_triggered_effects`，支持融合等级缩放；爆头、枪械击杀和持有者击杀可按数据包定义触发。
- 新增共享的 `xlvlib:rift_silver`，合并已安装内容模组的掉落贡献，按权重抽一次。裂罅池现在必须通过 `result` 指定宿主物品和变体，工作台按实际抽中的池揭示。
- 镐、锹、锄和重锤纳入近战武器判定；裂罅属性保留 NeoForge 原生注册 ID。
- 请与支持新格式的内容模组版本一起更新，并先备份存档。旧碎银物品 ID、旧数据包和旧裂罅不提供自动迁移。

### English

For NeoForge 1.21.1.

- Added `xlvlib_attribute_modifiers` and `xlvlib_triggered_effects` for data-driven card modifiers and rank-scaled buffs on headshots, gun kills, and owner kills.
- Added shared Rift Silver (`xlvlib:rift_silver`), which rolls once across weighted entries from installed content mods. Riven pools now require an explicit `result` item and variant, and the workbench reveals the result of the pool it rolled.
- Pickaxes, shovels, hoes, and maces now qualify as melee weapons. Riven attributes keep their native NeoForge registry IDs.
- Update alongside compatible content mods and back up your world. Old Rift Silver IDs, datapacks, and Rivens are not migrated automatically.

## v0.4.1-1.21.1

### 中文

适用于 NeoForge 1.21.1。

- 卡牌出售价现在也显示在普通物品 tooltip 中：在限定行之后追加「可换取 N 内融核心」，按该卡牌栈自身的稀有度与当前融合等级实时计算。Lv.0 显示基础售价，升级后的卡牌显示对应等级的实际售价，不可出售的卡牌不显示。
- 出售价统一由 `FusionUpgradeUtil.sellValue` 现算、由普通物品 tooltip 输出；JEI「泰辛商店：可出售」页不单独注册售价回调，悬停直接复用同一个物品 tooltip。可出售页仍只列每个变体的 Lv.0 基础栈，不按等级铺开条目；内融容器示例按内部核心数计价，工作台出售区也使用同一份计算，三处口径一致且不会重复显示。

### English

For NeoForge 1.21.1.

- Card sell values now also appear in normal item tooltips: "Yields N Core Fusion" is appended after the restriction lines and calculated from the stack's own rarity and current fusion rank. Lv.0 shows the base price, upgraded cards show the actual price for their rank, and unsellable cards show nothing.
- Sell values are calculated solely by `FusionUpgradeUtil.sellValue` and rendered by the normal item tooltip. The JEI "Teshin Shop: Sellable" page no longer registers its own price callback and reuses that same item tooltip. The sellable page still lists each variant once as its Lv.0 base stack instead of expanding every rank; the Fusion Vessel example is valued by its stored core count, and the workbench sell area uses the same calculation, so all three stay consistent and the line is never duplicated.

## v0.4.0-1.21.1

### 中文

适用于 NeoForge 1.21.1。

- 将通用改装系统、卡牌安装校验、槽位注册、容量与极性、奥罗金催化剂和 Forma 迁入 XLVLib。内容模组可以通过库 API 注册自己的改装件；TaCZ 和 TAA 集成可选。
- 泰辛工作台改装面板仅在模块放不下时分页；安装事务由服务端确认后提交。
- 自研粒子与泛光替代 Photon；修复粒子自然退出后未释放配额，以及特效恢复 GL 状态时引发的物品与 HUD 渲染异常。
- 修复「极佳」画质下粒子穿过不透明方块：粒子和泛光在透明合成清除世界深度前绘制。
- 旧 `xlcc:` 库级改装数据不自动迁移；更新已有世界前请备份。

### English

For NeoForge 1.21.1.

- XLVLib now owns equipment modding, installation validation, slot registration, capacity and polarities, the Orokin Catalyst, and Forma. Add-ons can register their own mods; TaCZ and TAA integrations are optional.
- The Teshin modding panel paginates only when modules overflow. Installations commit after server-side validation.
- Replaced Photon with an internal particle and bloom renderer. Fixed particle capacity not being reclaimed on expiry and GL state restoration that could corrupt item and HUD rendering.
- Fixed particles showing through opaque blocks in Fabulous mode by rendering particles and bloom before the transparency composite clears world depth.
- Legacy library-level `xlcc:` modding data is not migrated automatically. Back up existing worlds before upgrading.

## v0.3.1-1.21.1

### 中文

适用于 NeoForge 1.21.1，与 1.20.1 线 v0.3.1 对齐。

#### 变更

- **融合等级完全由变体 JSON 决定**：变体定义顶层可选非负整数 `maxLevel` 是唯一等级上限来源；删除按稀有度推导的 `Provider#maxLevel`、`WeaponModRegistry` 与全部旧默认行为。
- 未配置即无等级系统：不显示等级行、不可融合升级；非法配置诊断后按无等级处理。EBC、升级费用、属性倍率与既有 NBT 读取规则保留。

#### 新增

- `RivenItem#onRivenRerolled(ItemStack, RandomSource)` 通用裂罅循环成功钩子；仅成功写回新词条后调用，失败不调用。

### English

For NeoForge 1.21.1, aligned with the 1.20.1 line.

#### Changed

- **Variant JSON is the only source of fusion rank caps**: optional top-level non-negative `maxLevel`; rarity-based rank defaults, `Provider#maxLevel` and `WeaponModRegistry` were removed. Missing `maxLevel` means no rank system; invalid values are diagnosed and treated as no levels.

#### Added

- `RivenItem#onRivenRerolled(ItemStack, RandomSource)` success-only Riven reroll hook.

## v0.3.0-1.21.1

### 中文

适用于 NeoForge 1.21.1（21.1.248）。与 1.20.1 线 v0.3.0 对齐。**下游模组需升级到 XLVLib 0.3.0，并按新契约提供槽位数据/模块。**

#### 新增

- **数据包槽位体系与动态同步**：`data/<ns>/weapon_mod_slots/<path>.json` 定义槽位，变体以 `slotGroups` 声明归属；删除代码槽位注册、槽组 resolver 与默认 normal 回退；统一 `xlvlib:main` 协议版本升为 `"8"`，新增 `WeaponModSlotTooltip.lines(stack)`。
- **严格槽位面板模块 API**：`WeaponModPanelModule` / `ClientWeaponModPanelModule` 按槽组认领，声明唯一正整数 `order` 与自身 `size`，只提供盒内局部坐标；XLVLib 分配不重叠区域、保留 10px 模块间隔、以玩家背包中轴居中并严格拒绝越界或旧 `weaponSlot` 声明，无旧布局回退。
- **安装校验与显示等级**：新增通用 `WeaponModInstallValidator` / `WeaponModInstallRules`；`EngineSettings.Provider.displayRankOffset()` 默认 0，仅影响强化页、消息与 tooltip 呈现。
- **调试配置**：`[weapon_mod_panel] show_module_frame` 默认 `false`，仅在调试模块范围时开启。

#### 变更

- 武器格归 XLVLib 所有，固定在全部模块上方 10px 并与模块共同对齐背包中轴，不再由模块声明。
- 泰辛改装页已装卡 tooltip 走原版 `ItemStack` 组件管线，保留极性图标等客户端组件；保留 LDLib2 底图绘制前 `flush` 修复。
- 库创造页只展示公共设施，裂罅卡与样品交由内容模组展示。
- 完整模块契约、NeoForge 客户端注册方式与严格失败规则见 `README_PANEL_API.md`。

### English

For NeoForge 1.21.1 (21.1.248), aligned with the 1.20.1 line. **Downstream mods must upgrade to XLVLib 0.3.0 and provide slot data/modules under the new contract.**

#### Added

- **Datapack slot definitions and dynamic sync**: slot groups live under `data/<ns>/weapon_mod_slots/` and variants declare `slotGroups`; code registration, resolvers and the default normal fallback were removed. The unified `xlvlib:main` protocol is now `"8"`, and `WeaponModSlotTooltip.lines(stack)` was added.
- **Strict panel modules**: `WeaponModPanelModule` / `ClientWeaponModPanelModule` claim slot groups, declare unique positive `order` and their own `size`, and provide box-local positions only. XLVLib allocates non-overlapping boxes with 10px gaps, centers modules and the library-owned weapon slot on the inventory axis, and strictly rejects out-of-bounds or legacy `weaponSlot` declarations with no fallback.
- **Install validators and display rank**: generic `WeaponModInstallValidator` / `WeaponModInstallRules`; `displayRankOffset()` defaults to 0 and affects presentation only.
- **Debug option**: `[weapon_mod_panel] show_module_frame` defaults to `false`.

#### Changed

- The weapon slot belongs to XLVLib above all modules with a 10px gap and shares the inventory center axis.
- Installed-card tooltips in the Modify page use the native `ItemStack` component pipeline, preserving custom icons; the LDLib2 pre-blit `flush` fix is retained.
- The library creative tab shows shared facilities only; Riven cards and samples belong to content mods.
- See `README_PANEL_API.md` for the full NeoForge contract and strict failure rules.

## v0.2.0-1.21.1

### 中文

适用于 NeoForge 1.21.1（21.1.248）。与 1.20.1 线 v0.2.0 对齐。

#### 新增

- **通用普通物品变体层**（`com.xlxyvergil.xlvlib.variant.plain.*`，与 Curios 无关，纯加法）：`ItemVariantDefinition`（不读、不要求 `slot` 字段）、`ItemVariantDatapackSource`（按目录登记的独立数据包加载源，支持任意命名空间，空表为合法结果）、`ItemVariantNbt`（`xlvlib_variant`/`xlvlib_series`，经 `ItemNbtHelper` 读写 1.21.1 的 `custom_data` 组件）、`ItemVariantStacks`。
- **客户端助手**：`client.ItemVariantModelProperties`（谓词名由调用方给出，每物品独立绑定）、`client.ItemVariantSubtypeInterpreter`（JEI 子类型）。
- **按源同步**：新增 `net.ItemVariantSyncS2CPacket`（NeoForge Payload，`xlvlib:sync_item_variants`），在 `OnDatapackSyncEvent` 登录/重载时按已登记源逐个下发；新源即使为空也发送（空表照实清空客户端本源）。
- **1.21.1 适配**：`ItemVariantStacks` 造栈时把变体定义的稀有度写入 `DataComponents.RARITY`（1.21.1 的 `Item` 不再有 `getRarity(ItemStack)` 可覆写）；`ItemVariantDatapackSource` 挂 `NeoForge.EVENT_BUS` 的 `AddReloadListenerEvent`；`ItemVariantStacks` 用 `BuiltInRegistries.ITEM`。

#### 变更

- `LibNet.PROTOCOL_VERSION` 由 `"5"` 升为 `"6"`（新增按源通用变体同步包）。**下游需同时升级到 xlvlib 0.2.0**，旧客户端会被协议校验拒绝连接。
- `fusedcritical` 改为 jarJar 内嵌（`META-INF/jarjar/fused-critical-1859610-10136355.jar`，modId `fusedcritical` 1.0.4）；`simplebedrockmodel` 内嵌方式不变；`neoforge.mods.toml` 仍保留 required 声明供 FML 校验版本。
- 旧 Curio API（`CurioVariantItem`、`BaseCurioItem`、`CurioTooltipHandler`、旧 `VariantDatapackSource.INSTANCE`、`xlvlib:variant`、旧 `VariantStacks`/`VariantModelProperties`/`VariantSubtypeInterpreter`/`VariantTabExpander`、旧 `SyncVariantDefinitionsS2CPacket` 同步路径）签名与行为均不变；旧 `curio_variants` 默认源的加载、空表保护与同步路径保留。

## v0.1.7-1.21.1

### 中文

适用于 NeoForge 1.21.1。

#### 变更

- **Photon / LDLib2 成为必需前置**（仅客户端）：本库与内容模组的特效统一基于 Photon（VFX 运行时），依赖在本库集中声明，下游只需依赖 xlvlib。`neoforge.mods.toml` 新增 `photon`（≥2.2.12）与 `ldlib2`（≥2.2.49）两条 required 依赖，side=CLIENT。版本成对：Photon 2.2.12 要求 LDLib2 2.2.49。
- **不内嵌**：Photon 许可为 CC BY-NC-SA 4.0（非商用），内嵌会把该条款绑进分发包；玩家需要自行安装 Photon 与 LDLib2。
- **maven POM 传递编译 API**：Photon/LDLib2 在构建里改为 `api` 依赖，发布到自有 maven 的 POM 将其列为 compile 依赖（curse.maven 原始坐标）。下游（xlcc / xlvergilbaubles）依赖 `com.xlxyvergil:xlvlib-1.21.1:0.1.7` 即可传递获得 Photon/LDLib2 编译 API，无需自行声明坐标（需配 CurseMaven 仓库；1.21.1 为 mojmap，无需 deobf）。

#### 注意

- CurseForge 文件的必需依赖列表同步加入 Photon 与 LDLib（LDLib2 与 LDLib 同一个 CF 项目）。
- 专用服务端不需要 Photon/LDLib2（side=CLIENT）。

### English

For NeoForge 1.21.1.

#### Changed

- **Photon / LDLib2 are now required dependencies** (client side only): all VFX in this library and content mods are built on Photon, declared centrally here so downstream mods only depend on xlvlib. `neoforge.mods.toml` adds required `photon` (>=2.2.12) and `ldlib2` (>=2.2.49), side=CLIENT. Versions are paired: Photon 2.2.12 requires LDLib2 2.2.49.
- **Not bundled**: Photon is CC BY-NC-SA 4.0 (non-commercial); embedding would bind that clause into the distribution. Players install Photon and LDLib2 themselves.
- **Transitive compile API via maven POM**: Photon/LDLib2 are now `api` dependencies and listed as compile-scope dependencies (original curse.maven coordinates) in the POM published to our own maven. Downstream mods depending on `com.xlxyvergil:xlvlib-1.21.1:0.1.7` get the Photon/LDLib2 compile API transitively (CurseMaven repo required; 1.21.1 is mojmap, no deobf needed).

#### Notes

- The CurseForge file's required-dependency list now includes Photon and LDLib (LDLib2 shares the LDLib CF project).
- Dedicated servers do not need Photon/LDLib2 (side=CLIENT).

## v0.1.6-1.21.1

### 中文

适用于 NeoForge 1.21.1。

#### 变更

- **内嵌 SimpleBedrockModel 基岩版模型库**：JitPack 坐标 `com.github.mcmodderanchor:simplebedrockmodel:2.6.2-neoforge-mc1.21.1`，以 jarJar 方式分发。内容模组（如 xlvergilbaubles）只需 `compileOnly` 该坐标，运行期由本库展开的嵌套 jar 提供类，玩家无需单独安装。
- 版本号与 TACZ 内嵌的完全一致。多个模组各自内嵌时，FML 的 jarJar 版本协商会取高版本，同版本号不会产生 API 不匹配。
- 本库自身不引用该库的任何类，纯分发；不叠加第二层嵌套 jarJar（内层不会被执行）。

#### 注意

- 可发布的生产 jar 由 `jarJar` 展开进 `jar` 任务产出（内含 `META-INF/jarjar/`），`build/libs` 下只有这一个正式产物。
- 依赖本库的内容模组必须把 xlvlib 的最低版本提到 `0.1.6`，否则内嵌的模型库不存在。

### English

For NeoForge 1.21.1.

#### Changed

- **Bundles the SimpleBedrockModel library** (`com.github.mcmodderanchor:simplebedrockmodel:2.6.2-neoforge-mc1.21.1`, distributed via jarJar). Content mods only need `compileOnly` on that coordinate; at runtime the classes come from the nested jar this library unpacks, so players install nothing extra.
- Version matches the one TACZ bundles. When several mods bundle it, FML's jarJar version negotiation picks the highest, and identical versions never clash.
- This library does not reference any of its classes - it only bundles it. No second-level nested jarJar, which would never be loaded.

#### Notes

- The publishable jar is the `jar` task output with jarJar folded in (contains `META-INF/jarjar/`); `build/libs` holds exactly that one artifact.
- Content mods that depend on this library must require xlvlib `0.1.6` or newer, otherwise the bundled model library is absent.

## v0.1.5fix-1.21.1

### 中文

适用于 NeoForge 1.21.1。只改默认配置值，不改 API 与代码面。

#### 修复

- 全属性加成黑名单补入 `minecraft:generic.scale`。1.20.5 起原版新增了体型属性，「全属性」类饰品会把携带者一起撑大，碰撞箱、视高与模型都会跟着变。现在按默认值排除，不再被加成拉高。
- 全属性加成黑名单补入 `minecraft:generic.step_height`。1.21.1 里原来那条 `forge:step_height_addition` 并不存在，等于该排除项一直是失效的；本版补回等价的原版属性。

> 注意：这两项只改默认值。已经生成过配置文件的实例不会被覆盖，需要手动把这两条加进 `attribute_bonus_blacklist.attributes`。

### English

Supported version: NeoForge 1.21.1. Defaults-only change; no API or code surface change.

#### Fixed

- The all-attributes blacklist now includes `minecraft:generic.scale`. Since 1.20.5 the game ships a scale attribute, so "all attributes" baubles would grow their wearer along with everything else, taking the hitbox, eye height and model with it. It is excluded by default now.
- The all-attributes blacklist now includes `minecraft:generic.step_height`. The `forge:step_height_addition` entry carried over from the 1.20.1 line does not exist on 1.21.1, so that exclusion had silently stopped working; this adds the equivalent vanilla attribute.

> Note: this only changes defaults. Existing config files are not rewritten; add both entries to `attribute_bonus_blacklist.attributes` by hand if you already have one.

## v0.1.5-1.21.1

### 中文

适用于 NeoForge 1.21.1。

#### 破坏性变更

- **变体 id 只接受全限定形式**（`<namespace>:<path>`）。物品的 `xlvlib_variant` NBT 改为在读取边界一次性解析成 `ResourceLocation`，解析失败即视为「无变体」；裸 path（如 `zhuhuo_3`）不再支持，也不再有任何「按 path 跨命名空间兜底匹配」的分支。**本版需要新建世界**：旧存档里以裸 path 保存的变体会变成无效变体。`VariantDatapackSource.get(String)` 与 `collectByPath` 随之删除，查询只走 `ResourceLocation` 精确匹配；`VariantStacks.of` 的 id 参数同步收窄为 `ResourceLocation`。
- **Fused Critical Core 不再 jarJar 内嵌**，改为独立必需依赖（`neoforge.mods.toml` 里 `fusedcritical` 为 required）。玩家的 mods 目录需要同时放入 `fused-critical`，缺失会在加载器层面直接报错。

#### 优化

- 属性黑名单判定改为零分配：内部只存归一化后的属性 path，不再每次判定做 `toString()` + 两次 `toLowerCase()`。行为与旧版完全一致（全限定条目仍会顺带覆盖其它命名空间的同名 path）。
- 两个 `isBlacklisted` 重载合并为一条判定：`Attribute` 版直接转调 `ResourceLocation` 版。热路径（`AttributeHelper` 传 `holder.key().location()`）因此只做一次 `getPath()` + 一次查表。
- 变体查询从「遍历全部变体按 path 匹配」降为一次 `Map.get`。该路径挂在 `getName()` / `getRarity()` / `appendHoverText()` 上，属逐帧渲染路径。

#### 移除

- `TaczCache` 的 `refresh(Player)` / `refresh(LivingEntity)` / `rebuild(Player)` / `rebuild(LivingEntity)` / `refreshHands(Player)`：三仓实测零调用，组合语义由 `CurioEffectRefresher.refreshAll` 提供，后者更完整（会先失效声明缓存、且只在真正重建了饰品时才刷 TACZ）。
- `VariantDatapackSource.all()`：零引用。

### English

Supported version: NeoForge 1.21.1.

#### Breaking changes

- **Variant ids are now fully-qualified only** (`<namespace>:<path>`). The item's `xlvlib_variant` NBT is parsed into a `ResourceLocation` at the read boundary; a parse failure means "no variant". Bare paths (e.g. `zhuhuo_3`) are no longer supported, and the cross-namespace path fallback is gone. **This release requires a fresh world**: variants saved with a bare path become invalid. `VariantDatapackSource.get(String)` and `collectByPath` were removed; lookups go through exact `ResourceLocation` matching, and `VariantStacks.of` now takes a `ResourceLocation`.
- **Fused Critical Core is no longer jarJar-embedded**; it is a standalone required dependency (`fusedcritical` is required in `neoforge.mods.toml`). Players must install `fused-critical` alongside this library, otherwise the loader refuses to start.

#### Improved

- Attribute-blacklist checks are now allocation-free: only the normalized attribute path is stored, so a check no longer does `toString()` plus two `toLowerCase()` calls. Behaviour is unchanged (a fully-qualified entry still covers the same path in other namespaces).
- The two `isBlacklisted` overloads now share one implementation: the `Attribute` variant delegates to the `ResourceLocation` one. The hot path (`AttributeHelper` passes `holder.key().location()`) therefore does a single `getPath()` plus one lookup.
- Variant lookup dropped from "scan every variant and compare paths" to a single `Map.get`. That path is called from `getName()` / `getRarity()` / `appendHoverText()`, i.e. every frame.

#### Removed

- `TaczCache.refresh(Player)` / `refresh(LivingEntity)` / `rebuild(Player)` / `rebuild(LivingEntity)` / `refreshHands(Player)`: measured zero call sites across all three repos. The combined semantics live in `CurioEffectRefresher.refreshAll`, which is also more complete (it invalidates the declaration cache first and only pokes TACZ when something was actually rebuilt).
- `VariantDatapackSource.all()`: zero references.

## v0.1.4-1.21.1

### 中文

适用于 NeoForge 1.21.1。

#### 修复

- 单人游戏里配置同步自激导致的日志刷屏（`ConfigTracker` 的 `Overwriting non-null config`，实测约 65 条/秒，66 秒 4336 条、8 MB 日志）。根因：客户端应用服务端下发的配置时走的 `ConfigTracker.acceptSyncedConfig` 内部会**同步触发**一次 `ModConfigEvent.Reloading`，而本库的重载监听会据此把配置再广播给所有玩家；单人游戏里客户端与内置服务端同处一个 JVM，于是形成「应用 → 重载 → 广播 → 再应用」的无限环。现在 `LibConfig.applySynced` 对同一份正文幂等（不写盘、不重灌 spec），重载监听也会挡掉「自己应用配置时」产生的那一次回响。
- 同步不再无条件写盘：配置正文与磁盘内容一致时跳过写入，避免无谓唤醒 FML 的 `FileWatcher`（其重载同样会触发广播）。
- 说明：登录时日志里仍会出现**一条** `Overwriting non-null config` —— 那是 FML 对本库「把服务端配置灌进已加载的 COMMON 配置」这一动作自带的提示，属于预期；不再每 tick 刷屏。
- 饰品 tooltip 摘掉 Curios 画的槽位属性段标题（`curios.modifiers.<槽位>`，覆盖 `xlvlib_slot` / `xlcc_tdk` / `xlcc_3rd` / `xlcc_kb`）：空段时它只是一条光秃秃的标题，有内容时又与内容模组自己的属性行重复，缺槽位 lang 时还会退化成原始 key。段下的原版属性修饰符行保留。

### English

Supported version: NeoForge 1.21.1.

#### Fixed

- Log flooding in singleplayer caused by a config-sync feedback loop (`ConfigTracker`'s `Overwriting non-null config`, ~65 lines/s — 4336 lines / 8 MB in 66 seconds). Root cause: applying the server-synced config goes through `ConfigTracker.acceptSyncedConfig`, which **synchronously fires** a `ModConfigEvent.Reloading`; our reload listener reacts to that by broadcasting the config to all players again. In singleplayer the client and the integrated server share one JVM, so "apply → reload → broadcast → apply" never terminates. `LibConfig.applySynced` is now idempotent for the same content (no disk write, no re-applying the spec), and the reload listener ignores the echo raised by our own apply.
- The sync no longer writes the config file unconditionally: when the text already matches the file it is skipped, so FML's `FileWatcher` (whose reload also triggers a broadcast) is not woken up for nothing.
- Note: a **single** `Overwriting non-null config` line per login remains — that is FML's own notice for feeding a synced config into an already-loaded COMMON config, so it is expected; it no longer repeats every tick.
- Curio tooltips no longer show Curios' slot attribute section headers (`curios.modifiers.<slot>` for `xlvlib_slot` / `xlcc_tdk` / `xlcc_3rd` / `xlcc_kb`): an empty section rendered a bare header, a filled one duplicated the content mods' own attribute lines, and a missing slot lang degraded it into a raw translation key. The vanilla attribute modifier lines underneath are kept.

## v0.1.3-1.21.1

### 中文

适用于 NeoForge 1.21.1。

#### 修复

- 清空变体定义表的时机从「登出」改为「连接远程服务器」：登出时清表与建图/换图的数据包装载没有先后保证，单机或局域网主机可能因此在加入世界后读到空表，导致变体模型、tooltip 与 JEI 进化配方失去定义。现在单机/局域网主机不再清表，只在换服时清残留并由服务端快照重灌。

#### 构建

- 产物版本号 0.1.3；内嵌的 Fused Critical Core 仍为 1.0.2。

### English

Supported version: NeoForge 1.21.1.

#### Fixed

- The variant table is now cleared when connecting to a **remote** server instead of on logout. Logout-time clearing had no ordering guarantee against datapack loading during world creation, so singleplayer or LAN hosts could read an empty table after joining and lose variant models, tooltips and JEI evolution recipes. Singleplayer/LAN hosts keep their table; switching servers still clears it and re-fills from the server snapshot.

#### Build

- Artifact version 0.1.3; bundled Fused Critical Core stays at 1.0.2.

## v0.1.2-1.21.1

### 中文

适用于 NeoForge 1.21.1。

#### 修复

- 变体定义改为服务端权威下发：客户端不再读取本地 `data/`（此前客户端重载器按 `assets` 根枚举，永远读不到变体定义，导致多人服与客户端资源重载后变体恒为 0 条）。
- 修复空表覆盖：客户端资源重载或收到空表时不再清空已同步的变体表。
- 修复 tooltip 缺键显示原始语言键的问题；清理语言文件里的注释伪键。
- 网络协议升级到 5（旧版客户端会被拒绝连接，需与下游 mod 同批升级）。

#### 构建

- 产物版本号 0.1.2；内嵌的 Fused Critical Core 仍为 1.0.2。

### English

Supported version: NeoForge 1.21.1.

#### Fixed

- Variant definitions are now pushed by the server; the client no longer reads local `data/` (its reload listener enumerated the `assets` root, so variants were always empty on multiplayer servers and after client resource reloads).
- An empty variant snapshot no longer overwrites a populated table after a client resource reload.
- Tooltips no longer show raw translation keys; comment pseudo-keys were removed from the language files.
- Network protocol bumped to 5 (old clients are rejected; update all mods together).

#### Build

- Artifact version is 0.1.2; the bundled Fused Critical Core stays at 1.0.2.

## v0.1.1-1.21.1

### 中文

适用于 NeoForge 1.21.1。

#### 修复

- 补回「全属性加成黑名单」（`attribute_bonus_blacklist`）的默认属性清单：拆库时漏迁，导致全属性饰品会把后坐力、扩散、移动速度等一起当成加成。
- 新增 `golden_buff_blacklist` 与 `discipline_buff_blacklist` 两个配置段，并接入增益 / 减益效果池的过滤。
- 新增 `rarity.xlvlib_rift` 与 `rarity.xlvlib_rift_legacy` 语言键，第三方 tooltip 渲染器不再显示成裸键名。

#### 构建

- 产物版本号改为取自 `mod_version`，不再在 `build.gradle` 里写死。

### English

Supported version: NeoForge 1.21.1.

#### Fixed

- Restored the default attribute list for the all-attribute bonus blacklist (`attribute_bonus_blacklist`); it was lost when the library was split out, which let all-attribute curios boost recoil, spread and movement speed as if they were buffs.
- Added the `golden_buff_blacklist` and `discipline_buff_blacklist` sections and wired them into the beneficial / harmful effect pools.
- Added the `rarity.xlvlib_rift` and `rarity.xlvlib_rift_legacy` language keys so third-party tooltip renderers no longer print raw keys.

#### Build

- The artifact version now comes from `mod_version` instead of being hardcoded in `build.gradle`.

## v0.1.0-1.21.1

### 中文

适用于 NeoForge 1.21.1。

#### 新增

- 首个版本：把 TACZ Curios 与 XLVerGil Baubles 共用的基础代码抽成独立库。
- 变体系统：`data/<命名空间>/curio_variants/*.json` 描述每个变体的档位、稀有度、栏位、贴图与属性；`VariantStacks` 负责造栈、`ItemVariantKey` 统一取键，变体标记写进物品数据（1.20.1 写 NBT 的 `xlvlib_variant` / `xlvlib_series`，1.21.1 写 `minecraft:custom_data` 的同名字段）。
- 客户端表现：模型谓词 `xlvlib:variant` 驱动双层贴图（底层图标 + 稀有度边框），`VariantSubtypeInterpreter` 让 JEI 把不同变体识别为不同子类型。
- 变体定义由客户端与服务端各自读取本地的 jar 内资源，不依赖服务端下发；新增变体只需加数据包条目。
- 稀有度扩展：新增 `xlvlib:rift` 与 `xlvlib:rift_legacy` 两档。
- 天火系列状态效果，以及针对这些效果的移除保护。
- 网络层、配置框架，以及枪械 / Curios 的兼容工具。

#### 注意

- 本库不提供独立的游戏内容，需配合 TACZ Curios 1.6.0+ 或 XLVerGil Baubles 0.1.0+ 使用。
- 必需依赖：Curios、TACZ、TACZ Attribute Add；JEI 为可选。
- Fused Critical Core 已内嵌（1.20.1 为 1.0.3），无需单独安装。

### English

Supported version: NeoForge 1.21.1.

#### Added

- First release: the shared base code of TACZ Curios and XLVerGil Baubles, extracted into a standalone library.
- Variant system: `data/<namespace>/curio_variants/*.json` describes each variant's tier, rarity, slot, texture and stats. `VariantStacks` builds the item stacks, `ItemVariantKey` is the single source for variant keys, and the variant markers live in the item data (`xlvlib_variant` / `xlvlib_series` in NBT on 1.20.1, the same fields in `minecraft:custom_data` on 1.21.1).
- Client side: the `xlvlib:variant` model predicate drives the two-layer texture (base icon plus rarity border), and `VariantSubtypeInterpreter` makes JEI treat each variant as its own item subtype.
- Variant definitions are read from the mod jar on both sides; nothing is pushed by the server, so adding variants only means adding datapack entries.
- New rarities: `xlvlib:rift` and `xlvlib:rift_legacy`.
- The Heaven Fire status effects, plus protection against having them removed.
- Networking, a config framework, and gun / Curios compatibility helpers.

#### Notes

- The library ships no standalone content; it is used by TACZ Curios 1.6.0+ and XLVerGil Baubles 0.1.0+.
- Required dependencies: Curios, TACZ, TACZ Attribute Add. JEI is optional.
- Fused Critical Core (1.0.3 on 1.20.1) is bundled and needs no separate install.
