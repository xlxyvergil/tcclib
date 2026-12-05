package com.xlxyvergil.tcclib.client;

import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import javax.annotation.Nullable;

/**
 * 本库给内容模组准备的客户端初始化入口。
 *
 * <p><b>为什么由内容模组调用、库里不自己注册：</b>本库不认识任何具体物品，也没有「该给哪些物品挂变体谓词」
 * 的信息；一旦在库里硬编码，内容模组的 26 个 id 就得在库侧引用，违反拆分契约（§13.2）。</p>
 *
 * <p><b>在内容模组的客户端入口里一行接入：</b></p>
 * <pre>
 * public static void onClientSetup(FMLClientSetupEvent event) {
 *     TcclibClient.registerVariantModels(event, MyItems.SERIES_ITEM);
 * }
 * </pre>
 *
 * <p><b>事件总线：</b>{@link FMLClientSetupEvent} 继承 {@code ParallelDispatchEvent} →
 * {@code ModLifecycleEvent}，而 {@code ModLifecycleEvent} 实现了
 * {@code net.minecraftforge.fml.event.IModBusEvent}（javap 核实，见交付报告），
 * 因此内容模组用 {@code modBus.addListener(FMLClientSetupEvent.class, ...)} 或
 * {@code @Mod.EventBusSubscriber(bus = Bus.MOD, value = Dist.CLIENT)} 都能收到。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class TcclibClient {

    private TcclibClient() {
    }

    /**
     * 在客户端初始化事件里注册变体的模型谓词。
     *
     * <p>内部走 {@link FMLClientSetupEvent#enqueueWork(Runnable)}：{@code ItemProperties} 的注册必须
     * 在模型烘焙前、且不在并行阶段里直接改客户端静态表。</p>
     *
     * @param event 客户端初始化事件；{@code null} 直接忽略
     * @param items 需要挂变体谓词的物品（通常就是同一模组的系列物品）
     */
    public static void registerVariantModels(@Nullable FMLClientSetupEvent event, @Nullable Item... items) {
        if (event == null || items == null || items.length == 0) {
            return;
        }
        event.enqueueWork(() -> VariantModelProperties.registerAll(items));
    }

    /**
     * 客户端钩子：登出时清空变体定义表，避免把上一台服务器的变体定义带进下一局。
     *
     * <p><b>注意：</b>变体定义<b>不能</b>再挂到 {@code RegisterClientReloadListenersEvent}。
     * 客户端资源管理器只暴露 {@code assets/}，读不到 {@code data/<命名空间>/curio_variants/}，
     * 这样注册只会解析出空表，并在 F3+T / 资源包切换时把服务端刚下发的表覆盖掉。
     * 客户端的定义一律来自服务端同步（{@code VariantSyncS2CPacket}），这里只负责清理残留。</p>
     *
     * <p>由主类在 {@code Dist.CLIENT} 分支里调用一次；{@link ClientPlayerNetworkEvent.LoggingOut}
     * 在 Forge 总线上触发。</p>
     */
    public static void registerClientHooks() {
        MinecraftForge.EVENT_BUS.addListener(TcclibClient::onLoggingOut);
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        VariantDatapackSource.INSTANCE.clear();
    }
}
