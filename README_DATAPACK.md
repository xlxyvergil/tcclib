# XLVLib 0.5.0：数据包 JSON 参考 / Datapack JSON Reference

适用于 / Applies to **Forge 1.20.1** and **NeoForge 1.21.1**.

示例中的 `example:*` 是占位 ID；请换成实际注册的宿主物品和已加载的卡牌变体。数据包不能注册宿主物品或新状态效果。属性 ID 须与目标版本的注册表匹配。

`example:*` IDs are placeholders. Replace them with registered host items and loaded card variants. Datapacks cannot register host items or new status effects. Attribute IDs must match the target version's registry.

## 静态属性 / Static attributes

把 `xlvlib_attribute_modifiers` 放在 `data/<namespace>/weapon_mods/<path>.json` 的顶层。下例是要合并到 `example:card` 现有变体定义中的片段，不是完整卡牌。

Add `xlvlib_attribute_modifiers` at the top level of `data/<namespace>/weapon_mods/<path>.json`. Merge this fragment into the existing `example:card` variant; it is not a complete card definition.

```json
{
  "xlvlib_attribute_modifiers": [
    {
      "id": "example:card/critical_chance",
      "key": "critical_chance",
      "attribute": "fusedcritical:crit_chance",
      "operation": "add_value",
      "base": 0.05,
      "scaling": "flat",
      "display": { "format": "%.0f%%", "scale": 100, "color": "gold" }
    }
  ]
}
```

| 字段 / Field | 规则与用途 / Rules and purpose |
| --- | --- |
| `key`, `id` | 必填；`key` 匹配 `[a-z0-9_.-]+` 且同数组内唯一；`id` 等于 `<完整变体 ID>/<key>`。 / Required; `key` matches `[a-z0-9_.-]+` and is unique within the array; `id` is `<full variant ID>/<key>`. |
| `attribute` | 必填；目标属性的完整注册 ID。 / Required; the target attribute's full registry ID. |
| `operation` | 必填：`add_value` 加固定数值；`add_multiplied_base` 按基础值乘算增量；`add_multiplied_total` 在总值上乘算。 / Required: `add_value` adds a value; `add_multiplied_base` adds a fraction of the base; `add_multiplied_total` multiplies the total by `1 + amount`. |
| `base`, `scaling` | 必填；`base` 是有限数字。`flat` 始终用 `base`；`fusion_rank` 通过卡牌融合等级与稀有度换算实际值，需要宿主提供融合数据。 / Required; `base` is finite. `flat` always uses `base`; `fusion_rank` scales by the card's fusion rank and rarity and requires fusion data from the host. |
| `display` | 可选，仅用于宿主渲染提示，不改实际数值。省略或 `hidden: true` 时不显示。 / Optional tooltip metadata for the host; never changes the applied value. Omit it or set `hidden: true` for no tooltip line. |
| `display.format`, `display.color` | 可见时必填。格式：`%.0f%%` 或 `%.1f`。颜色：`gold`、`white`、`gray`、`blue`、`aqua`、`light_purple`、`dark_purple`。 / Required when visible, using only the listed formats and colors. |
| `display.scale`, `display.absolute`, `display.hidden` | 可选；`scale` 为有限正数，默认 `1.0`；`absolute` 为是否显示绝对值、`hidden` 为隐藏提示，均默认 `false`。 / Optional: positive finite display multiplier (default `1.0`), display magnitude without its sign, and hide the line, respectively. Both flags default to `false`. |

整个字段可省略，空数组也合法。宿主须主动调用 `StaticAttributeModifiers.resolve`（允许省略）或 `require`（缺字段报诊断），再用 `emit` 输出；仅写 JSON 不会自动生效。格式错误使整组不生效；无法解析的属性在输出时逐条跳过。

The field is optional; an empty array is valid. The host must call `StaticAttributeModifiers.resolve` (absence allowed) or `require` (reports absence), then `emit`. JSON alone does not apply modifiers. Invalid syntax or values invalidate the entire group; unresolvable attributes are skipped individually at emission.

## 触发效果 / Triggered effects

同样是卡牌变体的顶层字段。/ This is also a top-level field in the card variant.

