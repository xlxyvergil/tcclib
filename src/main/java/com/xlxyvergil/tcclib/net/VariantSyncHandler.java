package com.xlxyvergil.tcclib.net;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 变体定义的网络同步：服务端下发 / 客户端落表。
 *
 * <p><b>为什么必须下发：</b>客户端资源管理器只暴露 {@code assets/}，读不到
 * {@code data/<命名空间>/curio_variants/}；客户端自己读 jar 只会得到空表。因此服务端在
 * {@link OnDatapackSyncEvent}（玩家登录 + {@code /reload}）时把整张表发给玩家。</p>
 *
 * <p><b>空表绝不发送</b>：服务端「真的没有变体」不能变成客户端「清空」；客户端侧
 * {@link VariantDatapackSource#applySnapshot} 还有第二道空表保护。</p>
 */
public final class VariantSyncHandler {

    /** 同步来源标签，只用于落表日志。 */
    public static final String SOURCE_NAME = "server";

    /** 解析网络包里的 JSON 文本用；行为与数据包路径的 Gson 一致。 */
    private static final Gson GSON = new Gson();

    private VariantSyncHandler() {
    }

    /**
     * 数据包同步：{@code getPlayer()} 非空时只发给该玩家（登录），否则广播给全部玩家（{@code /reload}）。
     *
     * <p>在 Forge 总线上由 {@link Tcclib} 注册（不是 mod 总线事件）。</p>
     */
    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        ServerPlayer single = event.getPlayer();
        if (single != null) {
            sendToPlayer(single);
            return;
        }
        for (ServerPlayer player : event.getPlayerList().getPlayers()) {
            sendToPlayer(player);
        }
    }

    private static void sendToPlayer(ServerPlayer player) {
        Map<ResourceLocation, String> raw = VariantDatapackSource.INSTANCE.allRawJson();
        if (raw.isEmpty()) {
            Tcclib.LOGGER.warn("tcclib: 变体表为空，跳过变体同步");
            return;
        }
        LibNet.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new VariantSyncS2CPacket(raw));
        Tcclib.LOGGER.debug("tcclib: 已向 {} 同步变体定义 {} 条",
                player.getGameProfile().getName(), raw.size());
    }

    /**
     * 客户端收到同步快照：把原始 JSON 文本解析成 JsonObject 后落表。
     *
     * <p>解析放在客户端线程（{@code enqueueWork} 之后），单个坏条目只跳过、不牵连整包；
     * 落表走 {@link VariantDatapackSource#applySnapshot}，与数据包路径共用同一套校验。</p>
     *
     * @param rawById id → 原始 JSON 文本；空表直接忽略
     */
    public static void onSnapshotReceived(Map<ResourceLocation, String> rawById) {
        if (rawById == null || rawById.isEmpty()) {
            Tcclib.LOGGER.warn("tcclib: 收到空的变体同步包，已忽略");
            return;
        }
        Map<ResourceLocation, JsonObject> parsed = new LinkedHashMap<>(rawById.size());
        for (Map.Entry<ResourceLocation, String> entry : rawById.entrySet()) {
            try {
                JsonElement element = GSON.fromJson(entry.getValue(), JsonElement.class);
                if (element == null || !element.isJsonObject()) {
                    Tcclib.LOGGER.warn("变体同步包中的 {} 不是 JSON 对象，已跳过", entry.getKey());
                    continue;
                }
                parsed.put(entry.getKey(), element.getAsJsonObject());
            } catch (RuntimeException exception) {
                Tcclib.LOGGER.warn("变体同步包中的 {} 解析失败，已跳过：{}", entry.getKey(), exception.toString());
            }
        }
        if (parsed.isEmpty()) {
            Tcclib.LOGGER.warn("tcclib: 变体同步包解析后为空，已忽略");
            return;
        }
        VariantDatapackSource.INSTANCE.applySnapshot(parsed, SOURCE_NAME);
    }
}
