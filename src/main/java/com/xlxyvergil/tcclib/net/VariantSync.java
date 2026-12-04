package com.xlxyvergil.tcclib.net;

import com.google.gson.JsonObject;
import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 变体定义的联机同步门面：<b>谁的数据谁发</b>。
 *
 * <p>库只提供机制，不替任何内容模组自动广播——本类不在任何事件里注册自己，
 * 也没有「库在玩家登录时偷偷把别人的变体塞过去」这种行为。内容模组在自己的加载时机
 * （推荐 {@code OnDatapackSyncEvent}，它同时覆盖「玩家登录」与「/reload」）里调用：</p>
 *
 * <pre>{@code
 * // 内容模组侧（示例，xlvergilbaubles）
 * MinecraftForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) ->
 *         VariantSync.onDatapackSync(event, "xlvergilbaubles"));
 * }</pre>
 *
 * <p>为什么不能由库代劳：命名空间是「这批数据归谁」的声明。库不知道哪个模组该发哪些变体，
 * 一旦替所有模组广播，任何一个模组的数据都会变成全服务器可见的公共数据，
 * 冲突与覆盖责任也就无从追溯。</p>
 *
 * <p>服务端调用；客户端侧的实现见 {@code VariantSyncClient}。本类在所有物理端都可加载，
 * 客户端专属代码通过 {@link DistExecutor} 隔离，专用服务器上不会碰客户端类。</p>
 */
public final class VariantSync {

    /**
     * 单个同步包携带 JSON 的字符预算。
     *
     * <p>按 256 KiB 字符切分：最坏情况（全 CJK，UTF-8 3 字节/字符）约 768 KiB，仍在网络层
     * 单包上限之内；正常变体定义一条只有几百字符，74 条也就一两包。</p>
     */
    public static final int PACKET_CHAR_BUDGET = 256 * 1024;

    private VariantSync() {
    }

    /**
     * 取某命名空间下全部变体的<b>原始 JSON</b>，不解析、不改写。
     *
     * <p>id 的 {@code getNamespace()} 与参数不同的条目一律不收。</p>
     *
     * @param namespace 命名空间（如 {@code xlvergilbaubles}）；{@code null} / 空返回空表
     * @return 不可变的 {@code id → JSON} 表（按 id 排序）
     */
    public static Map<ResourceLocation, JsonObject> snapshot(String namespace) {
        return VariantDatapackSource.rawSnapshot(namespace);
    }

    /**
     * 把某命名空间的完整变体表发给一个玩家（必要时自动分片）。
     *
     * @return 发出的变体条数
     */
    public static int sendToPlayer(ServerPlayer player, String namespace) {
        if (player == null || namespace == null || namespace.isEmpty()) {
            return 0;
        }
        Map<ResourceLocation, JsonObject> snapshot = snapshot(namespace);
        send(player, namespace, snapshot);
        return snapshot.size();
    }

    /**
     * 把某命名空间的完整变体表发给所有在线玩家；无人在线时安全返回。
     *
     * <p>可重复调用：每次都是「整份快照」，客户端按命名空间整体替换自己那份，
     * 因此内容模组在自己的数据包重载后直接再调一次即可，不需要增量协议。</p>
     *
     * @return 发出的变体条数（不是玩家数）
     */
    public static int broadcast(String namespace) {
        if (namespace == null || namespace.isEmpty()) {
            return 0;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return 0;
        }
        Map<ResourceLocation, JsonObject> snapshot = snapshot(namespace);
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        for (ServerPlayer player : players) {
            send(player, namespace, snapshot);
        }
        Tcclib.LOGGER.debug("variant sync: 已向 {} 名玩家广播命名空间 {} 的 {} 条变体定义",
                players.size(), namespace, snapshot.size());
        return snapshot.size();
    }

    /**
     * 推荐的挂载点：把 {@code OnDatapackSyncEvent} 转成同步动作。
     *
     * <p>{@code event.getPlayer()} 非空时只发给该玩家（登录场景），为空时发给全体（/reload 场景）。</p>
     */
    public static int onDatapackSync(OnDatapackSyncEvent event, String namespace) {
        if (event == null) {
            return 0;
        }
        ServerPlayer target = event.getPlayer();
        return target != null ? sendToPlayer(target, namespace) : broadcast(namespace);
    }

    /** 清空客户端覆盖层；客户端断开连接时由 {@code VariantSyncClient} 调用，也可手动调用。 */
    public static void clearClientSnapshot() {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> VariantDatapackSource.clearSynced());
    }

    /** 把整份快照按体积预算切包并逐包发出。 */
    private static void send(ServerPlayer player, String namespace, Map<ResourceLocation, JsonObject> snapshot) {
        List<Map.Entry<ResourceLocation, String>> serialized = new ArrayList<>(snapshot.size());
        for (Map.Entry<ResourceLocation, JsonObject> entry : snapshot.entrySet()) {
            String json = entry.getValue().toString();
            if (json.length() > VariantSyncS2CPacket.MAX_JSON_LENGTH) {
                // 单条就超上限：是内容模组的坏数据，不能让它把整次同步拖垮
                Tcclib.LOGGER.warn("variant sync: {} 的 JSON 超过单条上限（{} 字符），已跳过",
                        entry.getKey(), json.length());
                continue;
            }
            serialized.add(Map.entry(entry.getKey(), json));
        }
        List<Map<ResourceLocation, String>> chunks = split(serialized);
        for (int index = 0; index < chunks.size(); index++) {
            LibNet.CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> player),
                    new VariantSyncS2CPacket(namespace, index == 0, index, chunks.size(), chunks.get(index)));
        }
    }

    /**
     * 按体积预算切包。空快照也产出<b>一个</b>空分片——客户端要靠这个包打出
     * 「共 0 条」日志，否则「谁忘了发」与「发了但是空的」在日志里没法区分。
     */
    private static List<Map<ResourceLocation, String>> split(List<Map.Entry<ResourceLocation, String>> serialized) {
        List<Map<ResourceLocation, String>> chunks = new ArrayList<>();
        Map<ResourceLocation, String> current = new LinkedHashMap<>();
        int currentChars = 0;
        for (Map.Entry<ResourceLocation, String> entry : serialized) {
            // id 字符串 + JSON + 少量固定字段的粗略估算，宁可提前切也不要逼近上限
            int entryChars = entry.getKey().toString().length() + entry.getValue().length() + 16;
            boolean needsNewChunk = !current.isEmpty()
                    && (current.size() >= VariantSyncS2CPacket.MAX_ENTRIES_PER_PACKET
                        || currentChars + entryChars > PACKET_CHAR_BUDGET);
            if (needsNewChunk) {
                chunks.add(current);
                current = new LinkedHashMap<>();
                currentChars = 0;
            }
            current.put(entry.getKey(), entry.getValue());
            currentChars += entryChars;
        }
        if (!current.isEmpty() || chunks.isEmpty()) {
            chunks.add(current);
        }
        return chunks;
    }
}
