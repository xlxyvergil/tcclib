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
| `display.format`, `display.color` | 可见时必填。格式：`%.0f%%`、`%.1f%%` 或 `%.1f`。颜色：`gold`、`white`、`gray`、`blue`、`aqua`、`light_purple`、`dark_purple`。 / Required when visible, using only the listed formats and colors. |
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

通用事件（`on_owner_kill`、`on_owner_hurt`、`on_equip`、`on_headshot`、`on_headshot_kill`、`on_gun_kill`）由 XLVLib 内置并分发，数据包可直接使用。内容模组专属事件在模组构造期调用 `TriggeredEffects.registerType(String typeId, Component displayName)` 注册带命名空间的类型 ID（重复注册相同显示名为幂等，冲突的重复注册抛出异常），并在自己的事件入口对实际安装卡栈调用 `TriggeredEffects.apply(LivingEntity owner, ItemStack modStack, String typeId)`；JSON 中未注册的 `type` 会使整组定义失效。弓/弩命中与爆头属于内容模组专属类型：注册类型后，通用命中事件调用 `BowEngine.registerHitTriggerType(typeId)`，爆头事件调用 `BowEngine.registerHeadshotTriggerType(typeId)`（一个类型只归入一个类别）。

General events (`on_owner_kill`, `on_owner_hurt`, `on_equip`, `on_headshot`, `on_headshot_kill`, `on_gun_kill`) are built into XLVLib and dispatched by the library, so datapacks can use them directly. For content-mod exclusive events, call `TriggeredEffects.registerType(String typeId, Component displayName)` during mod construction (same display name is idempotent; a conflicting duplicate throws), then call `TriggeredEffects.apply(LivingEntity owner, ItemStack modStack, String typeId)` from the mod's own event entry with the real installed card stack. An unregistered JSON `type` invalidates the entire array. Bow/crossbow hit and headshot are exclusive content-mod trigger categories: after registering a type, call `BowEngine.registerHitTriggerType(typeId)` for every successful hit or `BowEngine.registerHeadshotTriggerType(typeId)` for headshot-only (a type belongs to one category).

弓弩触发只在箭矢 NBT 保存开火时的来源：武器物品 ID、槽组与索引、卡牌变体、定义 ID、类型及是否仅爆头。服务端成功命中时按主手优先、副手其次查找匹配来源；仅爆头项还须确认爆头。使用当前定义中的效果、时长与当前卡的融合等级给射手结算。卸卡、换成不匹配的武器或移除定义会跳过该来源；飞行中新增的定义不会补触发。无需武器 UUID。超过 1024 个来源槽、4096 个触发项或 1 MiB 估算预算会丢弃整份触发来源，不截断执行。

For bow triggers, arrow NBT records only the firing weapon item ID, slot group and index, card variant, definition ID, type and headshot flag. On a successful server hit, the library checks the shooter's main hand first, then the off hand. Headshot-only entries require a confirmed headshot. Matching sources apply the current effect and duration at the card's current fusion rank. Missing sources are skipped; newly added definitions cannot trigger retroactively. Matching does not require a weapon UUID. Exceeding 1,024 source slots, 4,096 triggers or the estimated 1 MiB budget discards all trigger sources rather than applying a prefix.

## 叠层和连击 / Stacks and combos

以下是合并进卡牌变体的顶层字段，示例使用内部融合等级 0、1。 / Merge these top-level fields into a card variant. The example uses internal fusion ranks 0 and 1.

```json
{
  "maxLevel": 1,
  "xlvlib_stack_effects": [
    {
      "trigger": "melee_kill",
      "effects_by_rank": { "0": "minecraft:speed", "1": "minecraft:haste" },
      "max_stacks": 4,
      "duration_seconds": 5.5,
      "hidden": false,
      "legacy_effects": ["minecraft:luck"]
    }
  ],
  "xlvlib_combo": {
    "extra_combo_chance": 0.15,
    "crit_chance_per_multiplier": [0.02, 0.04]
  }
}
```

