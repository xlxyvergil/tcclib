package com.xlxyvergil.tcclib.net;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

import java.util.Map;

/**
 * 1.21.1 变体定义的服务端 → 客户端同步（PLAN §4 N6 / §5）。
 *
 * <p>挂在 <b>game bus</b> 上（由 {@code Tcclib} 构造器显式
 * {@code NeoForge.EVENT_BUS.addListener(VariantSyncHandler::onDatapackSync)} 注册）。
 * {@link OnDatapackSyncEvent} 在数据包重载完成、以及玩家登录时触发，正好覆盖
 * "reload 后要把新表推给在线玩家"与"新玩家进来要拿到当前表"两种时机。</p>
 *
 * <p><b>空表绝不发送</b>：表为空时不发包，客户端保留原有数据（配合
 * {@code VariantDatapackSource#applySnapshot} 的空表保护，两侧都不会互相清表）。</p>
 */
public final class VariantSyncHandler {

    private VariantSyncHandler() {
    }

    @SubscribeEvent
    public static void onDatapackSync(final OnDatapackSyncEvent event) {
        final Map<ResourceLocation, String> rawById = VariantDatapackSource.allRawJson();
        if (rawById.isEmpty()) {
            Tcclib.LOGGER.warn("tcclib: 变体表为空，跳过变体同步");
            return;
        }
        if (rawById.size() > SyncVariantDefinitionsS2CPacket.MAX_ENTRIES) {
            Tcclib.LOGGER.warn("tcclib: 变体表条目过多（{} > {}），跳过变体同步",
                    rawById.size(), SyncVariantDefinitionsS2CPacket.MAX_ENTRIES);
            return;
        }
        final SyncVariantDefinitionsS2CPacket packet = new SyncVariantDefinitionsS2CPacket(rawById);
        final ServerPlayer player = event.getPlayer();
        if (player != null) {
            // 登录时的单发路径：只发给刚进来的玩家
            LibNet.sendToPlayer(player, packet);
            Tcclib.LOGGER.debug("tcclib: 已向 {} 同步变体定义 {} 条", player.getName().getString(), rawById.size());
            return;
        }
        // 数据包重载路径：广播给所有在线玩家
        int sent = 0;
        for (ServerPlayer online : event.getPlayerList().getPlayers()) {
            LibNet.sendToPlayer(online, packet);
            sent++;
        }
        Tcclib.LOGGER.debug("tcclib: 已向 {} 名在线玩家同步变体定义 {} 条", sent, rawById.size());
    }
}
