# XLV Lib 卡牌开发指南 / Card Author Guide

[简体中文](#简体中文) | [English](#english)

适用版本：**XLVLib 0.4.0**，两套源码分别为 Minecraft **1.20.1 Forge** 和 **1.21.1 NeoForge**。两版核心接口和变体 JSON 相同；凡涉及平台 API 的差异在代码块中分别标出。

---

## 0.5.0：配置参考 / Configuration reference

静态属性、触发效果、裂罅池与碎银条目的完整参数见[双语 JSON 参考](README_DATAPACK.md)，0.5.0 的发布坐标见[首页](README.md#develop-a-content-mod)。 / See the [bilingual JSON reference](README_DATAPACK.md) for field definitions and the [main README](README.md#develop-a-content-mod) for the released 0.5.0 dependency coordinates.

The 0.5.0 API supports an optional top-level `xlvlib_attribute_modifiers` array. An empty array is valid and means zero entries. Each entry has six required fields plus an optional `display` object, for example:

```json
{"id":"example:card/speed","key":"speed","attribute":"minecraft:generic.movement_speed","operation":"add_value","base":0.1,"scaling":"flat","display":{"format":"%.0f%%","scale":100,"color":"gold"}}
```

`id` must equal the fully qualified variant ID plus `/` and the stable lowercase `key`; `attribute` is a namespaced single attribute, `base` is a finite JSON number, `operation` is `add_value`, `add_multiplied_base`, or `add_multiplied_total`, and `scaling` is `flat` or `fusion_rank`. The optional `display` object is tooltip-only metadata (server-side settlement ignores it) and accepts exactly `format`, `scale`, `color`, `absolute`, `hidden`. `format` must be one of the whitelist `%.0f%%` or `%.1f` (never an arbitrary `String.format` template), `color` must be one of `gold/white/gray/blue/aqua/light_purple/dark_purple`, `scale` is a finite positive number (default 1.0), and `absolute`/`hidden` are booleans (default false). When `display` is present and visible (not `hidden:true`), both `format` and `color` are required; they may be omitted only when `hidden:true`. Omitting `display` is equivalent to `hidden:true` (emit-only, no tooltip line). Unknown keys, non-whitelisted values and non-finite numbers fail closed. This format excludes conditions, dynamic state, events and wildcard attributes. Invalid groups fail closed; unresolved attributes are skipped individually. The library does not automatically apply this data. A host explicitly opts in and must remove any equivalent manual output to avoid duplicates:

```java
var result = StaticAttributeModifiers.require(variantId, FusionData.from(stack));
StaticAttributeModifiers.emit(result, sink);
```

Import `com.xlxyvergil.xlvlib.attribute.StaticAttributeModifiers` and `com.xlxyvergil.xlvlib.fusion.FusionData`. Use the full variant ID; `resolve` instead of `require` allows the field to be absent. `fusion_rank` uses the supplied stack's fusion data; `flat` does not scale. The historical 0.4.0 coordinates below do not contain this API.

## 简体中文

### 1. 职责边界

一张可安装的武器改装卡由三部分组成：

1. 你自己的 Java 物品类，继承 XLVLib 的卡牌基类；
2. 已注册的物品和带有效变体数据的 `ItemStack`；
3. `data/<你的命名空间>/weapon_mods/<变体路径>.json` 变体定义，以及按需提供的模型、贴图、语言文件。

通用基类 `com.xlxyvergil.xlvlib.weapon.api.WeaponModItem` 已在库内，直接使用，不要另造 `LibWeaponModItem` 一层。

| 类 | 位置 | 用途 |
|---|---|---|
| `WeaponModItem` | XLVLib `weapon.api` | 通用卡牌基类。继承原生 `Item`，提供变体画像、属性修饰符、通用伤害/击杀钩子、安装资格钩子。普通第三方卡直接继承它，不需要 XLCC，也不需要 TaCZ。 |
| `TaczWeaponModItem` | XLVLib `compat.tacz` | 在 `WeaponModItem` 上增加 TaCZ 枪械事件钩子。它自己的类文件不直接导入 TaCZ，但钩子参数 `GunFireContext` 等类型引用 TaCZ 事件；所以**只有已安装 TaCZ 且这些上下文类可加载时才使用这个基类或其子类**。 |

**XLCC 是内容模组，不是第三方卡牌的基类库。** XLCC 的卡牌只作为实现示例；第三方不要依赖 `com.xlxyvergil.xlcc.*`，也不要引用 `XlccConfig`、`XlccItems`。XLCC 不存在 `XlccWeaponModItem`；XLCC 的卡牌直接继承 `com.xlxyvergil.xlvlib.compat.tacz.TaczWeaponModItem`。

### 2. 添加依赖

XLVLib 0.4.0 已发布到 CurseForge，直接使用正式文件号：

```groovy
repositories {
    maven { url = "https://www.cursemaven.com" }
}

dependencies {
    // 1.20.1 Forge
    implementation fg.deobf("curse.maven:tcc-lib-1853695:10559219")
}
```

```groovy
// 1.21.1 NeoForge
dependencies {
    implementation "curse.maven:tcc-lib-1853695:10559175"
}
```

在自己的 `mods.toml` / `neoforge.mods.toml` 中将 `xlvlib` 声明为必需依赖（版本范围至少 `[0.4.0,)`）。玩家单独安装 XLVLib，不要把整个库再 jarJar 进你的模组。只做通用卡牌时不需要依赖 XLCC；要使用 `TaczWeaponModItem` 的枪械钩子时，你的模组需要 TaCZ 和对应接口版本，并自行声明该依赖。

### 3. 最小可安装卡牌

#### 3.1 通用基类与属性示例

**1.20.1 Forge**：`ModifierSink.add` 接收 `Attribute`，运算枚举使用 `ADDITION`、`MULTIPLY_BASE`、`MULTIPLY_TOTAL`，属性值以普通数值传入。

```java
package com.example.mycards;

import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.ModifierContext;
import com.xlxyvergil.xlvlib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class MyCardItem extends WeaponModItem {

    public MyCardItem(Item.Properties properties) {
        // 变体 id 只写 path，不带命名空间；至少写一个
        super(properties, "my_card");
    }

    @Override
    protected void collectModifiers(ItemStack self, ItemVariantDefinition def,
                                    WeaponModProfile profile, ModifierContext ctx,
                                    ModifierSink sink) {
        // 安装后生效的原生属性修饰符；资源键在一个改装件内必须唯一
        sink.add(Attributes.ARMOR, AttributeModifier.Operation.ADDITION,
                2.0D, "mycard_armor");
    }
}
```

**1.21.1 NeoForge**：`Attributes.ARMOR` 是 `Holder<Attribute>`，运算枚举使用 `ADD_VALUE`、`ADD_MULTIPLIED_BASE`、`ADD_MULTIPLIED_TOTAL`。

```java
package com.example.mycards;

import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.ModifierContext;
import com.xlxyvergil.xlvlib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class MyCardItem extends WeaponModItem {

    public MyCardItem(Item.Properties properties) {
        super(properties, "my_card");
    }

    @Override
    protected void collectModifiers(ItemStack self, ItemVariantDefinition def,
                                    WeaponModProfile profile, ModifierContext ctx,
                                    ModifierSink sink) {
        // 1.21.1 Attributes.ARMOR 已是 Holder<Attribute>
        sink.add(Attributes.ARMOR, AttributeModifier.Operation.ADD_VALUE,
                2.0D, "mycard_armor");
    }
}
```

说明：

- 构造器的 `allowedVariantIds` 是**变体 path 白名单**，一个宿主物品可以承载多个变体；普通卡写一个即可。
- `collectModifiers` 只输出修饰符，引擎负责把它们挂到物品的原生属性上；只在主手持有该武器时生效。不要自行修改实体属性。
- 可读取 `FusionData.from(self).level()` 或 `getActualValue(...)` 让数值随融合等级变化。XLCC 的 `HeavyFirepower` 是属性型实例，`ArgonScope` 是枪械事件型实例。
- `WeaponModItem` 的其他 `protected` 钩子：`collectPanelModifiers`（只用于改装面板展示）、`onHurt(OwnerHurtContext)`（持有者造成伤害）、`onLivingDeath(OwnerKillContext)`（持有者击杀目标）、`appendVariantTooltip(...)`、`canBeInstalledBy(...)`、`canBeInstalledOn(...)`。不要覆写带 `For` 后缀的 `final` 桥接方法。
- 不需要把基类方法注册成事件监听器；XLVLib 的属性收集器和效果分派器会调用桥接方法。

#### 3.2 注册物品

物品属性用 `.stacksTo(1)`；安装校验要求数量为 1。

**1.20.1 Forge**

```java
public final class MyCards {
    public static final String MODID = "mycards";
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MODID);

    public static final RegistryObject<Item> MY_CARD = ITEMS.register("my_card",
            () -> new MyCardItem(new Item.Properties().stacksTo(1)));
}
```

在你的模组构造器里：

```java
MyCards.ITEMS.register(modEventBus);
ModdingRules.requireMetadataFor(MyCards.MODID); // 推荐：要求本命名空间卡牌必须带合法 xlvlib_modding
```

**1.21.1 NeoForge**

```java
public final class MyCards {
    public static final String MODID = "mycards";
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, MODID);

    public static final DeferredHolder<Item, Item> MY_CARD = ITEMS.register("my_card",
            () -> new MyCardItem(new Item.Properties().stacksTo(1)));
}
```

在模组构造器里 `MyCards.ITEMS.register(modEventBus);`，并调用 `ModdingRules.requireMetadataFor(MyCards.MODID);`。

`requireMetadataFor` 是对本命名空间卡牌的 fail-closed 声明：定义缺失、未携带或带非法 `xlvlib_modding` 时拒绝新安装/替换。它不会自动给卡加数据；数据仍需写在 JSON 里。未声明且卡没有合法元数据时会按豁免卡（0 容量、无极性）处理；需要参与通用容量/极性时请写合法的 `xlvlib_modding`。

#### 3.3 变体定义 JSON

放在 `src/main/resources/data/mycards/weapon_mods/my_card.json`。变体 id 由路径推导为 `mycards:my_card`，JSON 内没有 `id` 字段。

```json
{
  "series": "my_card",
  "translationKey": "item.mycards.my_card",
  "rarity": "minecraft:rare",
  "icon": "mycards:item/my_card",
  "modelPredicateValue": 1,
  "slotGroups": ["xlvlib:normal"],
  "maxLevel": 10,
  "xlvlib_modding": {
    "polarity": "madurai",
    "capacityCost": 4,
    "capacityPerLevel": 1
  }
}
```

| 字段 | 必填 | 当前语义 |
|---|---|---|
| `series` | 是 | 同一宿主的多变体共用；`ItemVariantStacks.build` 按它批量发放。 |
| `translationKey` | 是 | 显示名语言键。 |
| `rarity` | 是 | 稀有度 id，如原版 `minecraft:common/uncommon/rare/epic` 或 `xlvlib:rift`。 |
| `icon` | 是 | tooltip/列表用图标资源 id；不等同于模型路径。 |
| `modelPredicateValue` | 是 | 有限数值，供客户端模型谓词读取。 |
| `slotGroups` | 武器卡**必须** | 非空槽组 id 数组；缺省或空数组时 `WeaponModItem` 不允许安装到任何槽。 |
| `maxLevel` | 否 | 顶层非负整数，**融合等级上限唯一来源**。省略、0 或非法按无等级处理（非法仅诊断）；与稀有度、TOML 无关。 |
| `xlvlib_modding` | 要参与通用计费时 | 严格对象：`polarity` 为 `none/madurai/vazarin/naramon/zenurik/unairu/umbra`；`capacityCost` 为 JSON 整数字面量 1..60；`capacityPerLevel` 为 JSON 整数字面量 0..10。字段非法时计费解析失败；被 `requireMetadataFor` 要求的命名空间拒绝安装。 |

定义命名空间必须等于物品注册命名空间。构造器里的 path 白名单、JSON 路径、模型谓词值必须匹配；写到别处会被判为无效画像。

内置槽组由 XLVLib 代码注册，数量固定 **8 / 1 / 1**：

- `xlvlib:normal`：8 格普通槽，计入容量。
- `xlvlib:special`：1 格特殊槽，计入容量；例如 XLCC 的 `ferocious_extension`、`kikaku_ichijin`。
- `xlvlib:arcane`：1 格赋能槽，不计入容量、不可极化。

普通第三方卡通常只需写 `["xlvlib:normal"]`（或特殊卡写 `["xlvlib:special"]`）。**不要写 `xlcc:special` / `xlcc:arcane`**，也不要再提供旧的 `data/*/weapon_mod_slots/*.json`：槽组不再从数据包读取。

#### 3.4 模型、贴图、语言与多变体外观

- 只有一个外观时，最简做法是直接给物品模型 `assets/mycards/models/item/my_card.json` 写卡面贴图；即使不注册自定义模型谓词，也能安装。
- 一个宿主有多个外观时，用根模型加 `overrides`。例如 `modelPredicateValue`：普通版 `1`，镀金版 `2`：

```json
{
  "parent": "item/generated",
  "textures": { "layer0": "mycards:item/my_card" },
  "overrides": [
    {
      "predicate": { "mycards:weapon_mod_variant": 2.0 },
      "model": "mycards:item/my_card_gold"
    }
  ]
}
```

`assets/mycards/models/item/my_card_gold.json` 是普通 `item/generated` 模型，贴图放 `assets/mycards/textures/item/`。谓词名使用自己的命名空间，例如 `mycards:weapon_mod_variant`，不要复用 `xlcc:`。语言文件 `assets/mycards/lang/zh_cn.json` / `en_us.json` 至少提供 `item.mycards.my_card` 等名称键。

客户端在模型烘焙前注册谓词：

```java
// 1.20.1 Forge
@Mod.EventBusSubscriber(modid = MyCards.MODID,
        bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MyClientSetup {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemVariantModelProperties.registerAll(
                new ResourceLocation(MyCards.MODID, "weapon_mod_variant"),
                MyCards.MY_CARD.get()));
    }
}
```

```java
// 1.21.1 NeoForge
@EventBusSubscriber(modid = MyCards.MODID,
        bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MyClientSetup {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemVariantModelProperties.registerAll(
                ResourceLocation.fromNamespaceAndPath(MyCards.MODID, "weapon_mod_variant"),
                MyCards.MY_CARD.get()));
    }
}
```

`ItemVariantModelProperties.registerAll` 在 `com.xlxyvergil.xlvlib.client`，读取 `modelPredicateValue`；无效变体返回 `0.0F`。

#### 3.5 发放物品：必须使用有效变体栈

不要发放裸 `new ItemStack(MyCards.MY_CARD.get())`：它没有 `xlcc_variant` 等变体数据，名称会变红、无法安装。使用规范助手：

```java
// 单个变体
ItemStack card = ItemVariantStacks.of(
        MyCards.MY_CARD.get(),
        ResourceLocation.fromNamespaceAndPath("mycards", "my_card")); // 1.20.1 可用 new ResourceLocation(...)
if (card.isEmpty()) {
    // 变体尚未加载/同步，跳过，不能把 EMPTY 改数量后发放
}

// 同一 series 的全部合法变体，用于创造页、战利品、任务奖励
List<ItemStack> all = ItemVariantStacks.build(MyCards.MY_CARD.get(), "my_card");
```

`ItemVariantStacks` 在 `com.xlxyvergil.xlvlib.variant.plain`。1.20.1 数据写到物品根 NBT；1.21.1 写到 `minecraft:custom_data` 并写入稀有度组件，所以两版都应通过助手而不是手写 NBT。堆叠数必须为 1。

创造模式标签页不会自动收录你的卡；请在自有标签页的 `displayItems` 中 `accept` 这些变体栈。`LibContent.registerHost(...)` 只用于 JEI/裂罅展示遍历，不是普通卡注册入口，也不需要普通卡调用。

#### 3.6 武器类型限制

不设限制时无需任何注册：默认 `WeaponRestriction.any()`。需要限制时，单个宿主可覆写 `WeaponRestriction restrictionFor(String variantId)`，例如普通版任意、镀金版仅限近战：

```java
@Override
protected WeaponRestriction restrictionFor(String variantId) {
    return "my_card".equals(variantId) ? WeaponRestriction.meleeOnly() : WeaponRestriction.any();
}
```

也可用 `WeaponRestriction.gunTypes("rifle")`、`gunOnly()`、`meleeOnly()`、`bowOnly()`、`equipmentOnly()`。多个宿主共享命名空间规则表时，在公共初始化时用命名空间隔离入口注册：

```java
WeaponModRules.registerNamespacedRestrictionResolver(50, "mycards", path ->
        "my_card".equals(path) ? WeaponRestriction.meleeOnly() : null);
```

数字越小越先询问；解析器必须对不归自己管的变体返回 `null`。新代码不要使用旧的裸 path `registerRestrictionResolver`。槽位归属写在 JSON 的 `slotGroups`，与武器类型限制是两件事。

#### 3.7 可选：自定义槽组（高级扩展）

只使用内置三组时不需要注册槽位。确实要追加新槽组时，必须在模组 common 构造期、槽组注册表冻结前同时登记角色的计费口径和实际槽组定义：

```java
// 1.20.1 Forge；1.21.1 用 ResourceLocation.fromNamespaceAndPath(...)
ResourceLocation groupId = new ResourceLocation("mycards", "extra");
ModdingSlots.registerGroup(groupId, true); // true = 计入容量
WeaponModSlots.register(WeaponModSlotGroup.builder(groupId, 2)
        .columns(2)
        .offset(0, 44)
        .order(200)
        .colors(0xFFB08D45, 0xFFF1E9D6, 0xFFB8860B, 0xFFEAE0C4)
        .tooltip("gui.mycards.slot.extra", "gui.mycards.slot.extra.desc")
        .build());
```

注册后让变体 JSON 的 `slotGroups` 指向该完整 id。自定义槽组还需要面板模块/托盘正确显示，详见 [README_PANEL_API.md](README_PANEL_API.md)。同 id 同定义幂等，同 id 不同定义报错，冻结后注册抛 `IllegalStateException`。旧的 `weapon_mod_slots/*.json` 完全不生效。

#### 3.8 可选：响应 TaCZ 枪械事件

只有需要枪械事件时才继承 `com.xlxyvergil.xlvlib.compat.tacz.TaczWeaponModItem`。它提供 `protected` 钩子：`onGunFire(GunFireContext)`、`onGunHeadshot(GunHeadshotContext)`、`onGunKill(GunKillContext)`、`onGunHurtPre(GunHurtContext)`；覆写这些，不要覆写 `final` 的 `*For` 桥。XLCC 的 `ArgonScope` 在爆头/击杀钩子里施加效果，可作为示例。

加载边界：这些钩子上下文引用 TaCZ 事件类型，不能在完全没有 TaCZ 的环境中加载 `TaczWeaponModItem` 或其子类。若你的模组想同时支持无 TaCZ 环境，请把枪械卡类隔离到独立的可选包，只在检测到 TaCZ 已加载且版本兼容后注册它们；通用卡始终继承 `WeaponModItem`，不要引用 `Gun*Context`。XLCC 本身强制依赖 TACZ，所以它可以直接继承；第三方不要假设这一点。

#### 3.9 纯数据包的能力边界

纯数据包可对**已存在的同命名空间宿主且构造器已经白名单的 path**提供/重载变体定义，并调整 `maxLevel`、`slotGroups`（只能引用已代码注册的组）、`xlvlib_modding`、`rarity`、`translationKey` 等值。它不能：

- 注册新物品、新 Java 子类、新的属性/事件效果；
- 给未在构造器 `variantIds` 中声明或不同命名空间的物品新造可安装卡；
- 读取旧 `weapon_mod_slots` 数据包去注册槽组；
- 单独提供贴图/模型/语言/创造页标签；这些要打在你的模组资源里。

`/reload` 会重载变体定义，重新打开界面；槽位注册表不会随数据包或 `/reload` 改变。

### 4. 排查与发布前检查

| 现象 | 检查 |
|---|---|
| 物品红名/“数据缺失，此物品无效” | 是否发放了裸 `ItemStack`；`xlcc_variant` 是否指向已加载且同命名空间的 JSON。 |
| 模型是占位或不变 | 根模型/贴图路径；多变体是否在客户端 setup 注册了自己的谓词且 JSON 数值匹配。对安装而言谓词不是必需，对多变体外观是必需。 |
| 放不进泰辛改装槽 | `stacksTo(1)`、数量 1、物品注册为 `WeaponModItem`、定义已加载、`slotGroups` 非空且正确；限制规则是否放行目标武器；`xlvlib_modding` 是否被要求却缺失/非法。 |
| 卡没有容量消耗或没有极性 | 是否写了 `xlvlib_modding`（不是 `xlcc_modding`），整数字面量是否合法；在 mod 初始化时调用 `requireMetadataFor` 做 fail-closed。 |
| 无法升级/出售 | 顶层 `maxLevel` 是否大于 0 的整数；它只从该变体 JSON 读取。 |
| 改了槽位 JSON 没反应 | 槽组是代码注册，内置 8/1/1 固定；自定义组用 `WeaponModSlots.register`。 |

发布前至少检查：XLVLib 0.4.0 已依赖；物品继承正确基类且 `stacksTo(1)`；变体 JSON、语言、模型/贴图齐全；所有发放入口用 `ItemVariantStacks`；需要计费的卡具备合法 `xlvlib_modding`；槽位 id 正确；游戏内实际安装/卸载并重进存档验证。

---

## English

### 1. Responsibilities

An installable weapon mod card has three parts: a Java item class extending a XLVLib card base, a registered item plus item stacks carrying valid variant data, and JSON definitions under `data/<your-namespace>/weapon_mods/<variant-path>.json` with optional models, textures and language files.

`com.xlxyvergil.xlvlib.weapon.api.WeaponModItem` is the generic base already in the library. `com.xlxyvergil.xlvlib.compat.tacz.TaczWeaponModItem` extends it with four optional TaCZ hooks (`onGunFire`, `onGunHeadshot`, `onGunKill`, `onGunHurtPre`). The latter's hook parameter types reference TaCZ event classes, so **only use it or subclasses when TaCZ is installed and those context classes can load**. Generic cards extend `WeaponModItem` directly.

**XLCC is content, not a card base library.** Do not depend on `com.xlxyvergil.xlcc.*`, `XlccConfig` or `XlccItems` in a third-party card. There is no `XlccWeaponModItem`; XLCC's own hosts directly extend `TaczWeaponModItem` in XLVLib.

### 2. Dependency

```groovy
repositories {
    maven { url = "https://www.cursemaven.com" }
}
dependencies {
    // 1.20.1 Forge
    implementation fg.deobf("curse.maven:tcc-lib-1853695:10559219")
}
```

```groovy
// 1.21.1 NeoForge
dependencies {
    implementation "curse.maven:tcc-lib-1853695:10559175"
}
```

Require `xlvlib` in your mod metadata (`[0.4.0,)` or newer), and let players install XLVLib separately instead of bundling it. Generic cards need neither XLCC nor TaCZ; cards using TaCZ hooks additionally require TaCZ.

### 3. Item, registration and hooks

**1.20.1 Forge** uses `Attribute`/`AttributeModifier.Operation.ADDITION`; **1.21.1 NeoForge** uses `Holder<Attribute>`/`ADD_VALUE` (`ADD_MULTIPLIED_BASE` etc. on 1.21).

```java
// 1.20.1 Forge
public final class MyCardItem extends WeaponModItem {
    public MyCardItem(Item.Properties properties) { super(properties, "my_card"); }
    @Override
    protected void collectModifiers(ItemStack self, ItemVariantDefinition def, WeaponModProfile profile,
                                    ModifierContext ctx, ModifierSink sink) {
        sink.add(Attributes.ARMOR, AttributeModifier.Operation.ADDITION, 2.0D, "mycard_armor");
    }
}
```

```java
// 1.21.1 NeoForge
public final class MyCardItem extends WeaponModItem {
    public MyCardItem(Item.Properties properties) { super(properties, "my_card"); }
    @Override
    protected void collectModifiers(ItemStack self, ItemVariantDefinition def, WeaponModProfile profile,
                                    ModifierContext ctx, ModifierSink sink) {
        sink.add(Attributes.ARMOR, AttributeModifier.Operation.ADD_VALUE, 2.0D, "mycard_armor");
    }
}
```

Other overridable protected hooks: `collectPanelModifiers` (panel display only), `onHurt(OwnerHurtContext)` when the wielder deals damage, `onLivingDeath(OwnerKillContext)` on wielder kills, `appendVariantTooltip`, `canBeInstalledBy`, `canBeInstalledOn`. Never override the `final *For` bridge methods. Use `FusionData.from(self)` to read rank-dependent values.

Registration:

```java
// Forge 1.20.1
DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, "mycards");
RegistryObject<Item> MY_CARD = ITEMS.register("my_card", () -> new MyCardItem(new Item.Properties().stacksTo(1)));
// In the mod constructor: ITEMS.register(modEventBus); ModdingRules.requireMetadataFor("mycards");
```

```java
// NeoForge 1.21.1
DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "mycards");
DeferredHolder<Item, Item> MY_CARD = ITEMS.register("my_card", () -> new MyCardItem(new Item.Properties().stacksTo(1)));
// In the mod constructor: ITEMS.register(modEventBus); ModdingRules.requireMetadataFor("mycards");
```

`requireMetadataFor(namespace)` is optional but recommended: it makes missing/invalid `xlvlib_modding` fail closed for new installations in that namespace. It does not supply the data; valid JSON metadata participates in generic capacity and polarity accounting automatically. Without it, a card with no valid metadata is exempt (zero capacity, no polarity).

### 4. Variant JSON and metadata

`data/mycards/weapon_mods/my_card.json` (the file path defines variant id `mycards:my_card`; there is no `id` property):

```json
{
  "series": "my_card",
  "translationKey": "item.mycards.my_card",
  "rarity": "minecraft:rare",
  "icon": "mycards:item/my_card",
  "modelPredicateValue": 1,
  "slotGroups": ["xlvlib:normal"],
  "maxLevel": 10,
  "xlvlib_modding": {
    "polarity": "madurai",
    "capacityCost": 4,
    "capacityPerLevel": 1
  }
}
```

Required: `series`, `translationKey`, `rarity`, `icon`, `modelPredicateValue`; `slotGroups` is required for weapon cards and must be a non-empty array. Definitions must share the item's namespace. `maxLevel` is the sole fusion-cap source: optional top-level non-negative integer; omitted/zero/invalid means no level system. `xlvlib_modding` (not `xlcc_modding`) accepts polarity `none/madurai/vazarin/naramon/zenurik/unairu/umbra`, integer `capacityCost` 1..60, integer `capacityPerLevel` 0..10. Invalid declared metadata fails closed under the required namespace.

Built-in code-registered slot groups are fixed at 8/1/1: `xlvlib:normal` (8, counted), `xlvlib:special` (1, counted), `xlvlib:arcane` (1, uncounted, cannot be polarized). Do not use `xlcc:special`/`xlcc:arcane`; `weapon_mod_slots/*.json` are not read.

### 5. Assets and model predicates

A single appearance can simply point the root item model at the card texture. For multiple appearances, use overrides keyed by your own predicate namespace and matching `modelPredicateValue` values (base `1`, gold `2` here):

```json
{
  "parent": "item/generated",
  "textures": { "layer0": "mycards:item/my_card" },
  "overrides": [
    { "predicate": { "mycards:weapon_mod_variant": 2.0 }, "model": "mycards:item/my_card_gold" }
  ]
}
```

Register before model baking in client setup:

```java
// 1.20.1 Forge
@Mod.EventBusSubscriber(modid = MyCards.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MyClientSetup {
    @SubscribeEvent public static void onClientSetup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> ItemVariantModelProperties.registerAll(
                new ResourceLocation(MyCards.MODID, "weapon_mod_variant"), MyCards.MY_CARD.get()));
    }
}
```

```java
// 1.21.1 NeoForge
@EventBusSubscriber(modid = MyCards.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MyClientSetup {
    @SubscribeEvent public static void onClientSetup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> ItemVariantModelProperties.registerAll(
                ResourceLocation.fromNamespaceAndPath(MyCards.MODID, "weapon_mod_variant"), MyCards.MY_CARD.get()));
    }
}
```

Add language keys (`item.mycards.my_card`, ...) and textures under your own namespace. The generic `icon` field is still required even if no custom predicate is used.

### 6. Stacks and creative display

Never give `new ItemStack(MY_CARD.get())`: it has no valid variant/profile and is not installable. Use the helper (`com.xlxyvergil.xlvlib.variant.plain.ItemVariantStacks`):

```java
ItemStack card = ItemVariantStacks.of(MyCards.MY_CARD.get(), ResourceLocation.fromNamespaceAndPath("mycards", "my_card"));
List<ItemStack> all = ItemVariantStacks.build(MyCards.MY_CARD.get(), "my_card");
```

`of` returns `ItemStack.EMPTY` when the definition is not loaded; `build` returns an empty list. Do not mutate an `EMPTY` stack. 1.20.1 writes root NBT; 1.21.1 writes `minecraft:custom_data` and rarity components. Use the helper on both lines. Add the returned stacks to your own creative tab/loot/tasks; XLCC's tab does not auto-discover your cards. `LibContent.registerHost` is only for JEI/Riven traversal, not ordinary card registration.

### 7. Restrictions, custom slots and optional TaCZ hooks

Generic restriction is unrestricted by default. Override `protected WeaponRestriction restrictionFor(String path)` on your item if needed, or register a namespace-isolated table with `WeaponModRules.registerNamespacedRestrictionResolver(priority, "mycards", path -> ...)`. The resolver returns `null` for paths it does not own. Avoid the legacy bare-path `registerRestrictionResolver` in new code. `slotGroups` is separate from weapon-type restrictions.

Most cards only use built-in slots. To add a custom group, early in common initialization before the slot registry freezes, call `ModdingSlots.registerGroup(id, counted)` and `WeaponModSlots.register(WeaponModSlotGroup.builder(id, count)...build())`; the client also needs a panel module or tray for it. See [README_PANEL_API.md](README_PANEL_API.md). Old slot JSON is ignored.

For gun hooks extend `TaczWeaponModItem`, override the protected methods and never the final `*For` bridges. Because the hook contexts reference TaCZ, keep these classes in an isolated optional package and only register them when TaCZ is present; keep no-TaCZ cards on `WeaponModItem`. XLCC itself requires TaCZ and can extend the gun base directly. `ArgonScope` and `HeavyFirepower` in XLCC are real examples.

### 8. Datapack limits and troubleshooting

A datapack can override definitions for already registered items whose namespace and constructor whitelist match, including `maxLevel`, `xlvlib_modding`, `slotGroups` (referencing code-registered groups) and display metadata. It cannot register a new item, Java subclass, effect hook or slot definition, nor add a variant outside the host whitelist. Models/textures/lang still come from mod resources. `/reload` reloads definitions, not code-registered slots.

Checklist: depend on XLVLib 0.4.0; correct base and `stacksTo(1)`; valid same-namespace JSON with non-empty `slotGroups`; correct `xlvlib_modding`; valid stacks via `ItemVariantStacks`; assets/lang for every visual; test install/uninstall and save reload on both client and server.