- 叠层 `trigger` 使用 `owner_kill`、`owner_hurt`（持有者击杀、造成伤害）、`melee_kill`、`melee_hurt`（额外要求手持近战武器），或枪械事件 `on_headshot`、`on_gun_kill`、`on_headshot_kill`。`effects_by_rank` 必须恰好覆盖 0 到 `maxLevel`，每级使用不同的已注册效果 ID。`legacy_effects` 可选，列出需要清除的旧效果，同一项内所有 ID 不得重复。`hidden` 默认 false，true 隐藏粒子和图标。
- Stack triggers are owner kills/damage dealt (`owner_kill`, `owner_hurt`), the same while holding a melee weapon (`melee_kill`, `melee_hurt`), or gun events (`on_headshot`, `on_gun_kill`, `on_headshot_kill`). Map every rank from 0 through `maxLevel` exactly once. Use distinct registered IDs across the mapping and optional legacy cleanup list within each entry. Optional `hidden` defaults to false; true hides particles and the icon.
- 每次触发按当前等级选择效果，清除其他等级及旧效果，选中效果从一层开始或加一层，达到上限仍刷新时长。`max_stacks` 为整数 1–256（放大器 0–255），不改变普通触发等级上限 128。`duration_seconds` 为正数，乘 20 向上取整后须在 1–2147483647 刻内。坏项或任一未注册效果（包括非当前等级和旧效果）只跳过该项，不改动现有效果；后续项继续按顺序执行，即使指向相同效果。示例会清除幸运；实际使用建议选专用效果。
- Each trigger selects by live rank, clears other mapped and legacy effects, starts at one stack or adds one, and refreshes duration even at the cap. Integer `max_stacks` is 1–256 (amplifier 0–255); ordinary triggered levels still cap at 128. Positive `duration_seconds` rounds up after multiplication by 20 to 1–2147483647 ticks. A malformed entry or any missing effect, even another rank or legacy ID, skips just that entry without changing existing effects. Later entries run in order even when targeting the same effect. The example clears Luck; prefer dedicated effects in real packs.
- 连击读取当前主手安装卡，换武器重置连击。`extra_combo_chance` 乘以（内部等级 + 1）；合计整数部分必加，小数部分为再加一点的概率。`crit_chance_per_multiplier` 必须有 `maxLevel + 1` 项，按当前等级取值乘连击倍率，用于直接近战暴击。两字段只接受非负有限数值；错误字段贡献为零。
- Combos use cards installed on the current main-hand weapon; switching weapons resets the combo. Multiply `extra_combo_chance` by (internal rank + 1). Whole units of the total are guaranteed; its fractional part is the chance of one more point. For direct melee crits, multiply the current rank's entry in `crit_chance_per_multiplier` (exactly `maxLevel + 1` entries) by the combo multiplier. Both fields require finite nonnegative numbers; an invalid field contributes zero.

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
| `head_ranges` | 可选数组，仅对非部件实体生效。每项是含 `min`、`max` 和可选 `space` 的对象；`min`、`max` 各为恰好 3 个有限数字，且逐轴 `min <= max`，允许范围取决于 `space`。命中点落在任一范围盒内（各轴 `min <= 坐标 <= max`）即爆头；一旦配置了非空 `head_ranges`，该实体只按范围盒判定，覆盖下文的小碰撞箱整箱规则与通用上部 1/3 规则。 / Optional array, only effective for non-part entities. Each entry is an object with `min`, `max` and optional `space`; `min` and `max` are arrays of exactly three finite numbers with `min <= max` per axis, and the allowed range depends on `space`. An entity with a non-empty `head_ranges` list is decided by these boxes only, overriding the small-hitbox whole-box rule and the generic upper-third rule below. |
| `head_ranges[].space` | 可选字符串，默认 `"aabb"`，只允许 `"aabb"` 或 `"local"`。`"aabb"`：`min`/`max` 为 `[0,1]` 内的归一化比例，按目标 `getBoundingBox()` 的真实碰撞箱换算 x/y/z 比例（越界坐标截断到 `[0,1]`）。`"local"`：`min`/`max` 为相对于实体 `position()`（脚底中心）的局部方块坐标，各分量在 `[-64,64]` 内，+Y 向上、+Z 为实体身体朝向、+X 为侧向；判定时先求命中点相对脚底的偏移 `dx/dy/dz`，再按实体偏航角 `getYRot()` 绕 Y 轴旋转：`lx = dx*cos(yaw) + dz*sin(yaw)`、`ly = dy`、`lz = -dx*sin(yaw) + dz*cos(yaw)`，其中 `yaw = toRadians(getYRot())`，身体正前方的命中点得到局部 `+Z`。`"local"` 盒不按碰撞箱归一化，也不受碰撞箱范围限制；`head_ranges` 整体对 `PartEntity` 不生效。 / Optional string, default `"aabb"`; only `"aabb"` or `"local"` is accepted. `"aabb"`: `min`/`max` are normalized fractions within `[0,1]`, obtained as x/y/z fractions of the target's real `getBoundingBox()` collision box (out-of-range coordinates are clamped to `[0,1]`). `"local"`: `min`/`max` are local block coordinates relative to the entity's `position()` (feet center), each component within `[-64,64]`, with +Y up, +Z along the body facing direction and +X to the side; the hit offset `dx/dy/dz` from the feet is rotated around Y by the entity's yaw `getYRot()`: `lx = dx*cos(yaw) + dz*sin(yaw)`, `ly = dy`, `lz = -dx*sin(yaw) + dz*cos(yaw)` where `yaw = toRadians(getYRot())`, so a hit straight in front of the body maps to local `+Z`. `"local"` boxes are not normalized to or clamped by the collision box; `head_ranges` as a whole do not apply to `PartEntity`. |

