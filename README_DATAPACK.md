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

## 爆头与弱点规则 / Headshot and weak-point rules

位置 / Location: `data/<namespace>/xlvlib_headshot/<path>.json`。这是服务端数据包监听器：每次数据包重载（包括 `/reload`）都会读取全部命名空间的全部文件，并用全部有效文件整体替换规则表；语法或字段有误的文件会被跳过并记录一条警告，不影响其他文件。这些规则用于携带 XLVLib 弓弩快照的箭矢命中结算（爆头伤害加成、爆头暴击回调与仅爆头触发的效果）；安装 TaCZ 时，TaCZ 枪械子弹在服务端也使用同一套规则判定爆头，影响 TaCZ 的爆头事件标记（`EntityHurtByGunEvent.Pre`/`Post`、`EntityKillByGunEvent`）与爆头伤害倍率，在此期间 TACZ 自带的 `HeadShotAABB` 配置不再决定爆头判定。未安装 TaCZ 时，该可选兼容 Mixin 及其配置会被跳过，不加载任何 TaCZ 类，也不影响数据包规则的其余用途。

This is a server data pack listener: every reload (including `/reload`) reads all files from all namespaces and replaces the whole rule table with the valid files. A file with invalid syntax or fields is skipped with one warning and never affects other files. The rules classify hits for arrows carrying an XLVLib bow snapshot (headshot damage bonus, headshot crit callback and headshot-only triggered effects). When TaCZ is installed, TaCZ gun bullets on the server are also classified with the same rules, which drives TaCZ's headshot event flags (`EntityHurtByGunEvent.Pre`/`Post`, `EntityKillByGunEvent`) and headshot damage multiplier; while this compatibility applies, TaCZ's built-in `HeadShotAABB` config no longer decides headshot classification. When TaCZ is absent, the optional compatibility mixin and its config are skipped, no TaCZ class is loaded, and nothing else in this datapack reference changes.

```json
{
  "entity": "minecraft:spider",
  "parts": {
    "names": ["head"],
    "classes": ["twilightforest.entity.boss.HydraPart"],
    "indices": [0]
  },
  "head_ranges": [
    { "min": [0.25, 0.6667, 0.25], "max": [0.75, 1.0, 0.75] }
  ]
}
```

| 字段 / Field | 规则与用途 / Rules and purpose |
| --- | --- |
| `entity` | 必填；受击目标实体的注册 ID（合法资源位置，省略命名空间时默认为 `minecraft`）。缺失或无效使整个文件被跳过。 / Required registry ID of the target entity (a valid resource location; a missing namespace defaults to `minecraft`). Missing or invalid skips the whole file. |
| `parts.names` | 可选字符串数组。与受击部件的名称忽略大小写完全相等时命中；部件名称取自部件类继承链上声明的公有实例 String 字段 `name` 或 `partName`（`null` 视为无名称）。 / Optional string array. Matches when a value equals the part's name ignoring case; the name is read from the public instance String field `name` or `partName` declared on the part class hierarchy (`null` means no name). |
| `parts.classes` | 可选字符串数组。部件类的完整类名，匹配该类本身及任意父类（因此可写抽象基类以覆盖全部子类）。 / Optional string array of full class names; matches the part class or any superclass (so naming an abstract base covers all subclasses). |
| `parts.indices` | 可选非负整数数组。以下标访问父实体的 `getParts()` 数组，仅当该下标的元素正是本次受击部件时命中。 / Optional array of non-negative integers indexing the parent entity's `getParts()` array; matches only when that element is the hit part itself. |
| `head_ranges` | 可选数组，仅对非部件实体生效。每项是只含 `min`、`max` 的对象，各为恰好 3 个 `[0,1]` 内的有限数字，且逐轴 `min <= max`。命中点按目标 `getBoundingBox()` 的真实碰撞箱换算为 x/y/z 比例（越界坐标截断到 `[0,1]`），落在任一范围盒内（各轴 `min <= 比例 <= max`）即爆头。 / Optional array, only effective for non-part entities. Each entry is an object with only `min` and `max`, each an array of exactly three finite numbers within `[0,1]` and `min <= max` per axis. The hit point is converted to x/y/z fractions of the target's real `getBoundingBox()` collision box (out-of-range coordinates are clamped to `[0,1]`); it is a headshot when it lies inside any range box (`min <= fraction <= max` on every axis). |

根对象只允许 `entity`、`parts`、`head_ranges`；`parts` 只允许 `names`、`classes`、`indices`；范围对象只允许 `min`、`max`。未知字段、类型错误、负数或非整数下标、非有限数值、长度不是 3 的向量、超出 `[0,1]` 的坐标以及 `min > max` 都会使整个文件无效并被跳过（记录一条警告），其余文件照常生效。针对同一实体的多个有效文件会合并：部件选择器与范围取并集，按文件资源位置排序后依次合并。同一资源路径可被更高优先级资源包覆盖，遵循数据包常规覆盖规则；不同路径则合并。

