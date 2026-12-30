package com.xlxyvergil.xlvlib.net;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvlib.Xlvlib;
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
 * {@code data/<命名空间>/<源目录>/}；客户端自己读 jar 只会得到空表。因此服务端在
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
     * <p>在 Forge 总线上由 {@link Xlvlib} 注册（不是 mod 总线事件）。</p>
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
        // 通用物品变体：按源逐个下发；即使该源为空也发送（空表成功加载要照实清客户端缓存）
        for (com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource source
                : com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource.sources()) {
            Map<ResourceLocation, String> sourceRaw = source.allRawJson();
            LibNet.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new ItemVariantSyncS2CPacket(source.directory(), sourceRaw));
            Xlvlib.LOGGER.debug("xlvlib: 已向 {} 同步通用物品变体[{}] {} 条",
                    player.getGameProfile().getName(), source.directory(), sourceRaw.size());
        }
        // 槽组定义：下发服务端已冻结的代码注册表完整快照（内置三组 + 各模组代码注册组）；
        // 客户端严格整体替换为服务端快照。数据包不再参与槽组定义。
        Map<ResourceLocation, String> slotRaw = com.xlxyvergil.xlvlib.weapon.WeaponModSlotSync.snapshotRawForSync();
        LibNet.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new WeaponModSlotSyncS2CPacket(slotRaw));
        Xlvlib.LOGGER.debug("xlvlib: 已向 {} 同步武器改装槽组 {} 条",
                player.getGameProfile().getName(), slotRaw.size());
        // 裂罅碎银有效条目：在上述变体定义之后下发，客户端据此重建物品栈并显示概率（JEI）。
        // 即使为空也发送（空表会清空客户端旧快照）。
        java.util.List<com.xlxyvergil.xlvlib.riftsilver.RiftSilverSynced.Entry> riftSilverEntries =
                com.xlxyvergil.xlvlib.riftsilver.RiftSilverEntries.INSTANCE.syncedEntries();
        LibNet.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new RiftSilverSyncS2CPacket(riftSilverEntries));
        Xlvlib.LOGGER.debug("xlvlib: 已向 {} 同步裂罅碎银条目 {} 条",
                player.getGameProfile().getName(), riftSilverEntries.size());
    }

    /**
     * 新通用层：客户端收到按源同步快照（{@code ItemVariantSyncS2CPacket}）后按源落表。
     *
     * <p>说明：<b>空表合法</b>（照实清空本源）；
     * 逐条解析，非对象/异常单条跳过；来源目录未登记 → warn 跳过。</p>
     *
     * @param source  源目录标识（如 {@code weapon_mods}）
     * @param rawById id → 原始 JSON 文本
     */
    public static void onItemSnapshotReceived(String source, Map<ResourceLocation, String> rawById) {
        com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource target =
                com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource.byDirectory(source);
        if (target == null) {
            Xlvlib.LOGGER.warn("xlvlib: 收到未登记的通用物品变体源 '{}' 的同步包，已忽略", source);
            return;
        }
        Map<ResourceLocation, JsonObject> parsed = new LinkedHashMap<>();
        if (rawById != null) {
            for (Map.Entry<ResourceLocation, String> entry : rawById.entrySet()) {
                try {
                    JsonElement element = GSON.fromJson(entry.getValue(), JsonElement.class);
                    if (element == null || !element.isJsonObject()) {
                        Xlvlib.LOGGER.warn("通用物品变体[{}]同步包中的 {} 不是 JSON 对象，已跳过",
                                source, entry.getKey());
                        continue;
                    }
                    parsed.put(entry.getKey(), element.getAsJsonObject());
                } catch (RuntimeException exception) {
                    Xlvlib.LOGGER.warn("通用物品变体[{}]同步包中的 {} 解析失败，已跳过：{}",
                            source, entry.getKey(), exception.toString());
                }
            }
        }
        target.applySnapshot(parsed, SOURCE_NAME);
    }
}
