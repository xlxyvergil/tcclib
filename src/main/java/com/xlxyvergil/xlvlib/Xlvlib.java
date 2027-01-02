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
import com.xlxyvergil.xlvlib.registry.LibMobEffects;
import com.xlxyvergil.xlvlib.util.LibEffectGuard;
import com.xlxyvergil.xlvlib.util.TabFillingRegistry;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.xlvlib.registry.LibContent;
import com.xlxyvergil.xlvlib.riven.RivenPoolManager;
import com.xlxyvergil.xlvlib.riven.RivenContent;
import com.xlxyvergil.xlvlib.riven.RivenTypeManager;
import com.xlxyvergil.xlvlib.riftsilver.RiftSilverEntries;
import com.xlxyvergil.xlvlib.sets.integration.CuriosSetProvider;
import com.xlxyvergil.xlvlib.shield.ShieldApi;
import com.xlxyvergil.xlvlib.shield.ShieldEngine;
import com.xlxyvergil.xlvlib.shield.ShieldEvents;
import com.xlxyvergil.xlvlib.shield.ShieldNet;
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
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

/**
 * xlvlib 主类：只做基础设施装配，不放业务逻辑。
 * <p>下游模组通过 {@link #MODID} 与 {@link #id(String)} 引用本库。</p>
 *
 * <p>装配清单：属性注册、移动状态效果注册、变体定义数据包加载、创造页填充、配置规格、
 * 以及<b>唯一</b>的事件监听注册点。
 * 效果实例自身绝不订阅事件总线 —— 需要事件逻辑的一律走 {@code com.xlxyvergil.xlvlib.event}
 * 下的独立监听类，在这里统一注册。</p>
 */
@Mod(Xlvlib.MODID)
public class Xlvlib {

