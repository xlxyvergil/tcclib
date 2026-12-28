package com.xlxyvergil.tcclib;

import com.mojang.logging.LogUtils;
import com.xlxyvergil.tcclib.attribute.LibAttributes;
import com.xlxyvergil.tcclib.config.LibConfig;
import com.xlxyvergil.tcclib.event.HeavenFireBleedingHandler;
import com.xlxyvergil.tcclib.modding.ModdingInstallValidator;
import com.xlxyvergil.tcclib.modding.net.ModdingNet;
import com.xlxyvergil.tcclib.net.LibNet;
import com.xlxyvergil.tcclib.net.LibNetSync;
import com.xlxyvergil.tcclib.net.VariantSyncHandler;
import com.xlxyvergil.tcclib.registry.LibMobEffects;
import com.xlxyvergil.tcclib.util.LibEffectGuard;
import com.xlxyvergil.tcclib.util.TabFillingRegistry;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.tcclib.registry.LibContent;
import com.xlxyvergil.tcclib.riven.RivenPoolManager;
import com.xlxyvergil.tcclib.riven.RivenContent;
import com.xlxyvergil.tcclib.weapon.EquipmentRefreshHandler;
import com.xlxyvergil.tcclib.weapon.OwnerEffectHandler;
import com.xlxyvergil.tcclib.weapon.api.WeaponModInstallRules;
import com.xlxyvergil.tcclib.weapon.WeaponModAttributeHandler;
import com.xlxyvergil.tcclib.weapon.WeaponModDefinitions;
import com.xlxyvergil.tcclib.weapon.WeaponModEffectHandler;
import com.xlxyvergil.tcclib.weapon.WeaponModSlotDefaults;
import com.xlxyvergil.tcclib.weapon.WeaponModSlots;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * tcclib 主类：只做基础设施装配，不放业务逻辑。
 * <p>下游模组通过 {@link #MODID} 与 {@link #id(String)} 引用本库。</p>
 *
 * <p>装配清单：属性注册、移动状态效果注册、变体定义数据包加载、创造页填充、配置规格、
 * 以及<b>唯一</b>的事件监听注册点。
 * 效果实例自身绝不订阅事件总线 —— 需要事件逻辑的一律走 {@code com.xlxyvergil.tcclib.event}
 * 下的独立监听类，在这里统一注册。</p>
 */
@Mod(Tcclib.MODID)
public class Tcclib {

    public static final String MODID = "tcclib";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Tcclib(FMLJavaModLoadingContext context) {
        IEventBus modBus = context.getModEventBus();

        // 属性（LibAttributes 内部已有自己的注册逻辑）
        LibAttributes.register(modBus);
        // 属性注入所有实体类型：不用 @Mod.EventBusSubscriber（注解写错 modid 时 Forge 静默跳过注册），显式 addListener
        modBus.addListener(LibAttributes::injectIntoEntities);
        // 改装件变体定义数据源 data/<ns>/weapon_mods/*.json（通用，跨所有命名空间扫描）
        WeaponModDefinitions.init();
        // 槽组改为 common 代码注册：TCCLib 内置普通/特殊/赋能三组固定 8/1/1（不再从数据包读取）。
        // 第三方模组（如 XLVB）在自己的 common 构造期注册自有槽组；所有模组构造完成后冻结注册表。
        WeaponModSlotDefaults.registerBuiltins();
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(WeaponModSlots::freeze));

        // 0.3.0 公共内容：融合容器 / 未识别裂罅 / 通用裂罅宿主 / 两个工作台方块、方块实体、菜单、
        // 配方类型与序列化器、set_fusion_count 战利品函数。全部注册在 tcclib: 命名空间。
        LibContent.register(modBus);
        // 库自有应计费卡（tcclib:riven_general 等）必须携带 tcclib_modding 元数据，漏字段 fail-closed 而非静默免费
        com.xlxyvergil.tcclib.modding.ModdingMetadataResolver.requireMetadataFor(MODID);
        // 通用卡槽框架：默认容量校验器（30/60、极性匹配、空槽 Forma）+ 卡槽网络 tcclib:modding（协议 "1"）。
        // 内容模组通过 ModdingRules / ModdingMetadataResolver 声明自己的元数据命名空间与实例极性钩子。
        WeaponModInstallRules.register(ModdingInstallValidator.PRIORITY, ModdingInstallValidator::canInstall);
        // 库提供基础未揭秘裂罅（优先级 0）；扩展可注册自己的自定义未揭秘卡，工作台接受所有已登记版本
        RivenContent.registerUnidentified(Tcclib.id("riven_unidentified"), 0, LibContent.RIVEN_UNIDENTIFIED);

        // 武器改装引擎：属性输出、特效分派、主手切换刷新 TACZ 缓存
        MinecraftForge.EVENT_BUS.register(WeaponModAttributeHandler.class);
        // 通用持有者效果分派（onHurt / onLivingDeath）：不依赖任何枪械模组，始终注册。
        MinecraftForge.EVENT_BUS.register(OwnerEffectHandler.class);
        MinecraftForge.EVENT_BUS.register(com.xlxyvergil.tcclib.combat.CombatEvents.class);
        // TaCZ 可选接入：仅在检测到 tacz 时注册枪械事件分派与主手缓存刷新，未安装时核心卡槽/属性和谐运行。
        if (net.minecraftforge.fml.ModList.get().isLoaded("tacz")) {
            MinecraftForge.EVENT_BUS.register(WeaponModEffectHandler.class);
            MinecraftForge.EVENT_BUS.register(EquipmentRefreshHandler.class);
        }
        // 裂罅词条池数据包（data/<ns>/riven_pools/*.json，跨所有命名空间）
        MinecraftForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(RivenPoolManager.INSTANCE));
        MinecraftForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(com.xlxyvergil.tcclib.riftsilver.RiftSilverEntries.INSTANCE));

        // 效果表层保护：登记本库命名空间，getActiveEffects*() 的受控视图只保护已登记的命名空间。
        // 下游模组各自登记自己的命名空间，这里不代劳。
        LibEffectGuard.registerNamespace(Tcclib.MODID);
        // 移动状态效果：全部 tcclib: 效果 id 的唯一产出点
        LibMobEffects.register(modBus);

        // 本库的配置面：heaven_fire_bleeding.damagePerLevel + effect_value 段 15 个效果数值
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, LibConfig.COMMON_SPEC);

        // 配置同步通道：只有一条通道、一个包，不做 dispatch 抽象层。
        // 发的是 tcclib-common.toml 全文（不是挑出来的数值），客户端写盘后 acceptConfig，
        // 之后两端读同一份配置——效果数值与 tooltip 因此自动一致。
        LibNet.init();
        // 通用卡槽网络通道 tcclib:modding（幂等）
        ModdingNet.init();
        modBus.addListener(LibNetSync::onConfigReload);
        MinecraftForge.EVENT_BUS.addListener(LibNetSync::onPlayerLogin);

        // 变体定义同步（D6/D7）：登录与 /reload 时把服务端整张变体表（id → 原始 JSON）下发给玩家。
        // 客户端定义不再靠资源重载读取（客户端资源管理器读不到 data/），只走这条通道。
        MinecraftForge.EVENT_BUS.addListener(VariantSyncHandler::onDatapackSync);

        // 事件订阅集中点：效果类里不允许出现 EVENT_BUS.register(this)
        MinecraftForge.EVENT_BUS.register(HeavenFireBleedingHandler.class);

        // 通用普通物品变体定义数据包加载：AddReloadListenerEvent 必须挂 game bus
        MinecraftForge.EVENT_BUS.addListener(ItemVariantDatapackSource::onAddReloadListener);
        // 槽组不再有数据包重载监听器：旧 data/<ns>/weapon_mod_slots/*.json 不会被读取，/reload 不改变槽组注册表。

        // 创造页填充：BuildCreativeModeTabContentsEvent 在 mod 总线上触发（仅客户端）
        modBus.register(TabFillingRegistry.class);

        // 客户端 FX 生命周期接线（仅客户端）：资源重载、退出与断开世界时清理共享 FX 运行时。
        // 专用服不进入该分支，FMLEnvironment 判断在构造器内求值，客户端类不会被专用服加载。
        if (net.minecraftforge.fml.loading.FMLEnvironment.dist == net.minecraftforge.api.distmarker.Dist.CLIENT) {
            com.xlxyvergil.tcclib.client.fx.FxClientLifecycle.install(modBus);
        }

        LOGGER.info("tcclib: 基础设施已装载");
    }

    /**
     * tcclib 命名空间 id。模组内所有注册名都必须从这里产出，不要手写命名空间字符串。
     *
     * @param path 不含命名空间的路径（蛇形）
     */
    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
}
