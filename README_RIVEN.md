# XLV Lib 裂罅改装件（Riven）开发指南

[简体中文](#简体中文) | [English](#english)

适用于 XLVLib 0.3.1，Minecraft **1.20.1 Forge** / **1.21.1 NeoForge**。普通改装件注册见 [README_ADDON.md](README_ADDON.md)。

> **0.5.0：** 揭示不再按主宿主优先级选择产物，而是按抽中池的 `result` 产出。下文的旧行为仅供历史参考，当前规则见[双语 JSON 参考](README_DATAPACK.md)。 / In 0.5.0, reveal uses the selected pool's `result`, not primary-host priority. The older behavior below is historical; see the [bilingual JSON reference](README_DATAPACK.md) for current rules.

## 简体中文

### 1. 分工：引擎在库，卡片在内容模组

裂罅的**全部功能**由 XLVLib 提供，库本身不放具体类型的成品卡：

- 引擎/API：`RivenItem` 基类、`RivenData`（词条/布局/循环次数/锁定掩码）、`RivenGenerator`（揭示与重抽）、`RivenPoolManager`（词条池与类型权重）、`RivenAffixDef`、`RivenCostUtil`（赤毒消耗/锁定上限）、`RivenWorkbenchBlock/Menu/Screen`、`RivenModifiers`/`XlccRivenItem` 使用的属性输出链。
- 库提供的基础内容：
  - `xlvlib:riven`：基础父卡宿主，默认只提供通用型 `riven_general`，可安装。
  - `xlvlib:riven_unidentified`：基础未揭秘裂罅，配套 `assets/xlvlib/models/item/riven.json`、`riven_unidentified.json` 与中性贴图、基础 `data/xlvlib/weapon_mods/riven_general.json`。
  - `XLV Lib` 创造页只展示工作台与融合容器等公共设施，不展示裂罅卡、未揭秘裂罅或样品；这些由内容模组的创造页负责。
- XLCC 提供自己的定制内容：
  - `xlcc:riven`（`XlccRivenItem extends RivenItem`），priority 100，是装了 XLCC 时的主宿主。
  - 8 个实际类型变体全部来自 JSON：`data/xlcc/weapon_mods/riven_pistol/rifle/shotgun/sniper/smg/mg/rpg/general.json`；变体 id 为 `xlcc:riven_<类型>`。
  - 8 个对应属性/词条池：`data/xlcc/riven_pools/<类型>.json`。
  - XLCC 专属模型/贴图/语言与创造页样品：展示 8 条带类型与示例词条的 `xlcc:riven` 样品，并展示未揭秘裂罅。XLCC 不注册自己的未揭秘物品，统一使用 lib 的 `xlvlib:riven_unidentified`。

没有 XLCC 时，lib 的基础父卡只支持通用型；装有 XLCC 时主宿主切换为 XLCC，揭示产物为 `xlcc:riven_<类型>`。

### 2. 库 API：宿主与未揭秘登记

```java
// 已揭示裂罅宿主：id、优先级、支持的类型集合
RivenHosts.register(ResourceLocation.fromNamespaceAndPath("mymod", "riven"), 50);
// 也支持显式限制主宿主支持的类型，例如只支持通用型：
// RivenHosts.register(id, priority, Set.of(RivenType.GENERAL));

// 未揭秘裂罅：同一 id 重复登记会覆盖；可登记多个，工作台接受所有已登记物品
RivenContent.registerUnidentified(
        ResourceLocation.fromNamespaceAndPath("mymod", "riven_unidentified"),
        50, () -> MyCards.MY_RIVEN_UNIDENTIFIED);

// 让 JEI/宿主展示链知道自己的裂罅宿主
LibContent.registerHost(() -> MyCards.MY_RIVEN);
```

1.20.1 的 `ResourceLocation` 可用 `new ResourceLocation(ns, path)`；1.21.1 用 `fromNamespaceAndPath`。`LibContent.registerHost` 在 Forge 接受 `Supplier<RegistryObject<Item>>` 类型，NeoForge 接受 `Supplier<DeferredHolder<Item, Item>>`；直接传 `() -> MY_RIVEN` 即可。

查询规则：

- `RivenHosts.primary()`：优先级最高且物品已注册的宿主；没有返回 `Items.AIR`。
- `RivenHosts.primarySupports(type)`：主宿主是否支持该裂罅类型。
- `RivenContent.unidentifiedItem()`：优先级最高的未揭秘物品（JEI 展示用）；`isUnidentified(stack)` 对所有已登记版本返回 true。

### 3. 其他模组新增自己的 8 类型裂罅内容

#### 3.1 注册宿主物品（唯一必需的 Java 代码）

```java
public final class MyRivenItem extends RivenItem {
    public MyRivenItem(Item.Properties properties) {
        super(properties); // 白名单固定为 RivenItem.RIVEN_VARIANTS：riven_pistol/rifle/shotgun/sniper/smg/mg/rpg/general
    }
}
```

物品属性：`new Item.Properties().stacksTo(1).rarity(LibRarities.RIFT)`。不要为每张卡写独立 Java 类，也不要自己写 NBT/属性算法，引擎已统一处理。

#### 3.2 提供 8 个变体定义（纯 JSON）

在自己的数据包命名空间下建 `data/<modid>/weapon_mods/riven_*.json`。**文件名 path 必须是上述 8 个固定名称，且命名空间必须等于宿主物品命名空间**（宿主是 `mymod:riven`，JSON 就在 `data/mymod/weapon_mods/`）。示例 `data/mymod/weapon_mods/riven_sniper.json`：

```json
{
  "series": "riven",
  "translationKey": "item.mymod.riven.sniper",
  "rarity": "xlvlib:rift",
  "icon": "mymod:item/riven_base",
  "modelPredicateValue": 4,
  "slotGroups": ["xlvlib:normal"]
}
```

8 个文件建议 `series` 都填 `"riven"`，`translationKey` 指向自己的语言键，`rarity` 用 `xlvlib:rift`，`modelPredicateValue` 取不同数值供模型覆盖。**每个裂罅变体必须显式声明 `slotGroups`（默认普通槽填 `["xlvlib:normal"]`）；缺省时不允许进入任何槽，没有回退。** 其余通用字段说明见 [README_ADDON.md](README_ADDON.md)。

#### 3.3 提供 8 个属性/词条池（纯 JSON）

目录 `data/<modid>/riven_pools/`。0.5.0 由 `result.variant` 决定类型，文件名不必与类型相同。狙击型示例：

```json
{
  "result": { "item": "mymod:riven", "variant": "mymod:riven_sniper" },
  "type_weights": 110,
  "affixes": [
    {
      "id": "gun_damage",
      "attr": "taa:bullet_gundamage",
      "compute": "multiply_base",
      "sign": "positive",
      "buff": [0.042, 0.17],
      "debuff": [-0.042, -0.17],
      "chance": 0.45
    },
    {
      "id": "crit_chance",
      "attr": "fusedcritical:crit_chance",
      "compute": "multiply_base",
      "sign": "positive",
      "buff": [0.042, 0.17],
      "debuff": [-0.042, -0.17],
      "chance": 0.35
    }
  ]
}
```

字段含义：

| 字段 | 说明 |
|---|---|
| `type_weights` | 该类型在随机抽取类型时的权重；>0 才可被抽中 |
| `affixes[].id` | 词条 id，语言键为 `riven.affix.<id>` |
| `affixes[].attr` | 属性注册名（TAA / Fused Critical / FuseCritical 或自定义属性） |
| `affixes[].compute` | 计算模式，如 `multiply_base` |
| `affixes[].sign` | `positive` 或 `negative`，正负条方向 |
| `affixes[].buff` / `debuff` | `[min,max]` 数值区间 |
| `affixes[].chance` | 抽取权重/概率 |

完整真实池字段参考 XLCC 的 `data/xlcc/riven_pools/*.json`；至少需要 2 条可用词条，生成器才能凑出 2~4 条词条布局。

#### 3.4 模型、图标、语言

XLCC 约定每个宿主一个父模型 `assets/xlcc/models/item/riven.json`，用覆盖模型按谓词选择 8 个类型模型 `riven_pistol/.../riven_general.json`；图标 `icon` 指向 `xlcc:item/border_rift` 等资源。其他作者可按同样方式在自己的 `<modid>` 命名空间提供：

- `assets/<modid>/models/item/riven.json` + 8 个类型模型/对应贴图
- 客户端用 `ItemVariantModelProperties.registerAll(ResourceLocation.fromNamespaceAndPath(modid, "weapon_mod_variant"), MY_RIVEN)` 注册谓词（例见 README_ADDON.md）
- `assets/<modid>/lang/zh_cn.json` / `en_us.json` 中提供 `item.mymod.riven.sniper` 等 8 个名称和 `riven.affix.<id>` 词条名

#### 3.5 初始化顺序

在自己模组的 common 入口（构造器或 common setup）：

1. 注册物品（`DeferredRegister`）。
2. `RivenHosts.register(你的宿主 id, 优先级)`；若提供未揭秘卡，再 `RivenContent.registerUnidentified(...)`。
3. `LibContent.registerHost(() -> MY_RIVEN)`。
4. 确保列表/创造页/XLCC 或其他作者的物品发放用 `ItemVariantStacks.of(MY_RIVEN.get(), ResourceLocation.fromNamespaceAndPath(modid, "riven_sniper"))` 之类带变体 NBT 的方式生成。

只要宿主是合法 `RivenItem`，`WeaponModCompatibility.canInstallOn` 会校验已揭示裂罅的 `RivenData.from(stack) != null`、数量 1 与武器类型准入；未揭秘状态不能直接安装，必须先在裂罅工作台揭示。

### 4. 运行行为

- **揭示**：主宿主是 XLCC（100）→ 从 XLCC 池按 `type_weights` 抽类型，给主宿主物品写入对应 `xlcc:riven_<type>` 变体与词条，产出可安装的已揭示裂罅。XLCC 的 8 张卡不是代码硬编码，而是 `weapon_mods/riven_*.json` + `riven_pools/*.json` 数据驱动。
- **仅装 XLVLib**：主宿主是 `xlvlib:riven`（0），只支持通用型；若存在可用的 `general` 池则产物落为 `xlvlib:riven` 的 `riven_general`。
- **重抽/赤毒/锁定**：由 `RivenGenerator.reroll` 和 `RivenCostUtil` 统一计算，客户端显示与服务端扣费走同一套 API；词条写回 `RivenData.write`，不依赖具体内容模组。
- **属性输出**：`RivenModifiers`/物品属性收集读取 `RivenData` 的词条表（`attr`、`value`、`compute`、`beneficial`），所以纯 JSON 新词条只要属性 id 有效即可生效。

### 5. 优先级与共存规则

- `RivenHosts.primary()` 只选最高优先级宿主；XLCC 的 `xlcc:riven` 是 100。其他模组若要追加自己的可选裂罅宿主、又不想抢走 XLCC 主产出，请用较低优先级（如 50）。若明确要让自己的宿主成为揭示默认产物，用 >100。
- `RivenHosts.register(id, priority)` 两参数重载默认支持全部 8 类型；三参数重载可限制支持的类型。
- `RivenContent` 支持多个未揭秘物品；工作台接受所有已登记版本，JEI 展示取最高优先级。
- 同一时刻只会有一个主宿主接收揭示产物；其他宿主仍可以自己的物品形式存在、安装和重抽。

### 6. 当前限制

- `RivenType` 枚举固定为 8 类（`pistol/rifle/shotgun/sniper/smg/mg/rpg/general`），变体 path 与 `RivenData.typeOfVariant` 按这 8 个固定名称解析。纯 JSON 可以定义这 8 类的模型/名称/词条池，不能新增第 9 个类型，除非扩展库并升级版本。
- 当前 `RivenPoolManager.poolFor(type)` 在多个模组同时提供同类型池时按已加载池集合查找首个支持该类型的池，没有显式的“宿主→池命名空间”绑定；多套裂罅同时安装时建议只启用一套同类型池，或等待库增加按命名空间绑定。`RivenData.from` 会优先读取栈内已存的 `poolId`，已有卡重抽沿用其原池（池存在时）。
- 其他作者的普通裂罅卡建议直接扩展现有 8 类；要新增玩法类型/新公式，需要提交到 XLVLib 引擎层。

### 7. 排查清单

| 现象 | 排查 |
|---|---|
| 裂罅卡紫黑块/无模型 | 8 个 `weapon_mods/riven_*.json` 与模型是否齐全、命名空间是否等于宿主物品命名空间、谓词是否注册 |
| 揭示没产物 | 是否注册了主宿主且该宿主物品已注册；池是否加载且 `type_weights>0`；对应池词条是否 ≥2；主宿主是否支持抽到的类型 |
| 未揭秘不能安装 | 正常：只有已揭示且 `RivenData.from(stack) != null` 的裂罅可安装；未揭秘必须在裂罅工作台揭示 |
| 揭示出的是 XLCC 卡而不是自己的卡 | `RivenHosts.primary()` 取最高优先级；XLCC 是 100，自己的宿主需设更高才会接管主产出 |
| 词条属性无效/显示未知 | `affixes[].attr` 必须是已注册属性 id，且 `compute`、`buff/debuff` 合法；中英文 `riven.affix.<id>` 名称是否补齐 |
| 纯 JSON 加 `riven_arcane.json` 不生效 | 当前引擎只认 8 个固定类型名称，不支持第 9 个任意变体 |

---

## English

Applies to XLVLib 0.3.1 for Minecraft **1.20.1 Forge** / **1.21.1 NeoForge**. For ordinary cards see [README_ADDON.md](README_ADDON.md).

### 1. Ownership: engine in the library, cards in content mods

XLVLib provides **all Riven functionality** and ships no finished typed cards beyond its basic parent fallback:

- Engine/API: `RivenItem`, `RivenData` (affixes/layout/rolls/locks), `RivenGenerator` (reveal and reroll), `RivenPoolManager` (pools and type weights), `RivenAffixDef`, `RivenCostUtil` (Kuva costs and lock limits), `RivenWorkbenchBlock/Menu/Screen`, and the `RivenModifiers` attribute output chain.
- Library-owned baseline content:
  - `xlvlib:riven`: basic parent host, only the general type `riven_general` is defined; it is installable.
  - `xlvlib:riven_unidentified`: basic unidentified Riven with `assets/xlvlib/models/item/riven.json`, `riven_unidentified.json`, neutral textures and `data/xlvlib/weapon_mods/riven_general.json`.
  - The `XLV Lib` creative tab only shows shared facilities (workbenches and fusion vessel); Riven cards, unidentified Rivens and samples belong to content mods and are not shown there.
- XLCC-owned custom content:
  - `xlcc:riven` (`XlccRivenItem extends RivenItem`), priority 100, the primary host when XLCC is installed.
  - All eight real typed variants come purely from JSON under `data/xlcc/weapon_mods/riven_pistol/rifle/shotgun/sniper/smg/mg/rpg/general.json`; variant ids are `xlcc:riven_<type>`.
  - Eight affix pools under `data/xlcc/riven_pools/<type>.json`.
  - XLCC-specific models, textures, language keys and creative samples: the tab shows eight typed `xlcc:riven` samples with example affixes plus the unidentified Riven. XLCC does not register its own unidentified item; it uses the library's `xlvlib:riven_unidentified`.

Without XLCC, the library parent only supports the general type. With XLCC installed, the primary host becomes XLCC and reveal output is `xlcc:riven_<type>`.

### 2. Library API: host and unidentified registration

```java
// Revealed Riven host: id, priority, supported types
RivenHosts.register(ResourceLocation.fromNamespaceAndPath("mymod", "riven"), 50);
// Or restrict supported types explicitly:
// RivenHosts.register(id, priority, Set.of(RivenType.GENERAL));

// Unidentified Riven: re-registering the same id replaces it; multiple registrations are accepted by the workbench
RivenContent.registerUnidentified(
        ResourceLocation.fromNamespaceAndPath("mymod", "riven_unidentified"),
        50, () -> MyCards.MY_RIVEN_UNIDENTIFIED);

// Let JEI/host display chains see your Riven host
LibContent.registerHost(() -> MyCards.MY_RIVEN);
```

On 1.20.1 `ResourceLocation` may use `new ResourceLocation(ns, path)`; on 1.21.1 use `fromNamespaceAndPath`. `LibContent.registerHost` accepts `Supplier<RegistryObject<Item>>` on Forge and `Supplier<DeferredHolder<Item, Item>>` on NeoForge; `() -> MY_RIVEN` works for both.

Queries:

- `RivenHosts.primary()`: highest-priority host whose item is registered; otherwise `Items.AIR`.
- `RivenHosts.primarySupports(type)`: whether the primary host supports a Riven type.
- `RivenContent.unidentifiedItem()`: highest-priority unidentified item for JEI display; `isUnidentified(stack)` returns true for every registered version.

### 3. Adding your own eight typed Riven cards

#### 3.1 Register the host item (the only required Java code)

```java
public final class MyRivenItem extends RivenItem {
    public MyRivenItem(Item.Properties properties) {
        super(properties); // whitelist is fixed to RivenItem.RIVEN_VARIANTS: riven_pistol/rifle/shotgun/sniper/smg/mg/rpg/general
    }
}
```

Use `new Item.Properties().stacksTo(1).rarity(LibRarities.RIFT)`. Do not write one Java class per card and do not reimplement NBT or stat math; the engine handles both.

#### 3.2 Provide eight variant definitions (pure JSON)

Create `data/<modid>/weapon_mods/riven_*.json` in your own namespace. **The file-name path must be one of the eight fixed names and the namespace must equal the host item's namespace** (host `mymod:riven` requires `data/mymod/weapon_mods/`). Example `data/mymod/weapon_mods/riven_sniper.json`:

```json
{
  "series": "riven",
  "translationKey": "item.mymod.riven.sniper",
  "rarity": "xlvlib:rift",
  "icon": "mymod:item/riven_base",
  "modelPredicateValue": 4,
  "slotGroups": ["xlvlib:normal"]
}
```

Use `"series": "riven"` for all eight, your own `translationKey` entries, `xlvlib:rift` rarity and distinct `modelPredicateValue` numbers for model overrides. **Every Riven variant must explicitly declare `slotGroups` (use `["xlvlib:normal"]` for the ordinary slots); when omitted it can enter no slot and there is no fallback.** See [README_ADDON.md](README_ADDON.md) for general definition fields.

#### 3.3 Provide eight affix/attribute pools (pure JSON)

Directory: `data/<modid>/riven_pools/`. In 0.5.0, `result.variant` determines the type; the filename does not have to match. Sniper pool example:

```json
{
  "result": { "item": "mymod:riven", "variant": "mymod:riven_sniper" },
  "type_weights": 110,
  "affixes": [
    {
      "id": "gun_damage",
      "attr": "taa:bullet_gundamage",
      "compute": "multiply_base",
      "sign": "positive",
      "buff": [0.042, 0.17],
      "debuff": [-0.042, -0.17],
      "chance": 0.45
    },
    {
      "id": "crit_chance",
      "attr": "fusedcritical:crit_chance",
      "compute": "multiply_base",
      "sign": "positive",
      "buff": [0.042, 0.17],
      "debuff": [-0.042, -0.17],
      "chance": 0.35
    }
  ]
}
```

| Field | Meaning |
|---|---|
| `type_weights` | Weight when rolling a Riven type; must be >0 to be selected |
| `affixes[].id` | Affix id; language key is `riven.affix.<id>` |
| `affixes[].attr` | Registered attribute id (TAA / Fused Critical / custom) |
| `affixes[].compute` | Computation mode, e.g. `multiply_base` |
| `affixes[].sign` | `positive` or `negative` affix direction |
| `affixes[].buff` / `debuff` | `[min,max]` value bands |
| `affixes[].chance` | Selection weight/chance |

See XLCC's real `data/xlcc/riven_pools/*.json` for complete pools. At least two usable affixes are required to form a 2–4 affix layout.

#### 3.4 Models, icons and language

XLCC uses one parent model `assets/xlcc/models/item/riven.json` whose overrides select eight typed models `riven_pistol/.../riven_general.json`; `icon` points to a resource such as `xlcc:item/border_rift`. Third-party authors provide the same under their own namespace:

- `assets/<modid>/models/item/riven.json` plus eight typed models/textures
- Client predicate: `ItemVariantModelProperties.registerAll(ResourceLocation.fromNamespaceAndPath(modid, "weapon_mod_variant"), MY_RIVEN)` (see README_ADDON.md)
- Eight names such as `item.mymod.riven.sniper` and `riven.affix.<id>` entries in `assets/<modid>/lang/en_us.json` and `zh_cn.json`

#### 3.5 Initialization order

In common init (constructor or common setup):

1. Register items with your `DeferredRegister`.
2. `RivenHosts.register(yourHostId, priority)`; optionally `RivenContent.registerUnidentified(...)`.
3. `LibContent.registerHost(() -> MY_RIVEN)`.
4. Generate every stack with variant NBT through `ItemVariantStacks.of(MY_RIVEN.get(), ResourceLocation.fromNamespaceAndPath(modid, "riven_sniper"))` (creative tabs, loot, quests).

A valid `RivenItem` is checked by `WeaponModCompatibility.canInstallOn`: revealed data `RivenData.from(stack) != null`, count 1 and weapon-type admission. Unidentified cards cannot be installed directly; reveal them at the Riven Workbench first.

### 4. Runtime behavior

- **Reveal**: primary host is XLCC (100) → roll a type from XLCC pools using `type_weights`, write the matching `xlcc:riven_<type>` variant and affixes onto the host item, producing an installable revealed Riven. XLCC's eight cards are data-driven by `weapon_mods/riven_*.json` and `riven_pools/*.json`, not hardcoded per card.
- **XLVLib only**: primary host is `xlvlib:riven` (0), supporting only the general type; with a usable `general` pool the output is `xlvlib:riven` variant `riven_general`.
- **Reroll / Kuva / locks**: unified in `RivenGenerator.reroll` and `RivenCostUtil`; client display and server charges use the same API. Affixes are written through `RivenData.write`, independent of any content mod.
- **Stat output**: `RivenModifiers`/attribute collection reads affixes (`attr`, `value`, `compute`, `beneficial`) from `RivenData`, so new pure-JSON affixes work as long as the attribute id is valid.

### 5. Priority and coexistence

- `RivenHosts.primary()` selects only the highest-priority host. XLCC's `xlcc:riven` is 100. To ship an optional additional Riven host without stealing XLCC's primary output, use a lower priority (e.g. 50). Use >100 only if you intentionally want your host to become the reveal default.
- The two-argument `RivenHosts.register(id, priority)` supports all eight types; the three-argument overload restricts supported types.
- `RivenContent` accepts multiple unidentified items; the workbench accepts all registered versions and JEI displays the highest-priority one.
- Only one primary host receives reveal output at a time; other hosts can still exist as items, be installed and be rerolled.

### 6. Current limitations

- `RivenType` is a fixed enum of eight types (`pistol/rifle/shotgun/sniper/smg/mg/rpg/general`); variant paths and `RivenData.typeOfVariant` resolve these eight fixed names. Pure JSON can define models/names/pools for these eight but cannot add a ninth type without extending the library and bumping its version.
- When several mods provide pools for the same type, `RivenPoolManager.poolFor(type)` returns the first loaded pool supporting that type; there is no explicit host→pool-namespace binding yet. In mixed Riven setups prefer keeping one set of same-type pools. `RivenData.from` prefers the stored `poolId` on the stack, so rerolling existing cards reuses their original pool when present.
- For new gameplay types or formulas, contribute to the XLVLib engine rather than a data-only addon.

### 7. Troubleshooting

| Symptom | Check |
|---|---|
| Purple/black Riven card | All eight `weapon_mods/riven_*.json` and models present; definition namespace equals host item namespace; client predicate registered |
| Reveal produces nothing | Primary host registered and item actually registered; pools loaded with `type_weights>0`; at least two affixes; host supports the rolled type |
| Unidentified card cannot be installed | Expected: only revealed stacks with `RivenData.from(stack) != null` are installable; reveal at the Riven Workbench first |
| Reveal gives XLCC cards instead of yours | `RivenHosts.primary()` is highest priority; XLCC uses 100, so your host needs a higher value to take over primary output |
| Affix stat invalid or name raw | `affixes[].attr` must be a registered attribute id, `compute` and bands valid, and `riven.affix.<id>` present in en_us/zh_cn |
| A pure-JSON `riven_arcane.json` does nothing | The current engine only accepts the eight fixed type names, not arbitrary ninth variants |
