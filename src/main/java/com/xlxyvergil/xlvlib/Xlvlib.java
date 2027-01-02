package com.xlxyvergil.xlvlib;

import com.mojang.logging.LogUtils;
import com.xlxyvergil.xlvlib.attribute.LibAttributes;
import com.xlxyvergil.xlvlib.client.LibCreativeTab;
import com.xlxyvergil.xlvlib.client.LibCreativeTabs;
import com.xlxyvergil.xlvlib.client.fx.FxClientLifecycle;
import com.xlxyvergil.xlvlib.combo.ComboStorage;
import com.xlxyvergil.xlvlib.combat.CombatEvents;
import com.xlxyvergil.xlvlib.config.LibConfig;
import com.xlxyvergil.xlvlib.modding.ModdingInstallValidator;
import com.xlxyvergil.xlvlib.modding.ModdingMetadataResolver;
import com.xlxyvergil.xlvlib.modding.net.ModdingNet;
import com.xlxyvergil.xlvlib.net.HeadshotRuleSyncHandler;
import com.xlxyvergil.xlvlib.net.LibNet;
import com.xlxyvergil.xlvlib.net.LibNetSync;
import com.xlxyvergil.xlvlib.net.VariantSyncHandler;
import com.xlxyvergil.xlvlib.registry.LibContent;
import com.xlxyvergil.xlvlib.registry.LibMobEffects;
import com.xlxyvergil.xlvlib.registry.LibRarities;
import com.xlxyvergil.xlvlib.riven.RivenPoolManager;
import com.xlxyvergil.xlvlib.riven.RivenContent;
import com.xlxyvergil.xlvlib.riven.RivenTypeManager;
import com.xlxyvergil.xlvlib.riftsilver.RiftSilverEntries;
import com.xlxyvergil.xlvlib.shield.ShieldApi;
import com.xlxyvergil.xlvlib.shield.ShieldEngine;
import com.xlxyvergil.xlvlib.shield.ShieldEvents;
import com.xlxyvergil.xlvlib.shield.ShieldNet;
import com.xlxyvergil.xlvlib.util.LibEffectGuard;
import com.xlxyvergil.xlvlib.util.TabFillingRegistry;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.xlvlib.weapon.EquipmentRefreshHandler;
import com.xlxyvergil.xlvlib.weapon.OwnerEffectHandler;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModInstallRules;
import com.xlxyvergil.xlvlib.weapon.WeaponModAttributeHandler;
import com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions;
import com.xlxyvergil.xlvlib.weapon.WeaponModEffectHandler;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlotDefaults;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlots;
import com.xlxyvergil.xlvlib.weapon.WeaponTypes;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import org.slf4j.Logger;

/**
 * xlvlib 主类：只做基础设施装配，不放业务逻辑（0.3.0，XLVLib 公共引擎）。
 * <p>下游模组通过 {@link #MODID} 与 {@link #id(String)} 引用本库。</p>
 *
 * <p>装配清单：属性注册、移动状态效果注册、通用物品变体定义数据包加载、创造页填充、配置规格、
 * 公共内容注册（{@link LibContent}：融合容器 / 未识别裂罅 / 通用裂罅宿主 / 两个工作台 / 菜单 /
 * 配方类型与序列化器 / set_fusion_count 战利品函数）、武器改装引擎（属性输出、特效分派、主手刷新）、
 * 裂罅词条池数据包、以及<b>唯一</b>的事件监听注册点。</p>
 *
 * <p><b>1.21.1 迁移要点</b>：构造器注入 {@link IEventBus} 与 {@link ModContainer}
 * （配置注册在 {@code ModContainer#registerConfig}）；网络包注册改成监听 mod 总线上的
 * {@code RegisterPayloadHandlersEvent}（见 {@link LibNet}）；客户端专属入口如存在只在
 * {@code FMLEnvironment.dist.isClient()} 分支触达。</p>
 */
@Mod(Xlvlib.MODID)
public class Xlvlib {

    public static final String MODID = "xlvlib";

    public static final Logger LOGGER = LogUtils.getLogger();

    public Xlvlib(IEventBus modEventBus, ModContainer modContainer) {
        // mod bus（IEventBus）：模组生命周期事件与 DeferredRegister 的注册挂载点。
        // game bus（NeoForge.EVENT_BUS）：游戏运行期事件；@SubscribeEvent 方法所在对象需先注册。
        LibAttributes.register(modEventBus);
        ComboStorage.register(modEventBus);
        // 本库属性要注入所有实体类型，否则狼/僵尸/骷髅当攻击者时读属性会抛 Can't find attribute
        modEventBus.addListener(LibAttributes::injectIntoEntities);

        // 改装件变体定义数据源 data/<ns>/weapon_mods/*.json（通用，跨所有命名空间扫描）
        WeaponModDefinitions.init();
        // 槽组改为 common 代码注册：XLVLib 内置普通/特殊/赋能三组固定 8/1/1（不再从数据包读取）。
        // 第三方模组（如 XLVB）在自己的 common 构造期注册自有槽组；所有模组构造完成后冻结注册表。
        WeaponModSlotDefaults.registerBuiltins();
        modEventBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(WeaponModSlots::freeze));
        modEventBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(WeaponTypes::freeze));

        // 0.3.0 公共内容：融合容器 / 未识别裂罅 / 通用裂罅宿主 / 两个工作台方块、方块实体、菜单、
        // 配方类型与序列化器、set_fusion_count 战利品函数。全部注册在 xlvlib: 命名空间。
        LibContent.register(modEventBus);
        // 库自有应计费卡（xlvlib:riven 等）必须携带 xlvlib_modding 元数据，漏字段 fail-closed 而非静默免费
        ModdingMetadataResolver.requireMetadataFor(MODID);
