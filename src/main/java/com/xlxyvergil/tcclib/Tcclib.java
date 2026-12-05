package com.xlxyvergil.tcclib;

import com.mojang.logging.LogUtils;
import com.xlxyvergil.tcclib.attribute.LibAttributes;
import com.xlxyvergil.tcclib.client.TcclibClient;
import com.xlxyvergil.tcclib.config.LibConfig;
import com.xlxyvergil.tcclib.event.HeavenFireBleedingHandler;
import com.xlxyvergil.tcclib.net.LibNet;
import com.xlxyvergil.tcclib.net.LibNetSync;
import com.xlxyvergil.tcclib.net.VariantSyncHandler;
import com.xlxyvergil.tcclib.registry.LibMobEffects;
import com.xlxyvergil.tcclib.registry.LibRarities;
import com.xlxyvergil.tcclib.util.LibEffectGuard;
import com.xlxyvergil.tcclib.util.TabFillingRegistry;
import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import org.slf4j.Logger;

/**
 * tcclib 主类：把库里所有注册表 / 网络 / 配置 / 数据重载入口装起来。
 *
 * <p><b>1.21.1 迁移要点</b>：
 * <ul>
 *   <li>构造器多注入一个 {@link ModContainer}：1.21.1 的配置注册在
 *       {@link ModContainer#registerConfig} 上，{@code ModLoadingContext.get().registerConfig} 已删除。</li>
 *   <li>旧版 Forge 的「按物理端分发」工具类已随 Forge 消失，改用
 *       {@link FMLEnvironment#dist} 判断；客户端类只在分支执行时才会被加载。</li>
 *   <li>网络包注册改成监听 mod 总线上的 {@code RegisterPayloadHandlersEvent}（见 {@link LibNet}）。</li>
 * </ul></p>
 */
@Mod(Tcclib.MODID)
public class Tcclib {

    public static final String MODID = "tcclib";

    public static final Logger LOGGER = LogUtils.getLogger();

    public Tcclib(IEventBus modEventBus, ModContainer modContainer) {
        // mod bus（IEventBus）：模组生命周期事件与 DeferredRegister 的注册挂载点。
        // game bus（NeoForge.EVENT_BUS）：游戏运行期事件；@SubscribeEvent 方法所在对象需先注册。
        LibAttributes.register(modEventBus);
        // 本库属性要注入所有实体类型，否则狼/僵尸/骷髅当攻击者时读属性会抛 Can't find attribute
        modEventBus.addListener(LibAttributes::injectIntoEntities);

        // 效果保护区：基于 namespace 判定哪些效果受本库托管
        LibEffectGuard.registerNamespace(MODID);

        LibMobEffects.register(modEventBus);

        // 配置：1.21.1 只能通过 ModContainer 注册，且 COMMON 必须早于任何读取点
        modContainer.registerConfig(ModConfig.Type.COMMON, LibConfig.COMMON_SPEC);

        // 网络：1.21.1 用 RegisterPayloadHandlersEvent（mod 总线）声明包与方向
        modEventBus.addListener(LibNet::register);
        // 配置重载（mod 总线事件）
        modEventBus.addListener(LibNetSync::onConfigReload);
        // 玩家登录（game 总线事件）
        NeoForge.EVENT_BUS.addListener(LibNetSync::onPlayerLogin);

        // 天火流血结算：订阅 MobEffectEvent.Expired
        NeoForge.EVENT_BUS.register(HeavenFireBleedingHandler.class);

        // 变体定义数据源：数据包重载时重建（服务端走 addListener；客户端不再注册监听器，
        // 改由服务端经网络下发，见 PLAN §4 N1/N6）
        NeoForge.EVENT_BUS.addListener(VariantDatapackSource::onAddReloadListener);
        // 数据包重载完成 / 玩家登录时，把服务端的变体定义表下发给客户端
        NeoForge.EVENT_BUS.addListener(VariantSyncHandler::onDatapackSync);

        // 创造页填充分配表（BuildCreativeModeTabContentsEvent 在 1.21.1 是 mod 总线事件）
        modEventBus.register(TabFillingRegistry.class);

        // 客户端专属入口：专用服务端上这个分支不会执行，TcclibClient 因此不会被加载
        if (FMLEnvironment.dist.isClient()) {
            // 1.21.1：客户端不再注册 RegisterClientReloadListenersEvent（客户端读不到服务端数据包，
            // 注册只会把变体表覆盖成空表）。改为挂"退出登录时清表"钩子，数据由网络同步填充。
            TcclibClient.registerClientHooks();
        }

        // 稀有度：本类初始化会强制触发 Rarity 枚举扩展取值并登记默认行文本，
        // 放在构造器里做，保证下游（tcc / xlvergilbaubles）注册物品时取到的不是 null。
        LibRarities.init();
    }

    /** 本库资源路径的统一入口，与 1.20.1 语义一致（{@code tcclib:} + path）。 */
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        LOGGER.info("{} server starting", MODID);
    }
}
