package com.xlxyvergil.tcclib.client;

import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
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
     * 把变体定义数据源挂到<b>客户端</b>的数据包重载上，让客户端直接读本模组 jar 内的
     * {@code data/<命名空间>/curio_variants/*.json}。
     *
     * <p><b>为什么必须这么做：</b>{@code AddReloadListenerEvent} 只在服务端触发，客户端此前
     * 唯一的定义来源是服务端下发的同步包。于是单人（集成服务器）或资源包还没到位的那一小段时间里，
     * 客户端变体表是空的：创造页的变体条目全部造不出来、物品渲染退化成宿主根模型
     * （{@code invalid_variant}）、tooltip 也读不到定义。客户端自己读 jar 之后，「有没有定义」不再
     * 取决于网络时序——和 TACZ 直接读自己 jar 里枪械数据的做法一致。</p>
     *
     * <p><b>变体定义不做服务端下发</b>：它是静态资源数据（模型谓词、译名、稀有度、槽位），
     * 不是玩家状态；两端各读自己那份，服务端改了数据包只需两端都换包，不需要同步通道。</p>
     *
     * <p>由主类在 {@code Dist.CLIENT} 分支里调用一次；{@link RegisterClientReloadListenersEvent}
     * 是 mod 总线事件，因此这里接收 mod 总线再挂监听。</p>
     *
     * @param modBus 模组事件总线；{@code null} 直接忽略
     */
    public static void registerClientReloadListeners(@Nullable IEventBus modBus) {
        if (modBus == null) {
            return;
        }
        modBus.addListener((RegisterClientReloadListenersEvent event) -> {
            for (VariantDatapackSource source : VariantDatapackSource.sources()) {
                event.registerReloadListener(source);
            }
        });
    }
}
