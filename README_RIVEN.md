# XLV Lib 裂罅改装件（Riven）开发指南

[简体中文](#简体中文) | [English](#english)

适用于 XLVLib 0.5.8，Minecraft **1.20.1 Forge** / **1.21.1 NeoForge**。普通改装件注册见 [README_ADDON.md](README_ADDON.md)，通用数据包字段见 [README_DATAPACK.md](README_DATAPACK.md)。

## 简体中文

### 1. 分工：引擎与宿主在库，类型与词条在内容模组

裂罅的**全部功能**与宿主物品由 XLVLib 提供，内容模组只提供数据：

- 引擎/API：`RivenItem`、`RivenData`（词条/布局/循环次数/锁定掩码/极性）、`RivenGenerator`（揭示、示例与重抽）、`RivenPoolManager`（词条池与类型权重）、`RivenTypeManager`（裂罅类型定义）、`RivenAffixDef`、`RivenCostUtil`（赤毒消耗与锁定上限）、`RivenWorkbenchBlock/Menu/Screen`、`RivenModifiers` 属性输出链。
- 库提供的物品与资源：
  - `xlvlib:riven`：唯一的已揭示裂罅宿主，类型来自数据包里的 `riven_types` 定义。
  - `xlvlib:riven_unidentified`：唯一的未揭秘裂罅物品（裂罅工作台的揭示输入）。
  - `xlvlib:riven_workbench` 与对应工作台界面。
  - `assets/xlvlib/models/item/riven.json`、`riven_unidentified.json` 与基础贴图。
- `XLV Lib` 创造页展示公共设施、改装材料、未揭秘裂罅，以及由服务端 `RivenDisplaySnapshot` 同步的裂罅展示样品（每个可揭示类型一条，仅展示，不可安装/循环）。

内容模组不再注册自己的裂罅宿主或未揭秘物品：`RivenContent.registerUnidentified` 只接受库自身的登记，`RivenItem` 也不允许子类化。扩展方式是在自己的 jar 内提供下列数据包与资源文件。

### 2. 数据文件

所有裂罅类型与词条池的文件路径都落在 `data/xlvlib/` 命名空间下（文件可放在任意模组的 jar 中，由数据包合并）：

#### 2.1 裂罅类型（纯 JSON）

位置：`data/xlvlib/riven_types/<pack>/<type>.json`，完整类型 id 为 `xlvlib:<pack>/<type>`。

```json
{
  "translationKey": "item.example.riven.pistol",
  "icon": "example:item/border_rift",
  "weapon_types": {
    "kinds": ["xlvlib:pistol"],
    "fire_modes": ["semi", "auto"]
  }
}
```

字段说明：

| 字段 | 说明 |
|---|---|
| `translationKey` | 可选；类型显示名语言键，缺省显示完整 id |
| `icon` | 可选；合法资源位置（完整 id，带命名空间） |
| `weapon_types` | 可选；缺省表示不限制武器类型。提供时必须含非空 `kinds`（完整武器类型 id，必须已注册）与可选 `fire_modes`（`auto`/`semi`/`burst`） |

校验规则（fail-closed，非法定义整条跳过并记日志）：

- 文件 id 的命名空间必须是 `xlvlib`。
- JSON 不得包含 `host`、`owner`、`group`、`slotGroup` 字段。
- `weapon_types.kinds` 必须是完整 id 且能被武器类型系统解析；`fire_modes` 只接受上述三种值。

#### 2.2 词条池（纯 JSON）

位置：`data/xlvlib/riven_pools/<pack>/<pool>.json`，池 id 的命名空间必须是 `xlvlib`。

```json
{
  "type_weights": {
    "xlvlib:example/pistol": 110,
    "xlvlib:example/rifle": 80
  },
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
    },
    {
      "id": "recoil",
      "attr": "taa:recoil",
      "compute": "multiply_base",
      "sign": "negative",
      "buff": [-0.015, -0.06],
      "debuff": [0.015, 0.06],
      "chance": 0.3
    }
  ]
}
```

| 字段 | 说明 |
|---|---|
| `type_weights` | 必填非空对象；键为完整裂罅类型 id（必须以 `xlvlib:` 开头），值为正数权重 |
| `affixes` | 必填非空数组；至少 3 条可用词条，该池才能支持任何类型 |
| `affixes[].id` | 词条 id；语言键为 `riven.affix.<id>`，同池内必须唯一 |
| `affixes[].attr` | 属性注册 id；无法解析的词条被跳过 |
| `affixes[].compute` | 计算模式，如 `multiply_base`；未知值跳过 |
| `affixes[].sign` | `positive` 或 `negative` |
| `affixes[].buff` / `debuff` | 必填 `[min,max]` 数值区间，必须与 `sign` 方向一致且端点非零 |
| `affixes[].chance` | 必填正数抽取权重 |

注意：

- 旧字段 `result` 已移除，出现会被判为非法池（日志 warn 并整条跳过）。
- 池是否支持某个类型，取决于该类型能在 `RivenTypeManager` 中解析、`type_weights` 里权重大于 0、且可用词条不少于 3 条。
- 池 id 影响重抽时沿用的池：`RivenData.from` 读取栈内保存的完整 `poolId`。

#### 2.3 模型与贴图

裂罅卡按完整类型 id 自动选择模型，模型 id 为 `xlvlib:item/riven_types/<path>`，对应资源文件：

- `assets/xlvlib/models/item/riven_types/<pack>/<type>.json`（每个裂罅类型一个模型）
- 贴图可放在自己的命名空间，如 `assets/<modid>/textures/item/...`

### 3. 运行行为

- **揭示**：`RivenGenerator.generate(random)` 在全部候选（池 id 排序后的「池 × 类型」加权组合）中按权重抽取，创建 `xlvlib:riven`，写入 `xlvlib_variant` = 类型 id、`xlvlib_series` = `riven`、词条数据（`xlvlib_riven_*`）与极性。
- **展示样品**：`RivenGenerator.sample(candidate)` 生成带 `xlvlib_riven_display` 标记的展示栈；服务端通过 `RivenDisplaySnapshot` 只下发「类型 + 聚合权重 + 样品」，`isDisplay(stack)` 为真时不可安装、不可循环。
- **安装**：仅已揭示且 `RivenData.from(stack) != null` 的裂罅可安装；还须满足类型定义里的武器类型/开火模式限制，只能装入普通槽，且全局互斥。
- **重抽 / 赤毒 / 锁定**：由 `RivenGenerator.reroll` 与 `RivenCostUtil` 统一计算，费用与锁定上限来自 `EngineSettings.Provider`；词条写回 `RivenData.write`。
- **属性输出**：`RivenItem.collectRivenModifiers` 遍历 `RivenData` 词条，经 `RivenAttributes.resolve(attr)` 解析后输出到 `ModifierSink`（确定性 UUID 与修饰符名由引擎生成）。

### 4. 排查清单

| 现象 | 排查 |
|---|---|
| 揭示没有产物 | 是否存在可用的「池 × 类型」候选：类型是否通过校验、池是否非法（含 `result`、权重非正、词条不足 3 条、属性 id 无法解析） |
| 裂罅卡紫黑块/无模型 | 类型 id 的 path 是否与 `assets/xlvlib/models/item/riven_types/<path>.json` 一一对应 |
| 揭示出的不是想要的类型 | 揭示按全量候选加权抽取，没有按模组绑定；检查各池 `type_weights` 与可用词条 |
| 未揭秘不能安装 | 正常：只有已揭示且 `RivenData.from(stack) != null` 的裂罅可安装；未揭秘必须先在裂罅工作台揭示 |
| 词条显示未知/无效 | `affixes[].attr` 必须是已注册属性 id，且 `compute`、`sign`、`buff`/`debuff` 合法；语言键 `riven.affix.<id>` 是否补齐 |
| 旧存档裂罅失效 | 不迁移旧存储键；旧 `xlvlib_variant` / `xlvlib_riven_*` 数据缺失时按无效裂罅处理 |

---

## English

Applies to XLVLib 0.5.8 for Minecraft **1.20.1 Forge** / **1.21.1 NeoForge**. For ordinary cards see [README_ADDON.md](README_ADDON.md); for shared datapack fields see [README_DATAPACK.md](README_DATAPACK.md).

### 1. Ownership: engine and host in the library, types and affixes in content mods

XLVLib provides **all Riven functionality** and the host items; content mods only provide data:

- Engine/API: `RivenItem`, `RivenData` (affixes/layout/rolls/locks/polarity), `RivenGenerator` (reveal, sample and reroll), `RivenPoolManager` (pools and type weights), `RivenTypeManager` (Riven type definitions), `RivenAffixDef`, `RivenCostUtil` (Kuva costs and lock limits), `RivenWorkbenchBlock/Menu/Screen`, and the `RivenModifiers` attribute output chain.
- Library-owned items and resources:
  - `xlvlib:riven`: the only revealed Riven host; its types come from datapack `riven_types`.
  - `xlvlib:riven_unidentified`: the only unidentified Riven item (reveal input of the Riven Workbench).
  - `xlvlib:riven_workbench` and its screen.
  - `assets/xlvlib/models/item/riven.json`, `riven_unidentified.json` and base textures.
- The `XLV Lib` creative tab shows shared facilities, modding materials, the unidentified Riven, and reveal display samples synchronized from the server's `RivenDisplaySnapshot` (one per revealable type; display only, cannot be installed or rerolled).

Content mods no longer register their own Riven host or unidentified item: `RivenContent.registerUnidentified` only accepts the library's own registration, and `RivenItem` must not be subclassed. Extend the system by shipping datapack and resource files in your jar.

### 2. Data files

All Riven type and pool files live under the `data/xlvlib/` namespace (files may ship in any mod jar and are merged by the datapack loader):

#### 2.1 Riven types (pure JSON)

Location: `data/xlvlib/riven_types/<pack>/<type>.json`; full type id is `xlvlib:<pack>/<type>`.

```json
{
  "translationKey": "item.example.riven.pistol",
  "icon": "example:item/border_rift",
  "weapon_types": {
    "kinds": ["xlvlib:pistol"],
    "fire_modes": ["semi", "auto"]
  }
}
```

| Field | Meaning |
|---|---|
| `translationKey` | Optional display-name language key; falls back to the full id |
| `icon` | Optional valid resource location (full namespaced id) |
| `weapon_types` | Optional; omitted means no weapon restriction. When present it needs a non-empty `kinds` list (complete weapon type ids that must be registered) and optional `fire_modes` (`auto`/`semi`/`burst`) |

Validation (fail-closed; invalid definitions are skipped with a warning):

- The file id namespace must be `xlvlib`.
- JSON must not contain `host`, `owner`, `group` or `slotGroup`.
- `weapon_types.kinds` must be complete ids resolved by the weapon type system; `fire_modes` accepts only the three values above.

#### 2.2 Affix pools (pure JSON)

Location: `data/xlvlib/riven_pools/<pack>/<pool>.json`; the pool id namespace must be `xlvlib`.

```json
{
  "type_weights": {
    "xlvlib:example/pistol": 110,
    "xlvlib:example/rifle": 80
  },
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
    },
    {
      "id": "recoil",
      "attr": "taa:recoil",
      "compute": "multiply_base",
      "sign": "negative",
      "buff": [-0.015, -0.06],
      "debuff": [0.015, 0.06],
      "chance": 0.3
    }
  ]
}
```

| Field | Meaning |
|---|---|
| `type_weights` | Required non-empty object; keys are full Riven type ids (must start with `xlvlib:`), values are positive weights |
| `affixes` | Required non-empty array; at least 3 usable affixes are needed for the pool to support a type |
| `affixes[].id` | Affix id; language key `riven.affix.<id>`; unique within the pool |
| `affixes[].attr` | Registered attribute id; unresolvable affixes are skipped |
| `affixes[].compute` | Computation mode such as `multiply_base`; unknown values are skipped |
| `affixes[].sign` | `positive` or `negative` |
| `affixes[].buff` / `debuff` | Required `[min,max]` bands, matching the `sign` direction with non-zero endpoints |
| `affixes[].chance` | Required positive selection weight |

Notes:

- The old `result` field is removed; a pool containing it is invalid (warned and skipped).
- A pool supports a type when that type resolves in `RivenTypeManager`, its weight in `type_weights` is greater than 0, and at least 3 usable affixes exist.
- The pool id matters for rerolls: `RivenData.from` reads the stored full `poolId` from the stack.

#### 2.3 Models and textures

Riven cards select models by full type id automatically: model id `xlvlib:item/riven_types/<path>` maps to:

- `assets/xlvlib/models/item/riven_types/<pack>/<type>.json` (one model per Riven type)
- Textures may live in your own namespace, e.g. `assets/<modid>/textures/item/...`

### 3. Runtime behavior

- **Reveal**: `RivenGenerator.generate(random)` rolls globally among candidates (pool × type pairs sorted by pool id), creates `xlvlib:riven`, and writes `xlvlib_variant` = type id, `xlvlib_series` = `riven`, affix data (`xlvlib_riven_*`) and polarity.
- **Display samples**: `RivenGenerator.sample(candidate)` creates a display stack marked with `xlvlib_riven_display`; the server synchronizes only type + aggregate weight + sample through `RivenDisplaySnapshot`. Stacks with `isDisplay(stack)` are neither installable nor rerollable.
- **Install**: only revealed cards with `RivenData.from(stack) != null` are installable, subject to the type's weapon-kind/fire-mode restrictions; only the normal slot accepts them, globally exclusive.
- **Reroll / Kuva / locks**: unified in `RivenGenerator.reroll` and `RivenCostUtil`; costs and lock limits come from `EngineSettings.Provider`; affixes are written through `RivenData.write`.
- **Stat output**: `RivenItem.collectRivenModifiers` iterates `RivenData` affixes, resolves them through `RivenAttributes.resolve(attr)` and emits to `ModifierSink` (deterministic UUIDs and modifier names generated by the engine).

### 4. Troubleshooting

| Symptom | Check |
|---|---|
| Reveal produces nothing | Whether any valid pool × type candidate exists: valid type, valid pool (`result` absent, positive weights, at least 3 usable affixes, resolvable attribute ids) |
| Purple/black Riven card | Whether the type id path matches `assets/xlvlib/models/item/riven_types/<path>.json` |
| Reveal gives an unexpected type | Reveal rolls globally by weight with no per-mod binding; check `type_weights` and usable affixes across pools |
| Unidentified card cannot be installed | Expected: only revealed stacks with `RivenData.from(stack) != null` are installable; reveal at the Riven Workbench first |
| Affix stat invalid or name raw | `affixes[].attr` must be a registered attribute id, `compute`/`sign`/`buff`/`debuff` valid, and `riven.affix.<id>` present in the language files |
| Old saved Rivens stop working | Old storage keys are not migrated; stacks missing `xlvlib_variant` / `xlvlib_riven_*` data are treated as invalid |