```json
{
  "xlvlib_triggered_effects": [
    {
      "id": "example:card/kill_strength",
      "type": "on_owner_kill",
      "effect": "minecraft:strength",
      "baseLevel": 1,
      "levelsPerRank": 1,
      "params": { "durationSeconds": 9 }
    }
  ]
}
```

| 字段 / Field | 规则与用途 / Rules and purpose |
| --- | --- |
| `id` | 完整资源 ID，同数组内唯一。 / Namespaced resource ID, unique within the array. |
| `type` | 触发类型 ID。内置：`on_owner_kill` 持有者击杀（通用击杀事件），`on_owner_hurt` 持有者造成伤害（通用伤害事件），`on_equip` 玩家服务端主手切换/装备到带安装卡的物品时，`on_headshot` 枪械爆头，`on_headshot_kill` 枪械爆头击杀，`on_gun_kill` 枪械击杀；后三者需要 TaCZ。内容模组可注册额外的带命名空间类型。 / Trigger type ID. Built-in: owner kill, owner damage, player main-hand equip/switch (server-side), gun headshot, gun headshot kill, and gun kill; the last three require TaCZ. Content mods may register additional namespaced types. |
| `effect` | 已注册的状态效果 ID，可以是原版、XLVLib 或内容模组注册的自定义状态效果。 / Registered status effect ID, including vanilla, XLVLib, or content-mod custom status effects. |
| `baseLevel`, `levelsPerRank` | 基础显示等级 `1–128`，每级融合增加 `0–127`，均为整数。实际等级为 `min(128, baseLevel + rank × levelsPerRank)`。 / Integer starting level `1–128` and per-rank increment `0–127`; the formula gives the displayed effect level. |
| `params.durationSeconds` | 持续秒数，整数 `1–107374182`；不随融合等级变化。 / Duration in whole seconds (`1–107374182`), independent of fusion rank. |

整个字段可省略；填了就必须提供表中所有字段，不允许额外字段。任一条有误（包括未知效果 ID 或未注册的类型），整组都不执行。示例在融合 3 级触发时给予力量 IV，持续 9 秒。

Omit the whole field if unused. When present, each entry must have all listed fields and no extras. One invalid entry, including an unknown effect or an unregistered type, disables the entire array. At fusion rank 3, the example grants Strength IV for nine seconds.

### 注册自定义触发类型 / Registering custom trigger types

通用事件（`on_owner_kill`、`on_owner_hurt`、`on_equip`、`on_headshot`、`on_headshot_kill`、`on_gun_kill`）由 XLVLib 内置并分发，数据包可直接使用。内容模组专属事件在模组构造期调用 `TriggeredEffects.registerType(String typeId, Component displayName)` 注册带命名空间的类型 ID（重复注册相同显示名为幂等，冲突的重复注册抛出异常），并在自己的事件入口对实际安装卡栈调用 `TriggeredEffects.apply(LivingEntity owner, ItemStack modStack, String typeId)`；JSON 中未注册的 `type` 会使整组定义失效。弓/弩命中与爆头属于内容模组专属类型：注册类型后，通用命中事件调用 `BowEngine.registerHitTriggerType(typeId)`，爆头事件调用 `BowEngine.registerHeadshotTriggerType(typeId)`（一个类型只归入一个类别）；弓弩引擎在开火时从开火武器已安装卡中快照匹配定义的最终效果、等级与时长，经箭矢 NBT 持久化，并在服务端成功命中（命中类别）或确认爆头（爆头类别）时由库里统一施加给实际射手，内容模组无需自行编写命中/爆头触发逻辑。

General events (`on_owner_kill`, `on_owner_hurt`, `on_equip`, `on_headshot`, `on_headshot_kill`, `on_gun_kill`) are built into XLVLib and dispatched by the library, so datapacks can use them directly. For content-mod exclusive events, call `TriggeredEffects.registerType(String typeId, Component displayName)` during mod construction (same display name is idempotent; a conflicting duplicate throws), then call `TriggeredEffects.apply(LivingEntity owner, ItemStack modStack, String typeId)` from the mod's own event entry with the real installed card stack. An unregistered JSON `type` invalidates the entire array. Bow/crossbow hit and headshot are exclusive content-mod trigger categories: after registering a type, call `BowEngine.registerHitTriggerType(typeId)` for every successful hit or `BowEngine.registerHeadshotTriggerType(typeId)` for headshot-only (a type belongs to one category). At shot time the bow engine snapshots the final effect, level and duration of matching definitions from the firing weapon's installed cards, persists them in the arrow NBT, and the library applies them to the actual shooter on a successful server-side hit or confirmed headshot respectively; content mods write no hit/headshot trigger logic themselves.