根对象只允许 `entity`、`parts`、`head_ranges`；`parts` 只允许 `names`、`classes`、`indices`；范围对象只允许 `min`、`max`、`space`。未知字段、类型错误、负数或非整数下标、非有限数值、长度不是 3 的向量、`aabb` 坐标超出 `[0,1]`、`local` 坐标绝对值超过 `64`、`space` 不是 `"aabb"`/`"local"` 字符串以及 `min > max` 都会使整个文件无效并被跳过（记录一条警告），其余文件照常生效。针对同一实体的多个有效文件会合并：部件选择器与范围取并集，按文件资源位置排序后依次合并。同一资源路径可被更高优先级资源包覆盖，遵循数据包常规覆盖规则；不同路径则合并。

The root object allows only `entity`, `parts` and `head_ranges`; `parts` allows only `names`, `classes` and `indices`; a range object allows only `min`, `max` and `space`. Unknown fields, wrong types, negative or non-integer indices, non-finite numbers, vectors not of length three, `aabb` coordinates outside `[0,1]`, `local` coordinates with absolute value above `64`, a `space` that is not the string `"aabb"`/`"local"`, or `min > max` invalidate and skip the whole file with one warning while other files still apply. Multiple valid files for the same entity are merged as a union of their part selectors and ranges in resource-location order. The same resource path can be overridden by a higher-priority resource pack as usual; different paths merge.

判定顺序（服务端；弓弩的命中点为由箭矢 tick 线段与目标包围箱裁切出的真实入射点，TaCZ 枪械子弹的命中点为 TACZ 返回的子弹命中位置）/ Evaluation order (server side; for bows the hit point is the real entry point clipped from the arrow's tick segment against the target's bounding box, while TaCZ gun bullets use the bullet hit position returned by TaCZ):

