package com.xlxyvergil.tcclib;

import com.mojang.logging.LogUtils;
import com.xlxyvergil.tcclib.attribute.LibAttributes;
import com.xlxyvergil.tcclib.config.LibConfig;
import com.xlxyvergil.tcclib.event.HeavenFireBleedingHandler;
import com.xlxyvergil.tcclib.net.LibNet;
import com.xlxyvergil.tcclib.net.LibNetSync;
import com.xlxyvergil.tcclib.net.VariantSyncHandler;
import com.xlxyvergil.tcclib.registry.LibMobEffects;
import com.xlxyvergil.tcclib.util.LibEffectGuard;
import com.xlxyvergil.tcclib.util.TabFillingRegistry;
import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * tcclib 主类：只做基础设施装配，不放业务逻辑。
 * <p>下游模组（tcc / xlvergilbaubles）通过 {@link #MODID} 与 {@link #id(String)} 引用本库。</p>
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
        // 效果表层保护：登记本库命名空间，getActiveEffects*() 的受控视图只保护已登记的命名空间。
        // 下游模组（xlvergilbaubles 等）各自登记自己的命名空间，这里不代劳。
        LibEffectGuard.registerNamespace(Tcclib.MODID);
        // 移动状态效果：全部 tcclib: 效果 id 的唯一产出点
        LibMobEffects.register(modBus);

        // 本库的配置面：heaven_fire_bleeding.damagePerLevel + effect_value 段 15 个效果数值
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, LibConfig.COMMON_SPEC);

        // 配置同步通道：只有一条通道、一个包，不做 dispatch 抽象层。
        // 发的是 tcclib-common.toml 全文（不是挑出来的数值），客户端写盘后 acceptConfig，
        // 之后两端读同一份配置——效果数值与 tooltip 因此自动一致。
        LibNet.init();
        modBus.addListener(LibNetSync::onConfigReload);
        MinecraftForge.EVENT_BUS.addListener(LibNetSync::onPlayerLogin);

        // 变体定义同步（D6/D7）：登录与 /reload 时把服务端整张变体表（id → 原始 JSON）下发给玩家。
        // 客户端定义不再靠资源重载读取（客户端资源管理器读不到 data/），只走这条通道。
        MinecraftForge.EVENT_BUS.addListener(VariantSyncHandler::onDatapackSync);

        // 事件订阅集中点：效果类里不允许出现 EVENT_BUS.register(this)
        MinecraftForge.EVENT_BUS.register(HeavenFireBleedingHandler.class);

        // 变体定义加载：AddReloadListenerEvent 不在 mod 总线上（未实现 IModBusEvent），必须挂 game bus
        MinecraftForge.EVENT_BUS.addListener(
                (AddReloadListenerEvent event) -> VariantDatapackSource.onAddReloadListener(event));

        // 客户端钩子：登出清表。
        // 客户端不再把 VariantDatapackSource 挂到 RegisterClientReloadListenersEvent ——
        // 客户端资源管理器只暴露 assets/，读不到 data/<ns>/curio_variants/，注册只会得到空表，
        // 再把服务端刚下发的定义覆盖掉。客户端定义一律来自 VariantSyncS2CPacket。
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.xlxyvergil.tcclib.client.TcclibClient.registerClientHooks());

        // 创造页填充：BuildCreativeModeTabContentsEvent 在 mod 总线上触发（仅客户端）
        modBus.register(TabFillingRegistry.class);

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
