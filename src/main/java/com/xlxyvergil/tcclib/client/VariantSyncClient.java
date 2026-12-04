package com.xlxyvergil.tcclib.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 客户端接收端：把服务端下发的变体 JSON 重建进 {@link VariantDatapackSource} 的覆盖层。
 *
 * <p>三条硬规则：</p>
 * <ol>
 *   <li><b>不解析成字段再重建</b>：JSON 原文交给数据源自己的 {@code definitionFactory}，
 *       子类（xlvb 带 {@code tier} 的定义）才能原样还原。</li>
 *   <li><b>按命名空间合并</b>：多个内容模组各发各的，谁也不能把别人的表整张抹掉。</li>
 *   <li><b>只在客户端主线程写表</b>：包处理经 {@code enqueueWork} 回调到主线程，
 *       与渲染线程（模型谓词每帧读表）之间不需要锁；数据源内部另有 volatile 整体换引用兜底。</li>
 * </ol>
 */
@OnlyIn(Dist.CLIENT)
public final class VariantSyncClient {

    /**
     * 单个命名空间最多累积多少条未完成分片。服务端按体积预算分片，正常情况下远达不到；
     * 超过说明对端在灌垃圾包，直接丢弃本次累积，避免内存被拖爆。
     */
    private static final int MAX_PENDING_ENTRIES = 65536;

    /** 按命名空间分开累积分片：两个模组同时下发时不会互相踩。 */
    private static final Map<String, Session> SESSIONS = new HashMap<>();

    private VariantSyncClient() {
    }

    /** 注册断开连接时的清理；由 {@code Tcclib} 在客户端物理端调用一次。 */
    public static void install() {
        MinecraftForge.EVENT_BUS.addListener(VariantSyncClient::onLoggingOut);
        Tcclib.LOGGER.debug("variant sync client listener installed");
    }

    /**
     * 收到一个分片。全部到齐后解析并合并。
     *
     * @param namespace  归属命名空间（由服务端声明，客户端不接受条目里出现的其它命名空间）
     * @param reset      首个分片为 true：丢弃该命名空间未完成的旧累积
     * @param chunkIndex 分片序号（0 起）
     * @param chunkCount 分片总数
     * @param entries    {@code id → JSON 原文}
     */
    public static void accept(String namespace,
                              boolean reset,
                              int chunkIndex,
                              int chunkCount,
                              Map<ResourceLocation, String> entries) {
        if (namespace == null || namespace.isEmpty()) {
            return;
        }
        Session session = SESSIONS.computeIfAbsent(namespace, key -> new Session());
        if (reset || chunkIndex == 0) {
            session.reset();
        }
        session.chunks++;
        for (Map.Entry<ResourceLocation, String> entry : entries.entrySet()) {
            // 服务端那边已经按命名空间过滤，这里再挡一次：伪造的包也不能往别人的命名空间里塞条目
            if (namespace.equals(entry.getKey().getNamespace())) {
                session.received.put(entry.getKey(), entry.getValue());
            } else {
                Tcclib.LOGGER.warn("variant sync: 丢弃越界条目 {}（不属于命名空间 {}）", entry.getKey(), namespace);
            }
        }
        if (session.received.size() > MAX_PENDING_ENTRIES) {
            Tcclib.LOGGER.warn("variant sync: 命名空间 {} 的未完成分片超过 {} 条，丢弃本次累积",
                    namespace, MAX_PENDING_ENTRIES);
            session.reset();
            return;
        }
        if (session.chunks < chunkCount) {
            return;
        }
        // 全部分片到齐：解析 + 合并
        Map<ResourceLocation, String> received = new LinkedHashMap<>(session.received);
        session.reset();
        apply(namespace, received);
    }

    /** 解析整份 JSON 原文并合并进覆盖层。 */
    private static void apply(String namespace, Map<ResourceLocation, String> received) {
        Map<ResourceLocation, VariantDefinition> parsed = new LinkedHashMap<>();
        List<ResourceLocation> failed = new ArrayList<>();
        for (Map.Entry<ResourceLocation, String> entry : received.entrySet()) {
            JsonObject json;
            try {
                json = JsonParser.parseString(entry.getValue()).getAsJsonObject();
            } catch (RuntimeException exception) {
                failed.add(entry.getKey());
                Tcclib.LOGGER.warn("variant sync: {} 的 JSON 无法解析（{}）", entry.getKey(), exception.toString());
                continue;
            }
            VariantDefinition definition = VariantDatapackSource.parseDefinition(entry.getKey(), json);
            if (definition == null) {
                failed.add(entry.getKey());
            } else {
                parsed.put(entry.getKey(), definition);
            }
        }
        int total = VariantDatapackSource.mergeSynced(namespace, parsed);
        // 这条日志是排障入口：客户端有没有收到、收到多少、哪个模组漏发，全看它
        Tcclib.LOGGER.info("客户端变体定义已同步：{} 共 {} 条", namespace, total);
        if (!failed.isEmpty()) {
            Tcclib.LOGGER.warn("客户端变体定义同步：{} 有 {} 条无法重建，已跳过: {}", namespace, failed.size(), failed);
        }
    }

    /** 断开连接/切换服务器时清空，避免把旧服务器的定义带进新服务器。 */
    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        int count = VariantDatapackSource.synced().size();
        VariantDatapackSource.clearSynced();
        SESSIONS.clear();
        if (count > 0) {
            Tcclib.LOGGER.info("客户端变体定义已清空（断开连接，释放 {} 条）", count);
        }
    }

    /** 单个命名空间的累积状态；只在客户端主线程访问，因此不需要同步。 */
    private static final class Session {
        private final Map<ResourceLocation, String> received = new LinkedHashMap<>();
        private int chunks;

        private void reset() {
            received.clear();
            chunks = 0;
        }
    }
}