1. 受击目标是多方块部件（`PartEntity`）时，仅以下两种方式可判为爆头/弱点：内置启发式——从部件类继承链提取的部件名称或部件类简单名包含 `head` 或 `core`（忽略大小写）；或针对该部件父实体类型配置的 `parts` 选择器命中。查找规则时先取 `getParent()` 返回的父实体注册 ID，父实体不可用时回退到部件自身的 `getType()`；部件自身注册了独立实体类型时也可直接按该类型配置规则。两者都不匹配的部分（例如身体、翅膀、尾巴）一律不是爆头，不会回退到通用顶部判定。`head_ranges` 对部件不生效。
2. 受击目标不是部件时：若该实体类型存在任一有效规则且其 `head_ranges` 非空，则只按范围盒判定，每个范围盒按自身的 `space` 检查：`aabb` 盒把命中点按真实碰撞箱换算为截断到 `[0,1]` 的比例；`local` 盒把命中点相对实体脚底 `position()` 的偏移按 `getYRot()` 绕 Y 轴旋转到局部坐标（+Z 为身体朝向）后与方块坐标范围比较。未命中任何范围盒就不是爆头（规则覆盖通用规则）。若规则只有 `parts` 选择器或 `head_ranges` 为空数组，则继续按下面的兜底规则判定（先小碰撞箱整箱规则，再通用上部 1/3）。
3. 其余情况先使用硬编码的小碰撞箱规则：目标真实碰撞箱的最大边长小于 1.0 格（宽、高、深都小于 1 格）时，整个碰撞箱都视为爆头/弱点，命中任何位置都算爆头。该规则无需数据包配置，对所有非部件实体生效。
4. 碰撞箱最大边长不小于 1.0 格时使用通用规则：命中目标真实碰撞箱的上部 1/3 即 `命中点y - 碰撞箱minY >= 碰撞箱高度 × 2/3`。旧版的视线高度带（`eyeHeight ± 0.25`）已移除。

1. When the hit target is a multipart `PartEntity`, only two things can mark it as a headshot/weak point: the built-in heuristic (the part name extracted from the part class hierarchy, or the part class simple name, contains `head` or `core`, case-insensitive); or a matching `parts` selector configured for the part's parent entity type. Rules are looked up by the registry ID of the parent returned by `getParent()`, falling back to the part's own `getType()` when no parent is available; a part that is itself registered as a distinct entity type can also be configured directly under that type. Parts that match neither (body, wings, tail, ...) are never headshots and never fall through to the generic upper-third rule. `head_ranges` do not apply to parts.
2. When the hit target is not a part: if any valid rule for that entity type provides a non-empty `head_ranges`, only the range boxes decide, each checked in its own `space`: an `aabb` box converts the hit into clamped `[0,1]` fractions of the real collision box, while a `local` box rotates the hit offset from the entity's feet `position()` around Y by `getYRot()` into local coordinates (+Z is body forward) before comparing with the block bounds. Missing all of them means no headshot (the rule overrides the generic rule). A rule with only `parts` selectors or an empty `head_ranges` array falls through to the fallbacks below (small-hitbox whole-box rule first, then the generic upper third).
3. Everything else first applies the hardcoded small-hitbox rule: when the largest dimension of the target's real collision box is below 1.0 blocks (width, height and depth all under 1 block), the whole collision box is a weak point, so every hit counts as a headshot. The rule needs no datapack configuration and applies to every non-part entity.
4. When the largest dimension is at least 1.0 blocks, the generic rule applies: the upper third of the target's real collision box, `hitY - box.minY >= box.height × 2/3`. The old eye-height band (`eyeHeight ± 0.25`) is gone.

### 调试可视化（F3+B） / Debug visualization (F3+B)

客户端开启原版 F3+B 调试碰撞箱（`shouldRenderHitBoxes()` 为 true）且未开启精简调试信息（`showOnlyReducedInfo()` 为 false）时：整箱都是弱点的实体直接把原版 F3+B 画出的白色实体框改色为黄色（`(1, 1, 0, 1)`）；多部位实体的弱点部件（`isWeakPointPart`）直接把原版画的绿色部件框改色为黄色，其余部件保持绿色——改色由客户端 mixin 在原版 `EntityRenderDispatcher.renderHitbox` 的 `renderLineBox` 调用上完成，位置、帧插值、姿态栈与线条批次全部沿用原版代码。原版单个实体框表示不了的弱点子区域（通用上部 1/3、`local` 头部盒、部分 `aabb` 范围盒）仍由 XLVLib 叠加层绘制黄色 RGBA `(1, 1, 0, 1)` 线框；只画线框边、不填充面。叠加层每个黄色盒绘制前各轴向内收缩（每侧 0.03 格，且不超过该轴尺寸的 1/10），避免与原版碰撞箱侧面/顶面重合而看不见，并按 `partialTick` 对实体插值平移。实体不可见（`isInvisible()`）时不绘制。改色、收缩与插值都只影响显示，不影响服务端判定。