// 通用卡槽框架：默认容量校验器（30/60、极性匹配、空槽 Forma）+ 卡槽网络 xlvlib:modding（协议 "2"，带页面上下文）。
        // 内容模组通过 ModdingRules / ModdingMetadataResolver 声明自己的元数据命名空间与实例极性钩子。
        WeaponModInstallRules.register(ModdingInstallValidator.PRIORITY, ModdingInstallValidator::canInstall);
        // 库提供基础未揭秘裂罅（优先级 0）；扩展可注册自己的自定义未揭秘卡，工作台接受所有已登记版本
        RivenContent.registerUnidentified(Xlvlib.id("riven_unidentified"), 0, LibContent.RIVEN_UNIDENTIFIED);

        // 武器改装引擎：属性输出、特效分派、主手切换刷新 TACZ 缓存（game bus）
        NeoForge.EVENT_BUS.register(WeaponModAttributeHandler.class);
        // 通用持有者效果分派（onHurt / onLivingDeath）：不依赖任何枪械模组，始终注册。
        NeoForge.EVENT_BUS.register(OwnerEffectHandler.class);
        NeoForge.EVENT_BUS.register(CombatEvents.class);
        ShieldApi.installBackend(ShieldEngine.INSTANCE);
        ShieldApi.addListener(ShieldNet::changed);
        NeoForge.EVENT_BUS.register(ShieldEvents.class);
        // TaCZ 可选接入：仅在检测到 tacz 时注册枪械事件分派与主手缓存刷新，未安装时核心卡槽/属性和谐运行。
        if (ModList.get().isLoaded("tacz")) {
            NeoForge.EVENT_BUS.register(WeaponModEffectHandler.class);
            NeoForge.EVENT_BUS.register(EquipmentRefreshHandler.class);
        }
        // 裂罅词条池数据包（data/<ns>/riven_pools/*.json，跨所有命名空间）
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(RivenPoolManager.INSTANCE));
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(RiftSilverEntries.INSTANCE));

        // 效果表层保护：登记本库命名空间，getActiveEffects*() 的受控视图只保护已登记的命名空间。
        LibEffectGuard.registerNamespace(MODID);

        // 移动状态效果：全部 xlvlib: 效果 id 的唯一产出点
        LibMobEffects.register(modEventBus);

        // 配置：1.21.1 只能通过 ModContainer 注册，且 COMMON 必须早于任何读取点
        modContainer.registerConfig(ModConfig.Type.COMMON, LibConfig.COMMON_SPEC);

        // 网络：1.21.1 用 RegisterPayloadHandlersEvent（mod 总线）声明包与方向
        modEventBus.addListener(LibNet::register);
        // 通用卡槽网络载荷：催化 / 设置极性（C2S）与终态结果（S2C）
        modEventBus.addListener(ModdingNet::register);
        // 配置重载（mod 总线事件）
        modEventBus.addListener(LibNetSync::onConfigReload);
        // 玩家登录（game 总线事件）
        NeoForge.EVENT_BUS.addListener(LibNetSync::onPlayerLogin);

        // 通用普通物品变体定义数据包加载：AddReloadListenerEvent 必须挂 game bus
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(WeaponTypes.INSTANCE));
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(RivenTypeManager.INSTANCE));
        NeoForge.EVENT_BUS.addListener(ItemVariantDatapackSource::onAddReloadListener);
        // 槽组不再有数据包重载监听器：旧 data/<ns>/weapon_mod_slots/*.json 不会被读取，/reload 不改变槽组注册表。
        // 数据包重载完成 / 玩家登录时，把服务端的变体定义表下发给客户端
        NeoForge.EVENT_BUS.addListener(VariantSyncHandler::onDatapackSync);
        // 同一时机把服务端生效的爆头/弱点规则表发给玩家，仅用于客户端 F3+B 调试叠加层。
        NeoForge.EVENT_BUS.addListener(HeadshotRuleSyncHandler::onDatapackSync);

        // 创造页填充分配表（BuildCreativeModeTabContentsEvent 在 1.21.1 是 mod 总线事件）
        modEventBus.register(TabFillingRegistry.class);
        // 创造页统一登记：页的注册、页内排序、页间相邻链全部由 Lib 运行期生成。
        // 下游模组在各自构造期调用 LibCreativeTabs.register(...) 即可。
        modEventBus.register(LibCreativeTabs.class);
        LibCreativeTab.register();

        // 稀有度：本类初始化会强制触发 Rarity 枚举扩展取值并登记默认行文本，
        // 放在构造器里做，保证下游注册物品时取到的不是 null。
        LibRarities.init();

        // 客户端 FX 生命周期接线（仅客户端）：资源重载、退出与断开世界时清理共享 FX 运行时。
        // 专用服不进入该分支，FMLEnvironment 判断在构造器内求值，客户端类不会被专用服加载。
        if (FMLEnvironment.dist == Dist.CLIENT) {
            FxClientLifecycle.install(modEventBus);
        }

        LOGGER.info("xlvlib: 基础设施已装载");
    }

    /** 本库资源路径的统一入口，与 1.20.1 语义一致（{@code xlvlib:} + path）。 */
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        LOGGER.info("{} server starting", MODID);
    }
}
