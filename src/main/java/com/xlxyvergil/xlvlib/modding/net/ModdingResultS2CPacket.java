package com.xlxyvergil.xlvlib.modding.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * 服务端 → 客户端（包 id 2）：一次改装请求（催化 / 设置极性）的终态结果。
 *
 * <p>字段：{@code requestId}（回显客户端请求序号）、{@code action}（0 催化 / 1 设置极性）、
 * {@code containerId}、{@code status}（{@link Status} 序号）。解码对未知的 action/status 不做越界访问，
 * 原样保留原始数值交给客户端；客户端把未知值按「失败」处理并忽略即可。</p>
 *
 * @param requestId   回显的请求序号
 * @param action      {@link #ACTION_CATALYZE} 或 {@link #ACTION_SET_POLARITY}
 * @param containerId 结果对应的菜单 id
 * @param status      {@link Status#ordinal()}；未知数值原样保留
 */
public record ModdingResultS2CPacket(int requestId, int action, int containerId, int status) {

    /** 动作：催化。 */
    public static final int ACTION_CATALYZE = 0;
    /** 动作：设置/更换极性。 */
    public static final int ACTION_SET_POLARITY = 1;

    /**
     * 结果状态（序号即网络数值，只增不改）。顺序按计划固定：
     * OK, INVALID_CONTEXT, INVALID_STATE, ALREADY_CATALYZED, NO_CATALYST, SLOT_OCCUPIED,
     * NO_FORMA, NO_CHANGE, INVALID_SLOT, READ_ONLY_MODS。
     */
    public enum Status {
        /** 成功。 */
        OK,
        /** 发送者/菜单/containerId/stillValid 校验失败。 */
        INVALID_CONTEXT,
        /** 武器 XLCC 状态损坏或不可写等非法状态。 */
        INVALID_STATE,
        /** 该武器已经催化过（不再扣料）。 */
        ALREADY_CATALYZED,
        /** 背包里没有奥罗金催化剂。 */
        NO_CATALYST,
        /** 历史状态：目标槽已有改装件（新服务端不再返回，保留枚举序号兼容旧协议）。 */
        SLOT_OCCUPIED,
        /** 背包里没有 Forma。 */
        NO_FORMA,
        /** 目标极性与当前相同（不扣料）。 */
        NO_CHANGE,
        /** 目标组/下标非法。 */
        INVALID_SLOT,
        /** 改装数据只读（xlvlib_mods 不可写）。 */
        READ_ONLY_MODS;

        private static final Status[] VALUES = values();

        /** 按序号反查；越界返回 {@code null}（调用方按失败处理）。 */
        @Nullable
        public static Status byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : null;
        }
    }

    /** 按枚举状态构造结果包。 */
    public static ModdingResultS2CPacket of(int requestId, int action, int containerId, Status status) {
        return new ModdingResultS2CPacket(requestId, action, containerId, status == null ? -1 : status.ordinal());
    }

    /** 解析状态枚举；未知/越界返回 {@code null}，不抛异常。 */
    @Nullable
    public Status statusEnum() {
        return Status.byId(this.status);
    }

    /** 是否成功终态。 */
    public boolean isSuccess() {
        return this.statusEnum() == Status.OK;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.requestId);
        buf.writeVarInt(this.action);
        buf.writeVarInt(this.containerId);
        buf.writeVarInt(this.status);
    }

    public static ModdingResultS2CPacket decode(FriendlyByteBuf buf) {
        int requestId = buf.readVarInt();
        int action = buf.readVarInt();
        int containerId = buf.readVarInt();
        int status = buf.readVarInt();
        // 未知 action/status 不在解码阶段拒绝：原样保留，客户端按失败处理，避免越界
        return new ModdingResultS2CPacket(requestId, action, containerId, status);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ModdingResultS2CPacket packet = this;
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.xlxyvergil.xlvlib.client.modding.ModdingClientHandler.handle(packet)));
        ctx.get().setPacketHandled(true);
    }

}