When the vanilla F3+B hitbox debug overlay is enabled on the client (`shouldRenderHitBoxes()` is true) and reduced debug info is off (`showOnlyReducedInfo()` is false): entities whose whole collision box is a weak point have the vanilla F3+B white entity box recolored yellow (`(1, 1, 0, 1)`); weak-point parts (`isWeakPointPart`) of multipart entities have the vanilla green part box recolored yellow while other parts stay green — the recolor is done by a client mixin wrapping the `renderLineBox` calls inside vanilla `EntityRenderDispatcher.renderHitbox`, so position, frame interpolation, pose stack and line batches all stay vanilla. Weak-point sub-regions that the single vanilla entity box cannot express (generic upper third, `local` head boxes, partial `aabb` ranges) are still drawn by the XLVLib overlay as yellow RGBA `(1, 1, 0, 1)` wireframes; only box edges are drawn, no faces are filled. Each overlay box is inset on every axis before drawing (0.03 blocks per side, capped at 1/10 of that axis's size) so it is not hidden by coincident vanilla box faces, and is translated with `partialTick` interpolation. Invisible entities (`isInvisible()`) are skipped. The recolor, inset and interpolation are display-only and never affect server-side classification.

- **`aabb` 范围盒 / `aabb` ranges**：把 `min`/`max` 比例换算到目标真实 `getBoundingBox()` 的对应坐标（未配置范围盒且真实碰撞箱最大边长小于 1.0 格时为整箱 `min = [0, 0, 0]`、`max = [1, 1, 1]`；否则通用兜底为 `min = [0, 2/3, 0]`、`max = [1, 1, 1]`，即真实碰撞箱上部 1/3 的黄色盒）。 / Fractions `min`/`max` are mapped onto the target's real `getBoundingBox()` (without configured ranges, a real collision box whose largest dimension is below 1.0 blocks draws the whole box with `min = [0, 0, 0]`, `max = [1, 1, 1]`; otherwise the generic fallback is `min = [0, 2/3, 0]`, `max = [1, 1, 1]`, i.e. a yellow box over the upper third of the real collision box).
- **`local` 范围盒 / `local` ranges**：以实体脚底 `position()` 为原点的局部方块坐标盒，按 `getYRot()` 绕 Y 轴随身体朝向旋转（与判定用的 `toLocal` 互为逆变换，局部 `+Z` 始终为身体前方），因此盒子贴合实际头部。 / Feet-relative block boxes rotated around Y by `getYRot()` with the body facing direction (the inverse of the `toLocal` used for classification, so local `+Z` always means the front of the body); the boxes follow the actual head.
- **多方块部件 / Multipart parts**：只有 `isWeakPointPart` 判定为弱点的部件（内置 `head`/`core` 名称启发式或数据包 `parts.names`/`parts.classes`/`parts.indices` 命中）才绘制该部件自身的碰撞箱；身体、翅膀、尾巴等非弱点部件不绘制，也不回退到通用上部 1/3。多部位实体自身的整体碰撞箱不绘制任何范围盒（即使配置了 `head_ranges`），渲染只跟随各部件的实际碰撞箱，与原版 F3+B 为每个部件单独画框一致。 / Only parts classified as weak points by `isWeakPointPart` (built-in `head`/`core` name heuristic or datapack `parts.names`/`parts.classes`/`parts.indices` selectors) draw their own bounding box; non-weak-point parts such as body, wings or tail draw nothing and never fall back to the generic upper third. A multipart entity's own whole-entity collision box draws no range box at all (even with configured `head_ranges`); rendering follows the actual part boxes only, matching how vanilla F3+B draws a separate box per part.
- **绘制范围 / What is drawn**：非部件实体若配置了非空 `head_ranges`，逐个绘制全部配置盒（`aabb` 与 `local` 可混用）；没有配置范围盒的生物（`LivingEntity`）绘制兜底区域——真实碰撞箱最大边长小于 1.0 格时绘制整个碰撞箱，否则绘制通用上部 1/3；没有配置范围盒的非生物（物品、弹射物等）不绘制；多部位实体的整体碰撞箱不在此列（见上一条）。 / A non-part entity with a non-empty configured `head_ranges` list draws every configured box (`aabb` and `local` may be mixed); living entities (`LivingEntity`) without configured ranges draw the fallback region — the whole collision box when its largest dimension is below 1.0 blocks, otherwise the generic upper third; non-living entities without configured ranges (items, projectiles, ...) draw nothing; the whole-entity collision box of a multipart entity is excluded (see the previous item).

叠加层优先读取服务端同步的生效规则表：服务端在玩家加入以及每次 `/reload` 时，把内置规则与已加载数据包规则合并后的完整爆头/弱点规则表（按实体 id 排序）发给该玩家；客户端严格校验整包后原子替换本地保存的不可变快照，F3+B 叠加层即据此绘制。断开连接时清除该快照；没有服务端快照时（例如尚未收到同步包）回退到当前进程已加载的本地规则表（随 `/reload` 整体替换）。服务端返回的有效空表同样是一份权威快照，不会触发回退。同步数据只用于客户端调试显示，爆头/弱点的实际判定始终只在服务端使用服务端本地规则表完成。 / The overlay prefers the effective rule table synced from the server: on player join and on every `/reload`, the server sends that player the full headshot/weak-point rule table produced by merging the built-in rules with the loaded datapack rules (sorted by entity id); the client validates the whole snapshot strictly and then atomically replaces its stored immutable snapshot, which the F3+B overlay draws from. The snapshot is cleared on disconnect; when no server snapshot is present (for example before the sync packet arrives), the overlay falls back to the local rule table loaded in the current process and atomically replaced on every `/reload`. A valid empty table from the server is still an authoritative snapshot and does not trigger the fallback. Synced data is used only by the client debug view; actual headshot/weak-point classification always runs server-side against the server's local rule table.

### 示例 / Examples

- 末影龙 / Ender dragon：内置启发式已把名称含 `head` 的头部部件视为弱点。库内置 `data/xlvlib/xlvlib_headshot/minecraft_ender_dragon.json` 将弱点部件显式写成 `{"entity": "minecraft:ender_dragon", "parts": {"names": ["head", "neck"], "indices": [0, 1]}}`，即头部与脖子都算弱点（`indices: [0, 1]` 对应 `getParts()` 的第 1、2 个部件，即使生产运行时字段名被 SRG 化（`f_31011_`）也能命中）；`body`、`wing`、`tail` 等部件不会成为爆头。部件名提取在找不到 `name`/`partName` 字段时，会回退到该部件类唯一的公开非静态 String 实例字段（有多个则不猜），因此 Forge 生产环境下的头部名称启发式同样生效。
- 九头蛇 / Hydra：库内置 `data/xlvlib/xlvlib_headshot/twilightforest_hydra.json` 配置头部与颈部类：

```json
{
  "entity": "twilightforest:hydra",
  "parts": { "classes": ["twilightforest.entity.boss.HydraHead", "twilightforest.entity.boss.HydraNeck"] }
}
```

  7 个头（`HydraHead`）与每个头的 5 段颈部（`HydraNeck`）都是弱点；`body`、`leftLeg`、`rightLeg`、`tail` 等 `HydraSmallPart` 不是弱点。这里有意不写抽象基类 `twilightforest.entity.boss.HydraPart`，因为小部件等也继承它，会被一并算作弱点。想要更宽松规则的用户可自行在数据包中配置该基类，或改用 `indices` 按父实体部件数组下标指定。

  The 7 heads (`HydraHead`) and the 5 neck segments of every head (`HydraNeck`) are weak points; `body`, `leftLeg`, `rightLeg`, `tail` and other `HydraSmallPart` parts are not. The shipped rule intentionally lists concrete classes instead of the abstract base `twilightforest.entity.boss.HydraPart`, because other small parts also extend that base and would all become weak points. Users who want a looser rule can configure the base class themselves in their own data pack, or use `indices` to pick elements of the parent's part array.

- 跨模组多部件 Boss 规则 / Cross-mod multipart boss rules：库还内置了以下模组实体的部件弱点规则（同一实体 id 在玩家数据包中再写规则会与内置规则取并集）：
  - `cataclysm:the_leviathan`（Cataclysm）：`parts.indices: [0]`，即 `getParts()[0]` 的 `headPart`（2.8×2.8）；尾巴部件不命中。
  - `cataclysm:netherite_monstrosity`（Cataclysm）：`parts.indices: [0]`，即 `headPart`（1.6×2.5）。
  - `cataclysm:old_netherite_monstrosity`（Cataclysm）：`parts.indices: [0]`，即 `headPart`（1.6×2.5）。
  - `eeeabsmobs:relic_annihilator`（EEEAB's Mobs）：`parts.names: ["scope"]` 与 `indices: [0]`，弱点为 `scope` 部件（0.825×0.75）。
  - `eeeabsmobs:nameless_guardian`（EEEAB's Mobs）：`parts.names: ["core"]` 与 `indices: [0]`，弱点为 `core` 部件（0.6×0.6）。
  - `legendary_monsters:shulker_mimic`（Legendary Monsters）：`parts.names: ["head"]` 与 `indices: [0]`，弱点为 `head` 部件（0.7×0.7）。

  Cross-mod multipart boss rules are also built in (a player data pack rule for the same entity id merges with the built-in rule as a union):
  - `cataclysm:the_leviathan`: `parts.indices: [0]`, the `headPart` (2.8 x 2.8); tail parts do not match.
  - `cataclysm:netherite_monstrosity`: `parts.indices: [0]`, the `headPart` (1.6 x 2.5).
  - `cataclysm:old_netherite_monstrosity`: `parts.indices: [0]`, the `headPart` (1.6 x 2.5).
  - `eeeabsmobs:relic_annihilator`: `parts.names: ["scope"]` and `indices: [0]`, the `scope` part (0.825 x 0.75).
  - `eeeabsmobs:nameless_guardian`: `parts.names: ["core"]` and `indices: [0]`, the `core` part (0.6 x 0.6).
  - `legendary_monsters:shulker_mimic`: `parts.names: ["head"]` and `indices: [0]`, the `head` part (0.7 x 0.7).

- 内置原版生物规则 / Built-in vanilla mob rules：库为原版生物内置了以下规则（共 40 个内置规则文件：31 个全身弱点、7 个前向头部局部盒与 2 个多方块部件规则），每种实体一个文件 `data/xlvlib/xlvlib_headshot/minecraft_<实体>.json`，两个游戏版本的字节一致。 / The library ships the following built-in rules for vanilla mobs (40 rule files in total: 31 whole-body weak points, 7 front-located local head boxes and 2 multipart rules), one file per entity under `data/xlvlib/xlvlib_headshot/minecraft_<entity>.json`, byte-identical across both game versions.
  - **全身弱点 / Whole-body weak points**：`head_ranges` 为 `{"min": [0, 0, 0], "max": [1, 1, 1]}`，省略 `space`（默认 `"aabb"`），真实碰撞箱内任意命中点都算爆头。覆盖 `slime`、`shulker`、`ghast`、`guardian`、`elder_guardian`、`cod`、`salmon`、`tropical_fish`、`pufferfish`、`silverfish`、`vex`、`endermite`、`cave_spider`、`chicken`、`rabbit`、`cat`、`ocelot`、`wolf`、`fox`、`parrot`、`bat`、`bee`、`allay`、`axolotl`、`frog`、`tadpole`、`dolphin`、`squid`、`glow_squid`、`spider`、`turtle`，共 31 种：所列全身弱点生物。这些文件保持不变；其中真实碰撞箱小于 1×1×1 块的生物即使没有对应文件，也会被硬编码的小碰撞箱规则判为整箱弱点。 / `head_ranges` is `{"min": [0, 0, 0], "max": [1, 1, 1]}` with `space` omitted (default `"aabb"`), so any hit inside the real collision box counts. Covers the 31 entities listed: the listed whole-body weak-point mobs. These files are unchanged; sub-block mobs among them would be whole-body weak points through the hardcoded small-hitbox rule even without a file.
  - **前向头部局部盒 / Front-located local head boxes**：`"space": "local"`，头部盒放在实体实际头部位置，而不是通用上部 1/3。以末影人为例： / `"space": "local"` places the head box at the entity's actual head instead of the generic upper third. For example, the enderman:

```json
{
  "entity": "minecraft:enderman",
  "head_ranges": [
    { "space": "local", "min": [-0.25, 2.40, -0.25], "max": [0.25, 2.90, 0.25] }
  ]
}
```

  覆盖 `villager`、`wandering_trader`、`piglin`、`zombified_piglin`、`enderman`、`iron_golem`、`snow_golem`，共 7 种。盒坐标以实体脚底为原点、+Z 为身体朝向、+X 为侧向，并随 `getYRot()` 旋转，因此生物转向时头部盒始终跟随实际头部；规则存在时通用上部 1/3 不再兜底。未列入上表的原版生物没有内置规则文件，按默认判定：真实碰撞箱最大边长小于 1.0 格时整个碰撞箱为弱点，否则命中真实碰撞箱上部 1/3 即为爆头。 / Covers the 7 entities listed. Box coordinates are relative to the entity's feet with +Z along the body facing direction and +X to the side, rotated by `getYRot()`, so the head box follows the actual head as the mob turns; the generic upper-third fallback does not apply while this rule exists. Vanilla mobs not listed above ship without a built-in rule and use the default rule: a real collision box whose largest dimension is below 1.0 blocks is a whole-body weak point, otherwise a hit in the upper third of the real collision box is a headshot.
  - **多方块部件 / Multipart parts**：`minecraft_ender_dragon.json`（`parts.names: ["head", "neck"]`、`indices: [0, 1]`）与 `twilightforest_hydra.json`（`parts.classes: ["twilightforest.entity.boss.HydraHead", "twilightforest.entity.boss.HydraNeck"]`）；部件仍只按部件启发式与 `parts` 选择器判定，`head_ranges`（含 `local` 盒）对部件不生效。 / The ender dragon (`names: ["head", "neck"]`, `indices: [0, 1]`) and hydra (`classes: ["twilightforest.entity.boss.HydraHead", "twilightforest.entity.boss.HydraNeck"]`) rules; parts are still classified only by the part heuristic and `parts` selectors, and `head_ranges` (including `local` boxes) do not apply to parts.

- 自定义归一化范围盒 / Custom normalized range box（`example:custom_mob`）：

```json
{
  "entity": "example:custom_mob",
  "head_ranges": [
    { "space": "aabb", "min": [0.25, 0.6667, 0.25], "max": [0.75, 1.0, 0.75] }
  ]
}
```

  命中点先减去该实体碰撞箱的最小角并除以碰撞箱各轴长度，得到 `[0,1]` 比例（越界截断）；只有比例落在上述盒子内才算爆头，规则存在时小碰撞箱整箱规则与顶部 1/3 通用规则都不再兜底。`"space": "aabb"` 是默认值，可以省略。 / The hit point is normalized into the entity's collision box as `[0,1]` fractions (clamped); only fractions inside the box count as a headshot, and neither the small-hitbox whole-box rule nor the generic upper-third fallback applies while the rule exists. `"space": "aabb"` is the default and may be omitted.

- 自定义局部范围盒 / Custom local range box：在自定义实体的 `head_ranges` 中写 `"space": "local"` 与相对脚底的 `min`/`max` 方块坐标，即可把弱点放在模型的实际部位；命中偏移会按实体偏航角旋转，+Z 始终表示身体前方。 / Write `"space": "local"` with feet-relative block `min`/`max` in a custom entity's `head_ranges` to place weak points on the model's actual part; the hit offset is rotated by the entity's yaw so +Z always means the front of the body.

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