    public static final String MODID = "xlvlib";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Xlvlib(FMLJavaModLoadingContext context) {
        IEventBus modBus = context.getModEventBus();

        // 属性（LibAttributes 内部已有自己的注册逻辑）
        LibAttributes.register(modBus);
        modBus.addListener(ComboStorage::register);
        MinecraftForge.EVENT_BUS.addGenericListener(Entity.class,
                ComboStorage::attach);
        // 属性注入所有实体类型：不用 @Mod.EventBusSubscriber（注解写错 modid 时 Forge 静默跳过注册），显式 addListener
        modBus.addListener(LibAttributes::injectIntoEntities);
        // 改装件变体定义数据源 data/<ns>/weapon_mods/*.json（通用，跨所有命名空间扫描）
        WeaponModDefinitions.init();
        // 槽组改为 common 代码注册：XLVLib 内置普通/特殊/赋能三组固定 8/1/1（不再从数据包读取）。
        // 第三方模组（如 XLVB）在自己的 common 构造期注册自有槽组；所有模组构造完成后冻结注册表。
        WeaponModSlotDefaults.registerBuiltins();
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(WeaponModSlots::freeze));
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(WeaponTypes::freeze));

        // 0.3.0 公共内容：融合容器 / 未识别裂罅 / 通用裂罅宿主 / 两个工作台方块、方块实体、菜单、
        // 配方类型与序列化器、set_fusion_count 战利品函数。全部注册在 xlvlib: 命名空间。
        LibContent.register(modBus);
        // 库自有应计费卡（xlvlib:riven 等）必须携带 xlvlib_modding 元数据，漏字段 fail-closed 而非静默免费
        ModdingMetadataResolver.requireMetadataFor(MODID);
        // 通用卡槽框架：默认容量校验器（30/60、极性匹配、空槽 Forma）+ 卡槽网络 xlvlib:modding（协议 "1"）。
        // 内容模组通过 ModdingRules / ModdingMetadataResolver 声明自己的元数据命名空间与实例极性钩子。
        WeaponModInstallRules.register(ModdingInstallValidator.PRIORITY, ModdingInstallValidator::canInstall);
        // 库提供基础未揭秘裂罅（优先级 0）；扩展可注册自己的自定义未揭秘卡，工作台接受所有已登记版本
        RivenContent.registerUnidentified(Xlvlib.id("riven_unidentified"), 0, LibContent.RIVEN_UNIDENTIFIED);

        // 武器改装引擎：属性输出、特效分派、主手切换刷新 TACZ 缓存
        MinecraftForge.EVENT_BUS.register(WeaponModAttributeHandler.class);
        // 通用持有者效果分派（onHurt / onLivingDeath）：不依赖任何枪械模组，始终注册。
        MinecraftForge.EVENT_BUS.register(OwnerEffectHandler.class);
        MinecraftForge.EVENT_BUS.register(CombatEvents.class);
        ShieldApi.installBackend(ShieldEngine.INSTANCE);
        ShieldApi.addListener(ShieldNet::changed);
        MinecraftForge.EVENT_BUS.register(ShieldEvents.class);
        // TaCZ 可选接入：仅在检测到 tacz 时注册枪械事件分派与主手缓存刷新，未安装时核心卡槽/属性和谐运行。
        if (ModList.get().isLoaded("tacz")) {
            MinecraftForge.EVENT_BUS.register(WeaponModEffectHandler.class);
            MinecraftForge.EVENT_BUS.register(EquipmentRefreshHandler.class);
        }
        // Curios 套装槽位提供器：仅 Curios 存在时注册（curios:<slot>），其余模组的自定义槽位由桥接附属自己注册 SlotProvider。
        if (ModList.get().isLoaded("curios")) {
            try {
                CuriosSetProvider.register();
            } catch (LinkageError | RuntimeException error) {
                LOGGER.warn("xlvlib: Curios 套装槽位提供器注册失败", error);
            }
        }
        // 裂罅词条池数据包（data/<ns>/riven_pools/*.json，跨所有命名空间）
        MinecraftForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(RivenPoolManager.INSTANCE));
        MinecraftForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(RiftSilverEntries.INSTANCE));

        // 效果表层保护：登记本库命名空间，getActiveEffects*() 的受控视图只保护已登记的命名空间。
        // 下游模组各自登记自己的命名空间，这里不代劳。
        LibEffectGuard.registerNamespace(Xlvlib.MODID);
        // 移动状态效果：全部 xlvlib: 效果 id 的唯一产出点
        LibMobEffects.register(modBus);

        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, LibConfig.COMMON_SPEC);

        // 配置同步通道：只有一条通道、一个包，不做 dispatch 抽象层。
        // 发的是 xlvlib-common.toml 全文（不是挑出来的数值），客户端写盘后 acceptConfig，
        LibNet.init();
        // 通用卡槽网络通道 xlvlib:modding（幂等）
        ModdingNet.init();
        modBus.addListener(LibNetSync::onConfigReload);
        MinecraftForge.EVENT_BUS.addListener(LibNetSync::onPlayerLogin);

        // 变体定义同步（D6/D7）：登录与 /reload 时把服务端整张变体表（id → 原始 JSON）下发给玩家。
        // 客户端定义不再靠资源重载读取（客户端资源管理器读不到 data/），只走这条通道。
        MinecraftForge.EVENT_BUS.addListener(VariantSyncHandler::onDatapackSync);
        // 爆头/弱点规则表同步：同一时机把服务端生效规则表发给玩家，仅用于客户端 F3+B 调试叠加层。
        MinecraftForge.EVENT_BUS.addListener(HeadshotRuleSyncHandler::onDatapackSync);

        // 通用普通物品变体定义数据包加载：AddReloadListenerEvent 必须挂 game bus
        MinecraftForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(WeaponTypes.INSTANCE));
        MinecraftForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(RivenTypeManager.INSTANCE));
        MinecraftForge.EVENT_BUS.addListener(ItemVariantDatapackSource::onAddReloadListener);
        // 槽组不再有数据包重载监听器：旧 data/<ns>/weapon_mod_slots/*.json 不会被读取，/reload 不改变槽组注册表。

        // 创造页填充：BuildCreativeModeTabContentsEvent 在 mod 总线上触发（仅客户端）
        modBus.register(TabFillingRegistry.class);
        // 创造页统一登记：页的注册、页内排序、页间相邻链全部由 Lib 运行期生成。
        // 下游模组在各自构造期调用 LibCreativeTabs.register(...) 即可。
        modBus.register(LibCreativeTabs.class);
        LibCreativeTab.register();

        // 客户端 FX 生命周期接线（仅客户端）：资源重载、退出与断开世界时清理共享 FX 运行时。
        // 专用服不进入该分支，FMLEnvironment 判断在构造器内求值，客户端类不会被专用服加载。
        if (FMLEnvironment.dist == Dist.CLIENT) {
            FxClientLifecycle.install(modBus);
        }

        LOGGER.info("xlvlib: 基础设施已装载");
    }

    /**
     * xlvlib 命名空间 id。模组内所有注册名都必须从这里产出，不要手写命名空间字符串。
     *
     * @param path 不含命名空间的路径（蛇形）
     */
    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
}
