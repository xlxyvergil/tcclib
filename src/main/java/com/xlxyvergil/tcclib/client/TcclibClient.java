package com.xlxyvergil.tcclib.client;

import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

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
 * {@code net.neoforged.fml.event.IModBusEvent}（javap 核实，见交付报告），
 * 因此内容模组用 {@code modBus.addListener(FMLClientSetupEvent.class, ...)} 或
 * {@code @EventBusSubscriber(bus = Bus.MOD, value = Dist.CLIENT)} 都能收到。</p>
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
     * 客户端钩子：注册"连接远程服务器时清空变体表"的监听。
     *
     * <p><b>1.21.1 起不再把 {@link VariantDatapackSource} 挂到客户端数据包重载
     * （{@code RegisterClientReloadListenersEvent}）上</b>：客户端的
     * {@code SimpleJsonResourceReloadListener} 只能读到原版资源栈 + 客户端资源包，
     * 读不到服务端数据包里的 {@code curio_variants}；一旦挂上去，任何一次资源重载都会把
     * 网络同步来的非空表覆盖成空表（创造页变体条目消失、渲染退回 {@code invalid_variant}、
     * tooltip 读不到定义）。数据现在只由服务端经
     * {@code SyncVariantDefinitionsS2CPacket} 下发。</p>
     *
     * <p><b>为什么清表放在「登录」而不是「登出」：</b>单机的定义由集成服在数据包装载后下发，
     * 清空动作只该发生在换服的时候；放在登出时，清表与建图过程中的装载没有先后保证
     * （1.20.1 线实测出现「已装载 74 条」后 0.36 秒被清空，集成服加入时读到空表并跳过同步）。
     * 因此这里只在<b>连远程服务器</b>的那一刻清残留，单机/局域网主机不动。</p>
     *
     * <p>由主类在 {@code Dist.CLIENT} 分支里调用一次（专用服不会加载本类）。</p>
     */
    public static void registerClientHooks() {
        NeoForge.EVENT_BUS.addListener(TcclibClient::onLoggingIn);
    }

    private static void onLoggingIn(final ClientPlayerNetworkEvent.LoggingIn event) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getSingleplayerServer() != null) {
            // 单机 / 局域网主机：定义来自集成服下发，清空只会让后续逻辑读到空表
            return;
        }
        VariantDatapackSource.INSTANCE.clear();
    }
}
