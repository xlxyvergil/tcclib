# TCC Lib 改装件开发指南

[简体中文](#简体中文) | [English](#english)

## 简体中文

本文面向希望把自己的改装件接入 TCCLib（`tcclib`）0.3.0 的模组作者。适用于 **1.20.1 Forge** 与 **1.21.1 NeoForge**；两版 API 基本一致，差异会在示例中单独标出。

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
    implementation fg.deobf("com.xlxyvergil:tcclib-1.20.1:0.3.0") { transitive = false }
}
```

**1.21.1 NeoForge**

```groovy
dependencies {
    implementation("com.xlxyvergil:tcclib-1.21.1:0.3.0") { transitive = false }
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

### 3.3 可选：为物品登记等级规则

不调用 `WeaponModRegistry` 时保持默认行为：按物品/变体的稀有度读取 `EngineSettings.Provider`（装了 TCC 时是 TCC 配置，仅 TCCLib 时是库默认值）。默认等级上限为 `COMMON/UNCOMMON 10`、`RARE/EPIC 12`、`RIFT 12`。

如需覆盖，在**客户端和服务端都会执行的 common 初始化代码**里登记（只保存引用，不创建物品）：

```java
// 1. 不需要等级系统：恒为 0 级，不能强化、分解或出售
WeaponModRegistry.register(() -> MyCards.MY_CARD.get(), WeaponModRegistry.noLevels());

// 2. 固定最大等级 5；升级 EBC 沿用该物品当前稀有度的默认值
WeaponModRegistry.register(() -> MyCards.MY_CARD.get(), WeaponModRegistry.fixedLevels(5));

// 3. 固定最大等级 5，并自定义基础 EBC = 20
WeaponModRegistry.register(() -> MyCards.MY_CARD.get(), WeaponModRegistry.fixedLevels(5, 20));

// 4. 明确沿用稀有度默认口径（与不登记等价）
WeaponModRegistry.register(() -> MyCards.MY_CARD.get(), WeaponModRegistry.rarityDefault());
```

规则：

- `fixedLevels(maxLevel)`：`maxLevel` 范围 `1..30`；显式 EBC 版本要求 `ebc > 0`。未显式指定 EBC 时，仍取该物品当前稀有度的默认 EBC（COMMON 10 / UNCOMMON 20 / RARE 30 / EPIC·RIFT 40）。
- 升到 `target` 级的累计消耗为 `EBC × (2^target − 1)`，实际从当前级升到目标级只扣差值；消耗用 `long` 计算并夹到 `int` 上限。
- `noLevels()`：读取等级恒为 0，即使 NBT 被手工写入等级也不生效；因当前出售/分解只面向可升级改装件，所以这类卡不参与强化与出售。
- 规则按**宿主物品**登记，同一物品的不同 JSON 变体共享同一规则；显式 EBC 未指定时按每个变体自身稀有度取默认 EBC。
- 重复登记同一物品以最后一次为准；登记对象必须是 `WeaponModItem`。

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

## 5. 自定义槽位：数据包定义与归属

槽位体系完全数据驱动，**没有代码注册 API，也不回退旧版代码解析器或默认槽**。核心库 `tcclib:normal`（8 格，4 列 × 2 行）本身也由随库内置的 `data/tcclib/weapon_mod_slots/normal.json` 定义。

### 5.1 槽位定义

每个槽组一个 JSON：`data/<命名空间>/weapon_mod_slots/<path>.json`，文件路径就是槽组 id（如 `mycards:special`）。示例 `data/mycards/weapon_mod_slots/special.json`：

```json
{
  "count": 2,
  "columns": 2,
  "offsetX": 0,
  "offsetY": 44,
  "order": 200,
  "borderColor": "#FFB08D45",
  "fillColor": "#FFF1E9D6",
  "hoverBorderColor": "#FFB8860B",
  "hoverFillColor": "#FFEAE0C4",
  "texture": "mycards:textures/slot/special.png",
  "nameKey": "gui.mycards.slot.special",
  "descriptionKey": "gui.mycards.slot.special.desc"
}
```

| 字段 | 必填 | 说明 |
|---|---|---|
| `count` | 是 | 槽位格数，`1..64` |
| `columns` | 否 | 网格列数，默认 `1`，范围 `1..64` |
| `offsetX` / `offsetY` | 否 | 相对普通槽网格左上角的像素偏移，默认 `0` |
| `order` | 否 | 排序权，默认 `1000`；小的在前，同权按 id 字典序 |
| `borderColor` / `fillColor` / `hoverBorderColor` / `hoverFillColor` | 否 | `#RRGGBB` 或 `#AARRGGBB`，缺省沿用内置金白配色 |
| `texture` | 否 | 槽内底图完整资源 id，如 `mycards:textures/slot/special.png` |
| `nameKey` / `descriptionKey` | 否 | 空槽提示与改装件 tooltip 的槽位显示名语言键；缺翻译时跳过该行，不显示原始键名 |

未知字段忽略；已提供字段非法则整条槽组被拒绝，不影响其它槽组。槽位按 `group + index` 存 NBT，全局序号按排序后的槽组动态计算。

### 5.2 改装件归属

在变体 JSON 中用 `slotGroups` 声明归属，可填一个或多个已定义槽组：

```json
"slotGroups": ["mycards:special"]
```

必须是**非空合法 id 数组**；缺省时该 `WeaponModItem` 的 `allowedSlotGroups` 为空，任何槽都放不进去。若引用了未加载的槽组，同样不满足该槽的安装准入。普通件填 `["tcclib:normal"]`；TCC 的 `tcc:special` / `tcc:arcane` 与对应归属全部在自己的数据包中。

### 5.3 加载、同步与显示

- 槽位定义由服务端数据包重载，登录与 `/reload` 时下发给客户端；客户端资源包不直接读取 `data/`。改完数据包后重开已打开的改装界面，确保按新槽数重建。
- `WeaponModSlots.groups()` / `totalSlots()` / `ordinalOf(...)` 等全部读取当前同步后的数据包结果，不要写死槽组数量或全局下标。
- `WeaponModSlotTooltip.lines(stack)` 根据变体归属与已加载槽组生成「槽位：…」tooltip 行；槽名取槽位定义的 `nameKey`。
- 网络协议版本已升到 `8`。新增或修改槽位只需改数据包，不再需要任何 common/client 初始化注册代码。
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
- `WeaponModRegistry.noLevels()` 的卡因封顶等级为 0，不进入强化/分解/出售集合。

## 8. 常见问题排查

| 现象 | 排查 |
|---|---|
| 物品紫黑块/无模型 | 检查模型路径、贴图路径、父模型 overrides 的谓词命名空间，以及客户端是否在 `FMLClientSetupEvent#enqueueWork` 注册了物品谓词 |
| 放不进改装槽 | 不能是裸 `new ItemStack(item)`，必须用 `ItemVariantStacks.of/build` 带 `tcc_variant`；确认数量为 1、物品是 `WeaponModItem`；检查 `data/<命名空间>/weapon_mods` 与物品同名空间；检查 `restrictionFor` 枪型是否匹配；确认变体 JSON 显式写了正确的 `slotGroups`，且对应槽位 JSON 已被服务端加载并同步到客户端 |
| 变体/槽位定义改完没变化 | 执行 `/reload` 或重进世界并重开改装界面；变体与槽位定义都由 TCCLib 同步，专用服需装数据包、客户端由服务端下发 |
| 名称显示 `item.xxx.yyy` | 缺少对应语言键或语言文件未打进 jar |
| 等级上限不对 | 未登记 `WeaponModRegistry` 时走稀有度配置；检查是否重复登记、是否在 common 两端都执行了登记 |
| 卡不能卖 | 出售只支持可升级改装件或融合容器；检查该卡是否被登记为 `noLevels()` 或稀有度不在支持范围 |
| 需要完整内容示例 | 查看 TCC 的 `TccWeaponModItem`、`ArgonScope`、`WeaponModRestrictions`、`TccRivenItem`，以及 `data/tcc/weapon_mods`、`data/tcc/weapon_mod_slots`、`data/tcc/riven_pools` |

## 9. 发布前检查清单

- [ ] 模组元数据声明 `tcclib` 为必需依赖，版本与 0.3.0 API 对齐
- [ ] 物品继承 `WeaponModItem` 且 `stacksTo(1)`
- [ ] 变体 id（构造函数）、JSON 文件名、`ItemVariantStacks` 查询 id 三者一致，命名空间等于物品命名空间
- [ ] `data/<modid>/weapon_mods/*.json`、`assets/<modid>/models/item/*.json`、贴图、中英文语言键齐全
- [ ] 每个武器改装件 JSON 都显式声明非空 `slotGroups`；使用的自定义槽组已在 `data/<modid>/weapon_mod_slots/*.json` 定义并随 jar 打包
- [ ] 客户端注册了变体模型谓词
- [ ] 发放物品的地方用 `ItemVariantStacks` 生成带 NBT 的栈
- [ ] 如需自定义等级：common 两端都调用 `WeaponModRegistry.register`
- [ ] 需要槽位类型 tooltip 时调用 `WeaponModSlotTooltip.lines(stack)`，未写死槽组数量、下标或颜色
- [ ] 如需裂罅：自己的宿主、8 类定义/属性池、宿主优先级与 `RivenContent` 登记完整
- [ ] 专用服务端与客户端都实际测试过安装、卸载、重进存档后属性仍然存在

---

# English

This guide is for mod authors who want to add their own weapon modification items to **TCCLib (`tcclib`) 0.3.0**. It applies to **1.20.1 Forge** and **1.21.1 NeoForge**. The API is essentially the same on both lines; loader-specific differences are called out in the examples.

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
    implementation fg.deobf("com.xlxyvergil:tcclib-1.20.1:0.3.0") { transitive = false }
}
```

**1.21.1 NeoForge**

```groovy
dependencies {
    implementation("com.xlxyvergil:tcclib-1.21.1:0.3.0") { transitive = false }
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

### 3.3 Optional: register a level rule for your item

If you never call `WeaponModRegistry`, behavior stays unchanged: max level and EBC are resolved from the item variant's rarity through `EngineSettings.Provider` (TCC config when TCC is installed, library defaults otherwise). Defaults are `COMMON/UNCOMMON 10`, `RARE/EPIC 12`, `RIFT 12`.

To override, register from **common initialization code that runs on both client and server** (only references are stored; no item is created):

```java
// 1. No level system: always level 0; cannot be upgraded, dismantled or sold
WeaponModRegistry.register(() -> MyCards.MY_CARD.get(), WeaponModRegistry.noLevels());

// 2. Fixed max level 5; EBC follows the rarity default for the current stack
WeaponModRegistry.register(() -> MyCards.MY_CARD.get(), WeaponModRegistry.fixedLevels(5));

// 3. Fixed max level 5 and explicit base EBC = 20
WeaponModRegistry.register(() -> MyCards.MY_CARD.get(), WeaponModRegistry.fixedLevels(5, 20));

// 4. Explicitly use rarity defaults (same as not registering)
WeaponModRegistry.register(() -> MyCards.MY_CARD.get(), WeaponModRegistry.rarityDefault());
```

Rules:

- `fixedLevels(maxLevel)`: `maxLevel` must be `1..30`; the explicit-EBC overload requires `ebc > 0`. When EBC is not explicit, the current rarity's default EBC is used (COMMON 10 / UNCOMMON 20 / RARE 30 / EPIC·RIFT 40).
- Cumulative cost to reach `target` is `EBC × (2^target − 1)`; upgrading from current level to target charges only the difference. Computation uses `long` and clamps to `Integer.MAX_VALUE`.
- `noLevels()`: effective level is always 0, even if NBT was edited manually. Because selling/dismantling currently targets upgradeable modifiers only, these cards cannot be upgraded or sold.
- Rules are registered per **host item**; variants of one item share the rule. Without explicit EBC, each variant still uses its own rarity's default EBC.
- Registering the same item again keeps the last rule. Only `WeaponModItem` instances are accepted.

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

## 5. Custom slots: datapack definitions and assignments

The slot system is fully datapack-driven. **There is no code registration API and no fallback to legacy code resolvers or a default slot.** Even the built-in `tcclib:normal` group (8 slots, 4 columns × 2 rows) is defined by the bundled `data/tcclib/weapon_mod_slots/normal.json`.

### 5.1 Slot definition

One JSON per group under `data/<namespace>/weapon_mod_slots/<path>.json`; the file path is the group id (for example `mycards:special`). Example `data/mycards/weapon_mod_slots/special.json`:

```json
{
  "count": 2,
  "columns": 2,
  "offsetX": 0,
  "offsetY": 44,
  "order": 200,
  "borderColor": "#FFB08D45",
  "fillColor": "#FFF1E9D6",
  "hoverBorderColor": "#FFB8860B",
  "hoverFillColor": "#FFEAE0C4",
  "texture": "mycards:textures/slot/special.png",
  "nameKey": "gui.mycards.slot.special",
  "descriptionKey": "gui.mycards.slot.special.desc"
}
```

| Field | Required | Meaning |
|---|---|---|
| `count` | yes | Number of slots, `1..64` |
| `columns` | no | Grid columns, default `1`, range `1..64` |
| `offsetX` / `offsetY` | no | Pixel offset from the normal grid's top-left, default `0` |
| `order` | no | Sort weight, default `1000`; lower first, ties broken lexicographically by id |
| `borderColor` / `fillColor` / `hoverBorderColor` / `hoverFillColor` | no | `#RRGGBB` or `#AARRGGBB`; built-in gold/ivory colors when omitted |
| `texture` | no | Full resource id for the inner slot texture, e.g. `mycards:textures/slot/special.png` |
| `nameKey` / `descriptionKey` | no | Translation keys for empty-slot hints and the modifier tooltip slot name; missing translations skip the line instead of showing a raw key |

Unknown fields are ignored; an invalid provided field rejects that group only. Slots persist as `group + index` in NBT; global ordinals are recomputed from the sorted definitions.

### 5.2 Assigning modifiers

Declare one or more defined groups in the variant JSON:

```json
"slotGroups": ["mycards:special"]
```

The value must be a **non-empty array of valid ids**. When omitted, that `WeaponModItem` has empty `allowedSlotGroups` and can enter no slot. Referencing a group that has not loaded also fails installation for that group. Ordinary cards use `["tcclib:normal"]`; TCC's `tcc:special` / `tcc:arcane` and every assignment live in its own datapacks.

### 5.3 Loading, sync and display

- The server loads definitions from datapacks and sends them to clients on login and `/reload`; client resource packs cannot read `data/` directly. Reopen an already-open modify screen after changing datapacks so the slot count is rebuilt.
- `WeaponModSlots.groups()` / `totalSlots()` / `ordinalOf(...)` all read the currently synced datapack registry; never hardcode group counts or global ordinals.
- `WeaponModSlotTooltip.lines(stack)` builds the localized "Slot: …" tooltip line from the variant assignment and loaded definitions, using each group's `nameKey`.
- The network protocol version is now `8`. Adding or changing slots requires only datapacks and no common/client registration code.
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
- Cards registered with `WeaponModRegistry.noLevels()` have max level 0 and do not enter the upgrade/dismantle/sell sets.

## 8. Troubleshooting

| Symptom | Check |
|---|---|
| Purple/black missing model | Model/texture paths, override predicate namespace, and client predicate registration inside `FMLClientSetupEvent#enqueueWork` |
| Cannot install into a slot | Must be created by `ItemVariantStacks.of/build` with `tcc_variant`; count must be 1; item must be a `WeaponModItem`; JSON namespace must equal item namespace; `restrictionFor` must accept the weapon type; confirm the variant JSON explicitly declares the right `slotGroups`, and the referenced slot JSON is loaded on the server and synced to the client |
| Variant/slot edits do nothing | Run `/reload` or re-enter the world and reopen the modify screen. Variant and slot definitions are synced by TCCLib; dedicated servers need the datapack and clients receive it from the server |
| Raw `item.xxx.yyy` name | Missing language key or language file not bundled in the jar |
| Wrong max level | Unregistered items follow rarity config; check duplicate `WeaponModRegistry` calls and make sure registration runs on both sides |
| Card cannot be sold | Selling only supports upgradeable modifiers or fusion vessels; check `noLevels()` and supported rarities |
| Need complete sample content | See TCC's `TccWeaponModItem`, `ArgonScope`, `WeaponModRestrictions`, `TccRivenItem`, plus `data/tcc/weapon_mods`, `data/tcc/weapon_mod_slots` and `data/tcc/riven_pools` |

## 9. Pre-release checklist

- [ ] Mod metadata requires `tcclib` and targets the 0.3.0 API
- [ ] Item extends `WeaponModItem` with `stacksTo(1)`
- [ ] Constructor variant ids, JSON file names and `ItemVariantStacks` ids match; namespace equals item namespace
- [ ] `data/<modid>/weapon_mods/*.json`, item/variant models, textures and en_us/zh_cn language keys are bundled
- [ ] Every weapon modifier JSON explicitly declares non-empty `slotGroups`; any custom groups are defined under `data/<modid>/weapon_mod_slots/*.json` and bundled in the jar
- [ ] Client registers the variant model predicate
- [ ] Every stack giver uses `ItemVariantStacks`
- [ ] Custom level rules call `WeaponModRegistry.register` on common client and server
- [ ] Slot tooltip lines use `WeaponModSlotTooltip.lines(stack)` when needed; no group count, ordinal or color is hardcoded
- [ ] Riven hosts/definitions/pools/priorities and `RivenContent` registrations are complete when shipping Rivens
- [ ] Tested on dedicated server and client: install, uninstall, and persistence after relog
