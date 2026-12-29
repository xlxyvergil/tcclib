package com.xlxyvergil.xlvlib.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.bow.HeadshotRules;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.Map;

/**
 * 爆头/弱点规则表的服务端下发：玩家登录与 {@code /reload} 时，把服务端当前生效的规则表
 * （内置规则与已加载数据包规则合并后的结果）以规范 JSON 快照发给玩家，供客户端 F3+B 调试叠加层使用。
 *
 * <p>同步只影响客户端调试显示，服务端判定始终读取服务端本地规则表。空表也照常发送：服务端确实没有规则时，
 * 客户端应保存一张空快照而不是回退到本地规则。若快照条目数、单条长度或总字符数超过
 * {@link HeadshotRuleSyncS2CPacket} 的线格式上限，只记录警告并跳过本次发送，不截断也不抛出异常。</p>
 *
 * <p>在 Forge 总线上由 {@code Xlvlib} 构造器注册（不是 mod 总线事件）。</p>
 */
public final class HeadshotRuleSyncHandler {

    private HeadshotRuleSyncHandler() {
    }

    /**
     * 数据包同步：{@code getPlayer()} 非空时只发给该玩家（登录），否则广播给全部在线玩家（{@code /reload}）。
     */
    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event == null) {
            return;
        }
        ServerPlayer single = event.getPlayer();
        if (single != null) {
            sendToPlayer(single);
            return;
        }
        for (ServerPlayer player : event.getPlayerList().getPlayers()) {
            sendToPlayer(player);
        }
    }

    /** 把服务端当前生效的爆头/弱点规则表发给单个玩家；超出线格式上限时警告并跳过。 */
    public static void sendToPlayer(ServerPlayer player) {
        if (player == null) {
            return;
        }
        Map<ResourceLocation, String> raw = HeadshotRules.exportRawForSync();
        if (raw.size() > HeadshotRuleSyncS2CPacket.MAX_ENTRIES) {
            Xlvlib.LOGGER.warn("xlvlib: 爆头/弱点规则条目过多（{} > {}），跳过向 {} 的调试规则同步",
                    raw.size(), HeadshotRuleSyncS2CPacket.MAX_ENTRIES, player.getName().getString());
            return;
        }
        long total = 0L;
        for (Map.Entry<ResourceLocation, String> entry : raw.entrySet()) {
            String json = entry.getValue();
            if (entry.getKey() == null || json == null) {
                Xlvlib.LOGGER.warn("xlvlib: 爆头/弱点规则同步快照含空条目，跳过向 {} 的调试规则同步",
                        player.getName().getString());
                return;
            }
            if (json.length() > HeadshotRuleSyncS2CPacket.MAX_JSON) {
                Xlvlib.LOGGER.warn("xlvlib: 爆头/弱点规则 {} 的 JSON 过长（{} > {} 字符），跳过向 {} 的调试规则同步",
                        entry.getKey(), json.length(), HeadshotRuleSyncS2CPacket.MAX_JSON, player.getName().getString());
                return;
            }
            total += json.length();
            if (total > HeadshotRuleSyncS2CPacket.MAX_TOTAL_JSON_CHARS) {
                Xlvlib.LOGGER.warn("xlvlib: 爆头/弱点规则同步内容总量超限（> {} 字符），跳过向 {} 的调试规则同步",
                        HeadshotRuleSyncS2CPacket.MAX_TOTAL_JSON_CHARS, player.getName().getString());
                return;
            }
        }
        HeadshotRuleSyncS2CPacket packet = new HeadshotRuleSyncS2CPacket(raw);
        LibNet.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        Xlvlib.LOGGER.debug("xlvlib: 已向 {} 同步爆头/弱点调试规则快照 {} 条",
                player.getGameProfile().getName(), raw.size());
    }
}
