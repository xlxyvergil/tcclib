package com.xlxyvergil.xlvlib.client.debug;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.bow.HeadshotRules;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 客户端调试用爆头规则快照的生命周期钩子（仅物理客户端加载）。
 *
 * <p>服务端同步下发的生效规则表快照只属于当前这一场服务器会话：客户端断开世界或退出服务器时，
 * {@link ClientPlayerNetworkEvent.LoggingOut} 在本类里调用 {@link HeadshotRules#clearSyncedRules()}
 * 清除快照，使下一次进入服务器时不会沿用旧快照；在新的服务端快照到达之前，F3+B 调试叠加层回退到
 * 客户端本地规则表。清除的只是调试快照，服务端判定始终使用服务端本地规则表，不受这里影响。</p>
 *
 * <p>本类只在物理客户端注册（{@code value = Dist.CLIENT}），公共类不引用本类或任何客户端事件。</p>
 */
@Mod.EventBusSubscriber(modid = Xlvlib.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class HeadshotRuleClientState {

    private HeadshotRuleClientState() {
    }

    /** 退出世界或断开服务器时丢弃同步来的调试快照。 */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        HeadshotRules.clearSyncedRules();
        com.xlxyvergil.xlvlib.net.VariantSyncHandler.clearClientSession();
    }
}
