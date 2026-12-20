package com.xlxyvergil.tcclib.workbench.net;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * 把 {@link WorkbenchNet} 的通道注册挂到 mod 总线上。
 *
 * <p>独立成一个监听器而不是塞进 {@code Tcc} 构造器：入口文件由其它切片维护，
 * 网络切片只在自己的目录里接线，避免改动冲突。</p>
 *
 * <p>{@code FMLCommonSetupEvent} 在物理客户端与专用服务器上都会触发，
 * 且远早于任何玩家连入，所以两侧的 channel 一定在发包之前就绪。</p>
 */
@Mod.EventBusSubscriber(modid = Tcclib.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class NetworkSetup {

    private NetworkSetup() {
    }

    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(WorkbenchNet::init);
    }
}