## 裂罅池 / Riven pools

位置 / Location: `data/<namespace>/riven_pools/<path>.json`.

```json
{
  "result": { "item": "example:riven", "variant": "example:riven_general" },
  "type_weights": 60,
  "affixes": [
    { "id": "crit_chance", "attr": "fusedcritical:crit_chance", "buff": [0.04, 0.17], "debuff": [-0.04, -0.17], "chance": 45 },
    { "id": "crit_damage", "attr": "fusedcritical:crit_damage", "buff": [0.04, 0.17], "debuff": [-0.04, -0.17], "chance": 35 }
  ]
}
```

| 字段 / Field | 规则与用途 / Rules and purpose |
| --- | --- |
| `result.item`, `result.variant` | 必填；实际产出的宿主和变体 ID，二者须有相同命名空间。类型由变体名决定，不由池文件名决定。 / Required full IDs for the output host and variant; they must share a namespace. The variant, not the pool filename, determines the Riven type. |
| `type_weights` | 该池的相对抽取权重，有限正数，默认 `1.0`。同类型的不同池可同时参与抽取。 / Relative pool weight, finite and positive, default `1.0`. Multiple pools of the same type can enter the draw. |
| `affixes[].id`, `attr` | 必填；词条 ID（同池使用不同 ID）与注册属性 ID。 / Required: affix ID (use distinct IDs in the pool) and registered attribute ID. |
| `affixes[].compute`, `sign` | 可选；`compute` 为 `add`、`multiply_base`（默认）或 `multiply`；`sign` 为 `positive`（默认）或 `negative`，决定有益数值的方向。 / Optional: computation mode (`add`, `multiply_base` by default, or `multiply`) and beneficial direction (`positive` by default or `negative`). |
| `affixes[].buff`, `debuff` | 必填；每个区间填两个不同的有限非零端点。`positive` 要求 `buff` 为正、`debuff` 为负，`negative` 相反。 / Required numeric bands, each with two distinct finite nonzero endpoints. For `positive`, `buff` is positive and `debuff` negative; for `negative`, reverse the signs. |
| `affixes[].chance` | 必填；有限正数，是词条相对权重，不是百分比。 / Required finite positive relative affix weight, not a percentage. |

缺少合法的 `result` 会使该池无法加载；宿主或变体不能生成有效卡牌时，池不会参与揭示抽取。至少提供两条不同的可用词条，才能成功揭示。重抽沿用卡内记录的池 ID，不会改抽其他池；该池缺失或不再匹配卡牌时重抽失败。

A pool without a valid `result` will not load. A result that cannot produce a valid card is excluded from reveal rolls. Provide at least two distinct usable affixes for reveal to succeed. Rerolling uses the card's saved pool ID and fails if that pool is missing or no longer matches the card.

## 共享裂罅碎银 / Shared Rift Silver

位置 / Location: `data/<namespace>/rift_silver/entries.json`.

```json
{
  "entries": [
    { "item": "example:card_host", "variant": "example:card", "weight": 10 }
  ]
}
```

只有参与共享碎银掉落时才需要这个文件。每条都要填写完整的 `item`（宿主）、`variant`（变体）和 `weight`（正整数）。各命名空间的有效条目合并后抽一次，单条概率为该条权重除以有效总权重。非法条目会被跳过；没有可用条目时，不发奖也不消耗碎银。

Only packs that contribute Rift Silver rewards need this file. Each entry requires full `item` (host) and `variant` IDs and a positive integer `weight`. One draw is made from the valid entries across namespaces; an entry's probability is its weight divided by the total valid weight. Invalid entries are skipped. When no entries are usable, no reward is given and no Rift Silver is consumed.
