# TCC Lib 改装件开发指南

[简体中文](#简体中文) | [English](#english)

## 简体中文

本文面向希望把自己的改装件接入 TCCLib（`tcclib`）0.3.1 的模组作者。适用于 **1.20.1 Forge** 与 **1.21.1 NeoForge**；两版 API 基本一致，差异会在示例中单独标出。

## 1. 职责边界

- **TCCLib 提供引擎**：改装件基类、安装/卸载与 NBT 持久化、泰辛改装页、属性收集、融合等级、出售/分解公式、裂罅引擎、两个工作台与商店。
- **内容模组提供自己的卡片**：物品注册、变体 JSON、模型/贴图/语言、槽位定义与归属数据包、效果实现。TCC 是官方内容示例。
- 其他模组只需依赖 `tcclib`，**不需要依赖 TCC**；也不需要修改 TCCLib 源码。

TCCLib 自己只注册公共设施（工作台、融合容器）以及一张基础父卡 `tcclib:riven`（仅通用型）和基础未揭秘裂罅 `tcclib:riven_unidentified`。TCC 注册自己的 8 类型裂罅 `tcc:riven_*` 及对应词条池。

## 2. 添加依赖

开发时先在 TCCLib 工程执行 `gradlew publishToMavenLocal`，或使用已发布的 TCCLib Maven。

**1.20.1 Forge**

```groovy
repositories {
    mavenLocal()
    // 发布仓库：https://xlxyvergil.github.io/tcclib/ （按 TCCLib 的 README/构建脚本配置）
}

dependencies {
    implementation fg.deobf("com.xlxyvergil:tcclib-1.20.1:0.3.1") { transitive = false }
}
```

**1.21.1 NeoForge**

```groovy
dependencies {
    implementation("com.xlxyvergil:tcclib-1.21.1:0.3.1") { transitive = false }
}
```

在自己的 `mods.toml` / `neoforge.mods.toml` 中把 `tcclib` 声明为必需前置；不要把 TCCLib 再 jarJar 进自己的 jar，运行期由玩家单独安装。

## 3. 注册普通改装件（推荐入口）

普通改装件是**自己的 `Item` 子类继承 `WeaponModItem`**。一个物品可带多个 JSON 变体，不需要每张卡写一个 Java 类。

### 3.1 物品类

```java
package com.example.mycards;

import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.weapon.api.ModifierContext;
import com.xlxyvergil.tcclib.weapon.api.ModifierSink;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.tcclib.weapon.api.WeaponModProfile;
import com.xlxyvergil.tcclib.weapon.api.WeaponRestriction;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class MyCardItem extends WeaponModItem {

    public MyCardItem(Item.Properties properties) {
        // 变体 id 只写 path（不带命名空间），必须与 data/<你的modid>/weapon_mods/*.json 的文件名一致
        super(properties, "my_card", "my_card_gold");
    }

    @Override
    protected WeaponRestriction restrictionFor(String variantId) {
        // 例：镀金版只允许步枪；普通版不限制。不需要限制就返回 WeaponRestriction.any()
        return "my_card_gold".equals(variantId)
                ? WeaponRestriction.gunTypes("rifle")
                : WeaponRestriction.any();
    }

    @Override
    protected void collectModifiers(ItemStack self, ItemVariantDefinition definition,
                                    WeaponModProfile profile, ModifierContext context,
                                    ModifierSink sink) {
        // 安装到武器后输出属性修饰符；key 在同一改装件内必须唯一
        double amount = "my_card_gold".equals(profile.variantId()) ? 0.08D : 0.05D;
        sink.add(Attributes.ARMOR, AttributeModifier.Operation.MULTIPLY_BASE, amount, "my_armor");
    }
}
```

说明：

- `variantId` 在回调里是**不带命名空间的 path**（如 `my_card_gold`）。
- `collectModifiers` 在安装后由引擎收集；可以通过 `FusionData.from(self)` 或 `self` 的 NBT 读取自定义状态/融合等级。
- 其他可覆写钩子见第 5 节。
- 槽位归属不写在 Java 里，必须由变体 JSON 的 `slotGroups` 声明（见 3.4 与第 5 节）。武器类型限制仍可按全局变体 path 用 `WeaponModRules.registerRestrictionResolver(priority, resolver)` 注册；通常推荐像上面一样直接覆写。

### 3.2 注册物品

**1.20.1 Forge**

```java
public final class MyCards {
    public static final String MODID = "mycards";
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MODID);

    public static final RegistryObject<Item> MY_CARD = ITEMS.register("my_card",
            () -> new MyCardItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
}
```

在主类构造器里 `MyCards.ITEMS.register(modEventBus);`。

**1.21.1 NeoForge**

```java
public final class MyCards {
    public static final String MODID = "mycards";
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, MODID);

    public static final DeferredHolder<Item, Item> MY_CARD = ITEMS.register("my_card",
            () -> new MyCardItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
}
```

在主类构造器里 `MyCards.ITEMS.register(modEventBus);`。

改装件必须是可堆叠数量为 1 的物品；安装时 `stack.getCount()` 必须为 1。

### 3.3 可选：在变体 JSON 中配置等级上限 `maxLevel`

融合等级上限与稀有度、TOML 完全解耦：唯一来源是该变体定义 JSON 顶层的可选整数 `maxLevel`（>= 0）。

- 配置了 `maxLevel > 0`：该变体可融合升级，最高内部等级为 `maxLevel`，强化界面/工具提示/费用/分解与出售都按它计算；旧存档里超出的等级读取时夹紧到 `maxLevel`，但不会改写原始 NBT。
- 未配置 `maxLevel`：该变体没有等级系统——有效等级恒为 0，不显示等级行，不能融合升级，也不进入可用内融核心分解/出售的集合。旧存档中已有的等级标签保留但不生效。未配置的可选字段不会拒绝定义。
- 配置了非法值（负数、浮点、字符串、布尔、null、数组/对象或超出 int 范围）：只记录一次诊断日志，并按 0（没有等级系统）处理；不会抛异常，也不会导致整张变体表被拒绝。运行时不会自动改写非法原文。
- 原始 JSON 会随现有变体同步通道整份下发到客户端，`maxLevel` 字段随原文保留；服务端与客户端解析同一份定义，得到同一个上限。
- 不再有物品级/稀有度级等级规则注册表：不要通过稀有度、配置或任何旧 API 覆盖等级上限。
- EBC（基础内融核心消耗）与等级缩放黑名单仍走 `EngineSettings.Provider` 的 `ebc` / `levelScaleBlacklist`，与 `maxLevel` 解耦。

示例：`data/mycards/weapon_mods/my_card.json` 顶层加 `"maxLevel": 10` 即启用 10 级上限；省略则没有等级系统。

### 3.4 数据包：变体定义

每个变体一个 JSON，放在 `data/<命名空间>/weapon_mods/<变体path>.json`。例如 `data/mycards/weapon_mods/my_card.json`：

```json
{
  "series": "my_card",
  "translationKey": "item.mycards.my_card",
  "rarity": "minecraft:rare",
  "icon": "mycards:item/my_card",
  "modelPredicateValue": 1,
  "slotGroups": ["tcclib:normal"]
}
```

`data/mycards/weapon_mods/my_card_gold.json`：

```json
{
  "series": "my_card",
  "translationKey": "item.mycards.my_card_gold",
  "rarity": "minecraft:epic",
  "icon": "mycards:item/my_card_gold",
  "modelPredicateValue": 2,
  "slotGroups": ["tcclib:normal"]
}
```

字段：

| 字段 | 必填 | 说明 |
|---|---|---|
| `series` | 是 | 变体系列；同一物品的多个变体填同一个系列名，便于 `ItemVariantStacks.build` 批量生成 |
| `translationKey` | 是 | 物品显示名语言键 |
| `rarity` | 是 | 稀有度 id；原版 `minecraft:common/uncommon/rare/epic` 或 `tcclib:rift` |
| `icon` | 是 | 图标资源 id（TCC 用作 tooltip/列表图标） |
| `modelPredicateValue` | 是 | 数值，模型谓词读取它来选择覆盖模型 |
| `slotGroups` | 武器改装件**必须** | 允许安装的槽组 id 非空字符串数组（如 `["tcclib:normal"]`、`["tcc:special"]`）。缺省时该改装件不允许进入任何槽；显式写空数组或非法项会拒绝整条定义。通用非武器变体可不填 |
| `maxLevel` | 否 | 融合等级上限的唯一来源，非负整数；缺省或非法时按 0 处理（没有等级系统：不显示等级行、不能融合升级）；非法值只记一次诊断，不拒绝整条定义 |

**重要约束**：定义的命名空间必须等于物品注册命名空间。物品是 `mycards:my_card`，JSON 就必须在 `data/mycards/...`；写到别的命名空间会被 `profileOf` 判为无效，物品无法安装。构造函数里的变体 id、JSON 文件名、`ItemVariantStacks` 使用的变体 id 三者必须一致。每个 `WeaponModItem` 变体还必须显式声明 `slotGroups`，没有默认普通槽兜底。

### 3.5 资源：模型、贴图、语言与模型谓词

物品模型 `assets/mycards/models/item/my_card.json`：

```json
{
  "parent": "item/generated",
  "textures": { "layer0": "mycards:item/my_card" },
  "overrides": [
    { "predicate": { "mycards:weapon_mod_variant": 1 }, "model": "mycards:item/my_card_v" },
    { "predicate": { "mycards:weapon_mod_variant": 2 }, "model": "mycards:item/my_card_gold_v" }
  ]
}
```

各变体模型（如 `assets/mycards/models/item/my_card_v.json`、`my_card_gold_v.json`）为普通 `item/generated` 模型，贴图放到 `assets/mycards/textures/item/`。谓词名可自取，建议 `<你的modid>:weapon_mod_variant`，不要复用 `tcc:` 命名空间。

客户端在模型烘焙前注册谓词：

**1.20.1 Forge**

```java
@Mod.EventBusSubscriber(modid = MyCards.MODID, bus = Mod.EventBusSubscriber.Bus.MOD,
        value = Dist.CLIENT)
public final class MyClientSetup {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemVariantModelProperties.registerAll(
                new ResourceLocation(MyCards.MODID, "weapon_mod_variant"),
                MyCards.MY_CARD.get()));
    }
}
```

**1.21.1 NeoForge**

```java
@EventBusSubscriber(modid = MyCards.MODID, bus = EventBusSubscriber.Bus.MOD,
        value = Dist.CLIENT)
public final class MyClientSetup {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemVariantModelProperties.registerAll(
                ResourceLocation.fromNamespaceAndPath(MyCards.MODID, "weapon_mod_variant"),
                MyCards.MY_CARD.get()));
    }
}
```

语言文件 `assets/mycards/lang/zh_cn.json` / `en_us.json` 至少提供 `item.mycards.my_card`、`item.mycards.my_card_gold` 等名称；缺少会显示原始翻译键。tooltip 数值格式由 `WeaponModTooltips`/变体条目提供，通常无需重复写。

### 3.6 创建带变体的物品栈

**不要用裸的 `new ItemStack(MY_CARD.get())`**：没有变体 NBT 的栈没有有效画像（`profileOf` 返回 null），无法安装。

```java
// 指定变体
ItemStack gold = ItemVariantStacks.of(
        MyCards.MY_CARD.get(),
        ResourceLocation.fromNamespaceAndPath(MyCards.MODID, "my_card_gold"));

// 按系列构建全部变体（创造页/战利品/任务奖励）
List<ItemStack> all = ItemVariantStacks.build(MyCards.MY_CARD.get(), "my_card");
```

`ItemVariantStacks.of` 在变体定义尚未同步/加载时返回空栈，调用方应判空；`build` 未找到定义时返回空列表。

### 3.7 玩家如何获得与界面显示

- TCCLib 不会自动把其他模组的卡放进 TCC 的创造页；请在自己的创造模式标签页、战利品表、配方或任务奖励中发放上面的变体栈。
- 只要物品是合法的 `WeaponModItem`，无需额外注册就会出现在泰辛工作台的改装页并接受安装/卸载，支持左键/右键/数字键/F/拖拽等原版槽位操作；安装前校验由服务端 `TeshinModSession.canInstall` 完成。
- 安装后的属性修饰符由 `WeaponModAttributeHandler` 输出；武器换手/改装变化时由 `EquipmentRefreshHandler` 通知 TACZ 重算缓存。
- 槽位类型行由 `WeaponModSlotTooltip.lines(stack)` 按数据包归属与已同步槽组生成；可在自己的 tooltip 层调用。
- 普通改装件不需要调用 `LibContent.registerHost`（那是裂罅展示/JEI 宿主链使用的）。

## 4. 属性与效果扩展点

`WeaponModItem` 提供以下可覆写方法（均通过引擎桥接，请覆写 `protected` 版本而不是 `*For` final 版本）：

| 方法 | 时机/用途 |
|---|---|
| `collectModifiers(...)` | 安装后的常驻属性；用 `ModifierSink.add(attribute, operation, amount, key)` 输出。`ModifierContext` 可查询同一把武器上的其他安装项（套装判定） |
| `collectPanelModifiers(...)` | 只用于武器面板显示的属性 |
| `onGunFire(GunFireContext)` | 持有者用枪开火 |
| `onGunHeadshot(GunHeadshotContext)` | 枪械爆头 |
| `onGunKill(GunKillContext)` | 枪械击杀 |
| `onGunHurtPre(GunHurtContext)` | 枪械伤害结算前 |
| `onHurt(OwnerHurtContext)` | 持有者受伤 |
| `onLivingDeath(OwnerKillContext)` | 持有者击杀目标 |
| `appendVariantTooltip(...)` | 自定义 tooltip 行；父类仍会输出引擎生成的属性/等级信息 |

效果可读取安装的 `ItemStack`（含融合等级、你的自定义 NBT）与 `WeaponModProfile`（当前变体）。修改属性、施加 Buff、触发粒子/音效都由宿主自己决定。

## 5. 自定义槽位：代码注册与归属

槽组（数量、布局位置、配色/贴图/文案键）改为**双端 common 代码注册**：`WeaponModSlots.register(WeaponModSlotGroup)`。TCCLib **不再读取** `data/<ns>/weapon_mod_slots/*.json`；旧数据包/资源包里的这类文件不会生效，`/reload` 也不会改变槽组或已打开界面的布局。

核心库内置三组由 `WeaponModSlotDefaults` 在 `Tcclib` 构造期注册，数量固定为 `tcclib:normal` 8 格 / `tcclib:special` 1 格 / `tcclib:arcane` 1 格，全部视觉与文案字段按原定义保留。第三方模组（示例：XLVB 的 `XlvbWeaponSlots.registerGroups()`）在自己的 **common 构造期**注册自有槽组；所有模组构造完成后注册表在 `FMLCommonSetupEvent` 冻结。

### 5.1 槽组定义（代码注册）

在模组 common 构造器里构造并注册，字段与原 JSON 定义一一对应：

```java
WeaponModSlots.register(WeaponModSlotGroup.builder(new ResourceLocation("mycards", "special"), 2)
        .columns(2)
        .offset(0, 44)
        .order(200)
        .colors(0xFFB08D45, 0xFFF1E9D6, 0xFFB8860B, 0xFFEAE0C4)
        .texture(new ResourceLocation("mycards", "textures/slot/special.png"))
        .tooltip("gui.mycards.slot.special", "gui.mycards.slot.special.desc")
        .build());
```

| 字段 / Builder | 必填 | 说明 |
|---|---|---|
| `count`（`builder(id, count)`） | 是 | 槽位格数，`1..64` |
| `columns(int)` | 否 | 网格列数，默认 `1`，范围 `1..64` |
| `offset(x, y)` | 否 | 相对普通槽网格左上角的像素偏移，默认 `0` |
| `order(int)` | 否 | 排序权，默认 `1000`；小的在前，同权按 id 字典序稳定排序（不同 id 允许相同 order） |
| `colors(border, fill, hoverBorder, hoverFill)` | 否 | ARGB 整数，缺省沿用内置金白配色 |
| `texture(ResourceLocation)` | 否 | 槽内底图完整资源 id，如 `mycards:textures/slot/special.png` |
| `tooltip(nameKey, descriptionKey)` | 否 | 空槽提示与改装件 tooltip 的槽位显示名语言键 |

**注册规则**：同一 id 注册完全相同的定义是幂等的；同 id 但任一字段不同会记录错误并抛 `IllegalArgumentException`（消息含 id 与逐字段差异），已注册定义保持不变；注册表冻结后（common setup 完成后）任何 `register` 都会记录错误并抛 `IllegalStateException`。槽位按 `group + index` 存 NBT，全局序号按「order 升序 + id 字典序」动态计算。

### 5.2 改装件归属

在变体 JSON（`data/<ns>/weapon_mods/*.json`，仍由数据包加载）中用 `slotGroups` 声明可安装的槽组类型 id，可填一个或多个已注册槽组：

```json
"slotGroups": ["mycards:special"]
```

必须是**非空合法 id 数组**；缺省时该 `WeaponModItem` 的 `allowedSlotGroups` 为空，任何槽都放不进去。若引用了未注册的槽组，同样不满足该槽的安装准入。普通件填 `["tcclib:normal"]`，特殊/赋能件填 `["tcclib:special"]` / `["tcclib:arcane"]`；卡牌只声明槽组 id，不声明几何位置或格数。

### 5.3 同步与显示

- 槽组注册在两端 common 代码中完成；登录与 `/reload` 时服务端把冻结后的完整注册表快照（内置三组 + 各模组注册组）下发给客户端做**严格一致性校验**：与本机代码注册表逐 id 全字段一致时确认成功且不改动注册表；不一致、空表或非法条目整包拒绝并记录诊断，永不覆盖本地已冻结注册表。支持范围仅限同整合包/同槽组注册集。数据包不再参与槽组定义。
- `WeaponModSlots.groups()` / `totalSlots()` / `ordinalOf(...)` 等全部读取当前（同步后）的代码注册表；不要写死槽组数量或全局下标。
- `WeaponModSlotTooltip.lines(stack)` 根据变体归属与已注册槽组生成「槽位：…」tooltip 行；槽名取槽位定义的 `nameKey`。
- 网络协议版本保持现状；新增或修改槽组需要更新模组代码并在 common 构造期注册，不能通过数据包配置。
- 想为自己的槽组提供独立坐标、槽框/附加图标/弹层绘制与输入处理（而不是交给库默认网格）？见
  [README_PANEL_API.md](README_PANEL_API.md)：`WeaponModPanelModule`（common）与 `ClientWeaponModPanelModule`（client）
  采用严格模块契约——全页唯一正整数 `order`、模块自身声明的 `size`、相对本模块盒的局部 `layout` 与 `canInstall`；
  所有模块盒与武器格均以 `frame.inventoryCenterX()` 居中，武器格由库固定在全部模块上方（`frame.moduleTop() = 54`），
  相邻模块间隔 10px。未写模块的未认领槽组仍由库内置默认模块放入模块声明的默认托盘；任何尺寸/布局错误直接抛错，
  无旧布局回退。1.21.1 NeoForge 的 `FMLClientSetupEvent#enqueueWork` 注册示例见该文档。

## 6. 裂罅（Riven）扩展

裂罅功能（揭示/重抽/锁定/词条生成/权重/属性输出/工作台）全在 TCCLib；具体裂罅卡是内容模组的物品 + 数据包。

### 6.1 官方分工

- TCCLib 提供：引擎基类 `RivenItem`、`RivenData`、`RivenGenerator`、`RivenPoolManager`、工作台；基础父卡 `tcclib:riven`（只有通用型 `riven_general`）、基础未揭秘 `tcclib:riven_unidentified`。
- TCC 提供：`tcc:riven`（`TccRivenItem extends RivenItem`）及 8 个真实变体 `tcc:riven_pistol/rifle/shotgun/sniper/smg/mg/rpg/general`、8 个模型、8 条 `data/tcc/weapon_mods/riven_*.json`、8 个属性池 `data/tcc/riven_pools/*.json`。TCC 的 priority 为 100，是安装 TCC 时的主宿主。

### 6.2 另一个模组想提供自己的裂罅宿主

1. 继承 `RivenItem` 注册自己的宿主物品（必须 `stacksTo(1)`，建议稀有度 `LibRarities.RIFT`）；`RivenItem` 白名单固定为八个现有变体 path：`riven_pistol`、`riven_rifle`、`riven_shotgun`、`riven_sniper`、`riven_smg`、`riven_mg`、`riven_rpg`、`riven_general`。
2. 在自己的命名空间提供 `data/<modid>/weapon_mods/riven_*.json`（字段同上，`series` 为 `"riven"`，`translationKey` 自定义）以及对应模型/贴图/语言。
3. 提供属性池 `data/<modid>/riven_pools/*.json`。池文件名对应类型（`pistol`、`rifle`、`shotgun`、`sniper`、`smg`、`mg`、`rpg`、`general`），格式示例（完整参考 TCC 的 `data/tcc/riven_pools/pistol.json`）：

```json
{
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
    }
  ]
}
```

4. 在 common 入口登记宿主（priority 越小越早、越高越优先成为主宿主）：

```java
// 1.20.1 用 new ResourceLocation(...)；1.21.1 用 ResourceLocation.fromNamespaceAndPath(...)
RivenHosts.register(ResourceLocation.fromNamespaceAndPath("mycards", "riven"), 50);
LibContent.registerHost(() -> MyCards.MY_RIVEN); // JEI/宿主展示链；Forge 为 RegistryObject，NeoForge 为 DeferredHolder
```

如果还要自己的未揭秘卡：

```java
RivenContent.registerUnidentified(
        ResourceLocation.fromNamespaceAndPath("mycards", "riven_unidentified"),
        50, () -> MyCards.MY_RIVEN_UNIDENTIFIED);
```

`RivenContent.isUnidentified` 接受所有已登记版本；工作台揭示产物落到当前主宿主支持的裂罅类型。

### 6.3 当前限制

- `RivenType` 固定为 8 类；纯数据包可以定义这 8 类变体与词条池，不能凭空增加第 9 个类型（需要改库并升级版本）。
- 揭示/新生成产物只使用 `RivenHosts.primary()`（最高优先级宿主）；TCC 使用 100。若只是追加自己的可选宿主、希望 TCC 继续主产出，请使用较低优先级（如 50）。
- 多模组同时为同一类型提供词条池时，当前 `RivenPoolManager.poolFor` 的选择顺序并非显式按宿主绑定；建议各扩展使用独立类型池或在整合包中只保留一套同类型池。
- 其他作者的普通改装件建议走第 3 节 `WeaponModItem`，它已经可安装、升级、出售，不需要占用裂罅主宿主。

## 7. 出售、分解与融合等级

出售不是逐卡数据包，而是按**稀有度 + 融合等级**现算（唯一实现 `FusionUpgradeUtil`，客户端界面、JEI、服务端结算共用）：

- 可升级改装件：`COMMON floor(10/3 × L + 5)`，`UNCOMMON floor(7.5 × L + 10)`，`RARE floor(12.5 × L + 15)`，`EPIC` / `RIFT` 为 `20 × (1 + L)`。
- 融合容器按已存内融核心数返还，空容器不可卖。
- 其他物品/不可升级改装件 `sellValue = 0`，不可出售。
- 未在变体 JSON 配置 `maxLevel`（或非法按 0）的卡没有等级系统：有效等级恒为 0，不进入强化/分解/出售集合；旧 NBT 中的等级不会被改写，但不再生效。

## 8. 常见问题排查

| 现象 | 排查 |
|---|---|
| 物品紫黑块/无模型 | 检查模型路径、贴图路径、父模型 overrides 的谓词命名空间，以及客户端是否在 `FMLClientSetupEvent#enqueueWork` 注册了物品谓词 |
| 放不进改装槽 | 不能是裸 `new ItemStack(item)`，必须用 `ItemVariantStacks.of/build` 带 `tcc_variant`；确认数量为 1、物品是 `WeaponModItem`；检查 `data/<命名空间>/weapon_mods` 与物品同名空间；检查 `restrictionFor` 枪型是否匹配；确认变体 JSON 显式写了正确的 `slotGroups`，且对应槽位 JSON 已被服务端加载并同步到客户端 |
| 变体/槽位定义改完没变化 | 执行 `/reload` 或重进世界并重开改装界面；变体与槽位定义都由 TCCLib 同步，专用服需装数据包、客户端由服务端下发 |
| 名称显示 `item.xxx.yyy` | 缺少对应语言键或语言文件未打进 jar |
| 等级上限不对 | 唯一来源是该变体定义 JSON 顶层的可选整数 `maxLevel`（>=0）；缺省/非法按 0（没有等级系统），与稀有度和 TOML 无关。改完执行 `/reload`，并确认该字段在顶层且是严格整数 |
| 卡不能卖 | 出售只支持变体 `maxLevel > 0` 的可升级改装件或融合容器；未配置 `maxLevel` 的卡没有等级系统，不可出售 |
| 需要完整内容示例 | 查看 TCC 的 `TccWeaponModItem`、`ArgonScope`、`WeaponModRestrictions`、`TccRivenItem`，以及 `data/tcc/weapon_mods`、`data/tcc/riven_pools`；槽组代码注册示例见 `WeaponModSlotDefaults`（TCCLib）与 `XlvbWeaponSlots.registerGroups()`（XLVB） |

## 9. 发布前检查清单

- [ ] 模组元数据声明 `tcclib` 为必需依赖，版本与 0.3.1 API 对齐
- [ ] 物品继承 `WeaponModItem` 且 `stacksTo(1)`
- [ ] 变体 id（构造函数）、JSON 文件名、`ItemVariantStacks` 查询 id 三者一致，命名空间等于物品命名空间
- [ ] `data/<modid>/weapon_mods/*.json`、`assets/<modid>/models/item/*.json`、贴图、中英文语言键齐全
- [ ] 每个武器改装件 JSON 都显式声明非空 `slotGroups`；使用的自定义槽组已在 common 构造期通过 `WeaponModSlots.register(...)` 代码注册，且无 id/定义冲突
- [ ] 客户端注册了变体模型谓词
- [ ] 发放物品的地方用 `ItemVariantStacks` 生成带 NBT 的栈
- [ ] 需要等级系统时在对应变体 JSON 顶层显式写 `"maxLevel": N`（>=0 的严格整数）；不需要等级系统则不写。无需也无法通过稀有度、TOML 或注册表覆盖
- [ ] 需要槽位类型 tooltip 时调用 `WeaponModSlotTooltip.lines(stack)`，未写死槽组数量、下标或颜色
- [ ] 如需裂罅：自己的宿主、8 类定义/属性池、宿主优先级与 `RivenContent` 登记完整
- [ ] 专用服务端与客户端都实际测试过安装、卸载、重进存档后属性仍然存在

---

# English

This guide is for mod authors who want to add their own weapon modification items to **TCCLib (`tcclib`) 0.3.1**. It applies to **1.20.1 Forge** and **1.21.1 NeoForge**. The API is essentially the same on both lines; loader-specific differences are called out in the examples.

## 1. Responsibilities

- **TCCLib provides the engine**: the modifier base class, install/uninstall and NBT persistence, the Teshin mod screen, attribute collection, fusion levels, selling/dismantling formulas, the Riven engine, both workbenches and the shop.
- **Content mods provide their own cards**: item registration, variant JSON, models/textures/lang, slot definition/assignment datapacks and effect implementations. TCC is the official sample content mod.
- Third-party mods only depend on `tcclib`, **not on TCC**, and never need to edit TCCLib itself.

TCCLib itself only registers shared facilities (workbenches, the fusion vessel), the basic parent card `tcclib:riven` (general type only) and the basic unidentified Riven `tcclib:riven_unidentified`. TCC registers its own eight typed Rivens `tcc:riven_*` and their affix pools.

## 2. Dependency

For local development run `gradlew publishToMavenLocal` in the TCCLib project first, or use the published TCCLib Maven repository.

**1.20.1 Forge**

```groovy
repositories {
    mavenLocal()
    // Published repo: https://xlxyvergil.github.io/tcclib/ (configure as in TCCLib's build files)
}

dependencies {
    implementation fg.deobf("com.xlxyvergil:tcclib-1.20.1:0.3.1") { transitive = false }
}
```

**1.21.1 NeoForge**

```groovy
dependencies {
    implementation("com.xlxyvergil:tcclib-1.21.1:0.3.1") { transitive = false }
}
```

Declare `tcclib` as a mandatory dependency in your `mods.toml` / `neoforge.mods.toml`. Do not jar-in-jar TCCLib again; players install it as a separate required mod.

## 3. Registering an ordinary modification card (recommended path)

An ordinary card is **your own `Item` subclass extending `WeaponModItem`**. One item can expose multiple JSON variants; you do not need one Java class per card.

### 3.1 Item class

```java
package com.example.mycards;

import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.weapon.api.ModifierContext;
import com.xlxyvergil.tcclib.weapon.api.ModifierSink;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.tcclib.weapon.api.WeaponModProfile;
import com.xlxyvergil.tcclib.weapon.api.WeaponRestriction;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class MyCardItem extends WeaponModItem {

    public MyCardItem(Item.Properties properties) {
        // Variant ids are paths only (no namespace). They must match file names under data/<yourmodid>/weapon_mods/.
        super(properties, "my_card", "my_card_gold");
    }

    @Override
    protected WeaponRestriction restrictionFor(String variantId) {
        // Example: gold version is rifle-only; base version accepts any weapon.
        return "my_card_gold".equals(variantId)
                ? WeaponRestriction.gunTypes("rifle")
                : WeaponRestriction.any();
    }

    @Override
    protected void collectModifiers(ItemStack self, ItemVariantDefinition definition,
                                    WeaponModProfile profile, ModifierContext context,
                                    ModifierSink sink) {
        // Stat modifiers while installed. Keys must be unique within one modifier stack.
        double amount = "my_card_gold".equals(profile.variantId()) ? 0.08D : 0.05D;
        sink.add(Attributes.ARMOR, AttributeModifier.Operation.MULTIPLY_BASE, amount, "my_armor");
    }
}
```

Notes:

- `variantId` in callbacks is the **namespace-less path** (for example `my_card_gold`).
- `FusionData.from(self)` or the stack NBT can be used to read fusion level or your own state inside `collectModifiers`.
- Other overridable hooks are listed in section 4.
- Slot assignment is not written in Java: every weapon variant JSON must declare `slotGroups` (see 3.4 and section 5). Weapon-type restrictions can still be registered globally by variant path through `WeaponModRules.registerRestrictionResolver(priority, resolver)`; overriding on the item class is usually preferred.

### 3.2 Registering the item

**1.20.1 Forge**

```java
public final class MyCards {
    public static final String MODID = "mycards";
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MODID);

    public static final RegistryObject<Item> MY_CARD = ITEMS.register("my_card",
            () -> new MyCardItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
}
```

Call `MyCards.ITEMS.register(modEventBus);` from your mod constructor.

**1.21.1 NeoForge**

```java
public final class MyCards {
    public static final String MODID = "mycards";
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, MODID);

    public static final DeferredHolder<Item, Item> MY_CARD = ITEMS.register("my_card",
            () -> new MyCardItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
}
```

Call `MyCards.ITEMS.register(modEventBus);` from your mod constructor.

Modifier items must have max stack size 1; when installing, `stack.getCount()` must be exactly 1.

### 3.3 Optional: configure the level cap with `maxLevel` in the variant JSON

The fusion level cap is fully decoupled from rarity and TOML. Its only source is the optional top-level integer `maxLevel` (>= 0) in the variant definition JSON.

- `maxLevel > 0`: the variant can be fused and upgraded up to internal level `maxLevel`. The upgrade UI, tooltips, costs, dismantling and selling all use it. Saved levels above the cap are clamped when read, but the original NBT is never rewritten.
- No `maxLevel`: the variant has no level system. Its effective level is always 0, no level line is shown, it cannot be fused or upgraded, and it does not enter the upgradeable/dismantle/sell sets. Any old level tag in a save is kept but has no effect. Omitting this optional field never rejects the definition.
- Invalid value (negative, float, string, boolean, null, array/object or outside int range): one diagnostic is logged and the variant is treated as 0 (no level system). It never throws and never rejects the whole variant table. The invalid raw value is left untouched at runtime.
- The raw JSON is synced to clients in full by the existing variant sync channel, so `maxLevel` is preserved there too; server and client parse the same definition and agree on the cap.
- There is no item-level or rarity-level rule registry any more. Do not override the level cap through rarity, config or any legacy API.
- EBC (base endo cost) and the level-scale blacklist still come from `EngineSettings.Provider` (`ebc` / `levelScaleBlacklist`) and are independent of `maxLevel`.

Example: add top-level `"maxLevel": 10` to `data/mycards/weapon_mods/my_card.json` to enable a 10-level cap; omit it for no level system.

### 3.4 Datapack: variant definition

One JSON per variant under `data/<namespace>/weapon_mods/<variant-path>.json`. For example `data/mycards/weapon_mods/my_card.json`:

```json
{
  "series": "my_card",
  "translationKey": "item.mycards.my_card",
  "rarity": "minecraft:rare",
  "icon": "mycards:item/my_card",
  "modelPredicateValue": 1,
  "slotGroups": ["tcclib:normal"]
}
```

`data/mycards/weapon_mods/my_card_gold.json`:

```json
{
  "series": "my_card",
  "translationKey": "item.mycards.my_card_gold",
  "rarity": "minecraft:epic",
  "icon": "mycards:item/my_card_gold",
  "modelPredicateValue": 2,
  "slotGroups": ["tcclib:normal"]
}
```

| Field | Required | Meaning |
|---|---|---|
| `series` | yes | Variant series; use the same series for variants of one item so `ItemVariantStacks.build` can enumerate them |
| `translationKey` | yes | Display name language key |
| `rarity` | yes | Rarity id: vanilla `minecraft:common/uncommon/rare/epic` or `tcclib:rift` |
| `icon` | yes | Icon resource id used by tooltips/lists |
| `modelPredicateValue` | yes | Numeric value read by the item model predicate |
| `slotGroups` | **required for weapon modifiers** | Non-empty array of allowed slot-group ids, e.g. `["tcclib:normal"]` or `["tcc:special"]`. When omitted, the modifier can enter no slot; an explicit empty array or invalid entry rejects the whole definition. Non-weapon generic variants may omit it |
| `maxLevel` | no | The only source of the fusion level cap, a non-negative integer. Missing or invalid means 0 (no level system: no level line, cannot be fused or upgraded). An invalid value logs one diagnostic and does not reject the definition |

**Critical**: the definition namespace must equal the item registry namespace. For item `mycards:my_card`, JSON must live under `data/mycards/...`; another namespace makes `profileOf` invalid and the card cannot be installed. Variant ids in the constructor, JSON file names and `ItemVariantStacks` lookups must all match. Every `WeaponModItem` variant must also declare `slotGroups` explicitly; there is no fallback to the normal slot.

### 3.5 Assets: models, textures, language and predicate

Item model `assets/mycards/models/item/my_card.json`:

```json
{
  "parent": "item/generated",
  "textures": { "layer0": "mycards:item/my_card" },
  "overrides": [
    { "predicate": { "mycards:weapon_mod_variant": 1 }, "model": "mycards:item/my_card_v" },
    { "predicate": { "mycards:weapon_mod_variant": 2 }, "model": "mycards:item/my_card_gold_v" }
  ]
}
```

Each variant model (`my_card_v.json`, `my_card_gold_v.json`, etc.) is a normal `item/generated` model with textures under `assets/mycards/textures/item/`. The predicate name is yours to choose; `<yourmodid>:weapon_mod_variant` is recommended. Do not reuse the `tcc:` namespace.

Register the predicate on the client before models are baked:

**1.20.1 Forge**

```java
@Mod.EventBusSubscriber(modid = MyCards.MODID, bus = Mod.EventBusSubscriber.Bus.MOD,
        value = Dist.CLIENT)
public final class MyClientSetup {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemVariantModelProperties.registerAll(
                new ResourceLocation(MyCards.MODID, "weapon_mod_variant"),
                MyCards.MY_CARD.get()));
    }
}
```

**1.21.1 NeoForge**

```java
@EventBusSubscriber(modid = MyCards.MODID, bus = EventBusSubscriber.Bus.MOD,
        value = Dist.CLIENT)
public final class MyClientSetup {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemVariantModelProperties.registerAll(
                ResourceLocation.fromNamespaceAndPath(MyCards.MODID, "weapon_mod_variant"),
                MyCards.MY_CARD.get()));
    }
}
```

Provide `item.mycards.my_card`, `item.mycards.my_card_gold`, etc. in `assets/mycards/lang/en_us.json` and `zh_cn.json`; missing keys show raw translation keys. Tooltip values are normally formatted by `WeaponModTooltips` and the variant definition.

### 3.6 Creating variant stacks

**Never use a bare `new ItemStack(MY_CARD.get())`**: without variant NBT `profileOf` returns null and installation fails.

```java
// One specific variant
ItemStack gold = ItemVariantStacks.of(
        MyCards.MY_CARD.get(),
        ResourceLocation.fromNamespaceAndPath(MyCards.MODID, "my_card_gold"));

// All variants in a series (creative tab / loot / quest rewards)
List<ItemStack> all = ItemVariantStacks.build(MyCards.MY_CARD.get(), "my_card");
```

`ItemVariantStacks.of` returns an empty stack before definitions are loaded/synced; callers must check. `build` returns an empty list when no definitions are available.

### 3.7 Availability and UI

- TCCLib does not add your cards to TCC's creative tab. Distribute the variant stacks through your own creative tab, loot tables, recipes or quests.
- Any valid `WeaponModItem` works on the Teshin mod page without extra registration, including left/right click, number keys, F and drag interactions. Server-side validation lives in `TeshinModSession.canInstall`.
- Installed stat modifiers flow through `WeaponModAttributeHandler`; hand/mod changes notify TACZ to recompute through `EquipmentRefreshHandler`.
- Slot-type tooltip lines come from `WeaponModSlotTooltip.lines(stack)`, using the datapack assignment and synced slot definitions; call it from your own tooltip layer if needed.
- Ordinary cards do not need `LibContent.registerHost`; that chain is for Riven hosts/JEI display.

## 4. Stat and effect hooks

Override the `protected` methods on `WeaponModItem` (never the final `*For` bridge methods):

| Method | When / purpose |
|---|---|
| `collectModifiers(...)` | Always-on stats while installed; emit with `ModifierSink.add(attribute, operation, amount, key)`. `ModifierContext` exposes other mods on the same weapon for set bonuses |
| `collectPanelModifiers(...)` | Stats shown only on the weapon panel |
| `onGunFire(GunFireContext)` | Holder fires a gun |
| `onGunHeadshot(GunHeadshotContext)` | Gun headshot |
| `onGunKill(GunKillContext)` | Gun kill |
| `onGunHurtPre(GunHurtContext)` | Before gun damage resolves |
| `onHurt(OwnerHurtContext)` | Holder hurt |
| `onLivingDeath(OwnerKillContext)` | Holder kills a target |
| `appendVariantTooltip(...)` | Extra tooltip lines; the base class still emits engine stat/level lines |

Effect callbacks receive the installed `ItemStack` (fusion level and your own NBT) and `WeaponModProfile` (current variant).

## 5. Custom slots: code registration and assignments

Slot groups (count, layout position, colors/texture/tooltip keys) are now **registered in common code on both sides** via `WeaponModSlots.register(WeaponModSlotGroup)`. TCCLib **no longer reads** `data/<ns>/weapon_mod_slots/*.json`; leftover datapack/resource-pack files of that kind have no effect, and `/reload` never changes slot groups or the layout of an open screen.

TCCLib registers its three built-in groups from `WeaponModSlotDefaults` in the `Tcclib` constructor with fixed counts `tcclib:normal` 8 / `tcclib:special` 1 / `tcclib:arcane` 1 and all original visual/tooltip fields preserved. Third-party mods (for example XLVB's `XlvbWeaponSlots.registerGroups()`) register their own groups in their **common constructor**; the registry is frozen in `FMLCommonSetupEvent` after all mods have been constructed.

### 5.1 Slot group definition (code registration)

Build and register in your common constructor; fields map one-to-one to the former JSON definition:

```java
WeaponModSlots.register(WeaponModSlotGroup.builder(new ResourceLocation("mycards", "special"), 2)
        .columns(2)
        .offset(0, 44)
        .order(200)
        .colors(0xFFB08D45, 0xFFF1E9D6, 0xFFB8860B, 0xFFEAE0C4)
        .texture(new ResourceLocation("mycards", "textures/slot/special.png"))
        .tooltip("gui.mycards.slot.special", "gui.mycards.slot.special.desc")
        .build());
```

| Field / builder | Required | Meaning |
|---|---|---|
| `count` (`builder(id, count)`) | yes | Number of slots, `1..64` |
| `columns(int)` | no | Grid columns, default `1`, range `1..64` |
| `offset(x, y)` | no | Pixel offset from the normal grid's top-left, default `0` |
| `order(int)` | no | Sort weight, default `1000`; lower first, ties broken lexicographically by id, so different ids may share an order |
| `colors(border, fill, hoverBorder, hoverFill)` | no | ARGB ints; built-in gold/ivory colors when omitted |
| `texture(ResourceLocation)` | no | Full resource id for the inner slot texture, e.g. `mycards:textures/slot/special.png` |
| `tooltip(nameKey, descriptionKey)` | no | Translation keys for empty-slot hints and the modifier tooltip slot name |

**Registration rules**: registering the exact same definition for an existing id is idempotent; the same id with any differing field logs an error and throws `IllegalArgumentException` (message contains the id and per-field differences) while the registered definition stays unchanged; any `register` after the registry is frozen (after common setup) logs an error and throws `IllegalStateException`. Slots persist as `group + index` in NBT; global ordinals follow `order` ascending then id lexicographic.

### 5.2 Assigning modifiers

Declare one or more registered group type ids in the variant JSON (`data/<ns>/weapon_mods/*.json`, still datapack-loaded):

```json
"slotGroups": ["mycards:special"]
```

The value must be a **non-empty array of valid ids**. When omitted, that `WeaponModItem` has empty `allowedSlotGroups` and can enter no slot. Referencing an unregistered group also fails installation for that group. Ordinary cards use `["tcclib:normal"]`; special/arcane cards use `["tcclib:special"]` / `["tcclib:arcane"]`. Cards declare only group ids, never geometry or counts.

### 5.3 Loading, sync and display

- Groups are registered by common code on both sides. On login and `/reload` the server sends a snapshot of the frozen complete registry (three built-ins + all mod-registered groups) and the client performs a **strict consistency check**: an exact per-id, per-field match is confirmed as a no-op; a mismatch, empty or invalid snapshot is rejected as a whole with diagnostics and never overwrites the frozen local registry. Supported scope is the same modpack / same slot-group registration set. Datapacks no longer participate in slot group definitions.
- `WeaponModSlots.groups()` / `totalSlots()` / `ordinalOf(...)` all read the current (synced) code registry; never hardcode group counts or global ordinals.
- `WeaponModSlotTooltip.lines(stack)` builds the localized "Slot: …" tooltip line from the variant assignment and loaded definitions, using each group's `nameKey`.
- Adding or changing slot groups requires a mod code update registered in the common constructor; datapacks cannot configure them.
- Want dedicated coordinates, slot frames/icons/overlays and input handling for your own slot groups instead of the library's default grid? See
  [README_PANEL_API.md](README_PANEL_API.md) for `WeaponModPanelModule` / `ClientWeaponModPanelModule` and the strict module contract:
  a page-unique positive `order`, each module's own declared `size`, a module-local `layout` relative to its own box, and `canInstall`.
  All module boxes and the library-owned weapon slot are centered on `frame.inventoryCenterX()`; the weapon slot sits above every module
  (`frame.moduleTop() = 54`) and adjacent modules are separated by 10px. Default trays only receive slot groups that no module claims;
  any size/layout error throws and there is no legacy-layout fallback. The 1.21.1 NeoForge `FMLClientSetupEvent#enqueueWork` registration example is in that document.

## 6. Riven extensions

See [README_RIVEN.md](README_RIVEN.md) for the dedicated bilingual Riven guide. In short: the engine lives in TCCLib; TCC owns `tcc:riven` with eight JSON variants and eight affix pools. Third-party mods may register their own `RivenItem` hosts, definitions, pools and unidentified items, or simply ship ordinary `WeaponModItem` cards.

## 7. Selling, dismantling and fusion levels

Selling is not per-card datapack data; it is computed from **rarity + fusion level** by `FusionUpgradeUtil` (shared by client UI, JEI and server settlement):

- Upgradeable modifiers: `COMMON floor(10/3 × L + 5)`, `UNCOMMON floor(7.5 × L + 10)`, `RARE floor(12.5 × L + 15)`, `EPIC` / `RIFT` `20 × (1 + L)`.
- The fusion vessel returns its stored core count; an empty vessel cannot be sold.
- Other items and non-upgradeable modifiers return `sellValue = 0` and cannot be sold.
- Cards without `maxLevel` in their variant JSON (or with an invalid value, treated as 0) have no level system: the effective level is always 0 and they do not enter the upgrade/dismantle/sell sets. Old level NBT is not rewritten but no longer takes effect.

## 8. Troubleshooting

| Symptom | Check |
|---|---|
| Purple/black missing model | Model/texture paths, override predicate namespace, and client predicate registration inside `FMLClientSetupEvent#enqueueWork` |
| Cannot install into a slot | Must be created by `ItemVariantStacks.of/build` with `tcc_variant`; count must be 1; item must be a `WeaponModItem`; JSON namespace must equal item namespace; `restrictionFor` must accept the weapon type; confirm the variant JSON explicitly declares the right `slotGroups`, and the referenced slot group is registered in common code on both sides (check for conflict/frozen registration diagnostics in the log) |
| Variant/slot edits do nothing | Card variant JSON still reloads via `/reload` (reopen the modify screen). Slot groups are code-registered: datapack `weapon_mod_slots/*.json` files are ignored and `/reload` does not change slot counts/layout |
| Raw `item.xxx.yyy` name | Missing language key or language file not bundled in the jar |
| Wrong max level | The only source is the optional top-level integer `maxLevel` (>=0) in the variant JSON. Missing/invalid means 0 (no level system); rarity and TOML are irrelevant. Run `/reload` and make sure the field is top-level and a strict integer |
| Card cannot be sold | Selling only supports upgradeable modifiers with variant `maxLevel > 0` or fusion vessels. Cards without `maxLevel` have no level system and cannot be sold |
| Need complete sample content | See TCC's `TccWeaponModItem`, `ArgonScope`, `WeaponModRestrictions`, `TccRivenItem`, plus `data/tcc/weapon_mods` and `data/tcc/riven_pools`; slot group code registration samples are `WeaponModSlotDefaults` (TCCLib) and `XlvbWeaponSlots.registerGroups()` (XLVB) |

## 9. Pre-release checklist

- [ ] Mod metadata requires `tcclib` and targets the 0.3.1 API
- [ ] Item extends `WeaponModItem` with `stacksTo(1)`
- [ ] Constructor variant ids, JSON file names and `ItemVariantStacks` ids match; namespace equals item namespace
- [ ] `data/<modid>/weapon_mods/*.json`, item/variant models, textures and en_us/zh_cn language keys are bundled
- [ ] Every weapon modifier JSON explicitly declares non-empty `slotGroups`; any custom groups are registered from code in the common constructor (`WeaponModSlots.register(...)`) with no id/definition conflict
- [ ] Client registers the variant model predicate
- [ ] Every stack giver uses `ItemVariantStacks`
- [ ] For a level system, write `"maxLevel": N` (a strict integer >= 0) at the top level of the variant JSON; omit it for no level system. Rarity, TOML and registries cannot override it
- [ ] Slot tooltip lines use `WeaponModSlotTooltip.lines(stack)` when needed; no group count, ordinal or color is hardcoded
- [ ] Riven hosts/definitions/pools/priorities and `RivenContent` registrations are complete when shipping Rivens
- [ ] Tested on dedicated server and client: install, uninstall, and persistence after relog