The root object allows only `entity`, `parts` and `head_ranges`; `parts` allows only `names`, `classes` and `indices`; a range object allows only `min` and `max`. Unknown fields, wrong types, negative or non-integer indices, non-finite numbers, vectors not of length three, coordinates outside `[0,1]`, or `min > max` invalidate and skip the whole file with one warning while other files still apply. Multiple valid files for the same entity are merged as a union of their part selectors and ranges in resource-location order. The same resource path can be overridden by a higher-priority resource pack as usual; different paths merge.

判定顺序（服务端；弓弩的命中点为由箭矢 tick 线段与目标包围箱裁切出的真实入射点，TaCZ 枪械子弹的命中点为 TACZ 返回的子弹命中位置）/ Evaluation order (server side; for bows the hit point is the real entry point clipped from the arrow's tick segment against the target's bounding box, while TaCZ gun bullets use the bullet hit position returned by TaCZ):

1. 受击目标是多方块部件（`PartEntity`）时，仅以下两种方式可判为爆头/弱点：内置启发式——从部件类继承链提取的部件名称或部件类简单名包含 `head` 或 `core`（忽略大小写）；或针对该部件父实体类型配置的 `parts` 选择器命中。查找规则时先取 `getParent()` 返回的父实体注册 ID，父实体不可用时回退到部件自身的 `getType()`；部件自身注册了独立实体类型时也可直接按该类型配置规则。两者都不匹配的部分（例如身体、翅膀、尾巴）一律不是爆头，不会回退到通用顶部判定。`head_ranges` 对部件不生效。
2. 受击目标不是部件时：若该实体类型存在任一有效规则且其 `head_ranges` 非空，则只按范围盒判定；未命中任何范围盒就不是爆头（规则覆盖通用规则）。若规则只有 `parts` 选择器或 `head_ranges` 为空数组，则继续使用通用规则。
3. 其余情况使用通用规则：命中目标真实碰撞箱的上部 1/3 即 `命中点y - 碰撞箱minY >= 碰撞箱高度 × 2/3`。旧版的视线高度带（`eyeHeight ± 0.25`）已移除。

1. When the hit target is a multipart `PartEntity`, only two things can mark it as a headshot/weak point: the built-in heuristic (the part name extracted from the part class hierarchy, or the part class simple name, contains `head` or `core`, case-insensitive); or a matching `parts` selector configured for the part's parent entity type. Rules are looked up by the registry ID of the parent returned by `getParent()`, falling back to the part's own `getType()` when no parent is available; a part that is itself registered as a distinct entity type can also be configured directly under that type. Parts that match neither (body, wings, tail, ...) are never headshots and never fall through to the generic upper-third rule. `head_ranges` do not apply to parts.
2. When the hit target is not a part: if any valid rule for that entity type provides a non-empty `head_ranges`, only the range boxes decide; missing all of them means no headshot (the rule overrides the generic rule). A rule with only `parts` selectors or an empty `head_ranges` array keeps the generic rule.
3. Everything else uses the generic rule: the upper third of the target's real collision box, `hitY - box.minY >= box.height × 2/3`. The old eye-height band (`eyeHeight ± 0.25`) is gone.

### 示例 / Examples

- 末影龙 / Ender dragon：内置启发式已把名称含 `head` 的头部部件视为弱点。库内置 `data/xlvlib/xlvlib_headshot/minecraft_ender_dragon.json` 将这一点显式写成 `{"entity": "minecraft:ender_dragon", "parts": {"names": ["head"]}}`；`body`、`wing`、`tail` 等部件不会成为爆头。
- 九头蛇 / Hydra：库内置 `data/xlvlib/xlvlib_headshot/twilightforest_hydra.json` 只配置实际头部类：

```json
{
  "entity": "twilightforest:hydra",
  "parts": { "classes": ["twilightforest.entity.boss.HydraHead"] }
}
```

  这里有意不写抽象基类 `twilightforest.entity.boss.HydraPart`，因为颈部、小部件等也继承它，会被一并算作弱点。想要更宽松规则的用户可自行在数据包中配置该基类，或改用 `indices` 按父实体部件数组下标指定。

  The shipped rule intentionally names only the concrete head class instead of the abstract base `twilightforest.entity.boss.HydraPart`, because other parts also extend that base and would all become weak points. Users who want a looser rule can configure the base class themselves in their own data pack, or use `indices` to pick elements of the parent's part array.

- 自定义范围盒 / Custom range boxes（蜘蛛头部 / spider head）：

```json
{
  "entity": "minecraft:spider",
  "head_ranges": [
    { "min": [0.25, 0.6667, 0.25], "max": [0.75, 1.0, 0.75] }
  ]
}
```

  命中点先减去蜘蛛碰撞箱的最小角并除以碰撞箱各轴长度，得到 `[0,1]` 比例；只有比例落在上述盒子内才算爆头，规则存在时顶部 1/3 通用规则不再兜底。 / The hit point is normalized into the spider's collision box; only fractions inside the box count as a headshot, and the generic upper-third fallback no longer applies while the rule exists.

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
