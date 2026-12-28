package com.xlxyvergil.xlvlib.modding.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.client.modding.ModdingClientHandler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nullable;

/**
 * 服务端 → 客户端：一次改装请求（催化 / 设置极性）的终态结果（{@code xlcc:modding_result}）。
 *
 * <p>字段：{@code requestId}（回显客户端请求序号）、{@code action}（0 催化 / 1 设置极性）、
 * {@code containerId}、{@code status}（{@link Status} 序号）。解码对未知的 action/status 不做越界访问，
 * 原样保留原始数值交给客户端；客户端把未知值按「失败」处理并忽略即可。</p>
 *
 * <p>1.21.1 NeoForge 载荷：实现 {@link CustomPacketPayload}，由 {@link ModdingNet#register} 以
 * {@code playToClient} 注册。{@link #handle} 在 {@code enqueueWork} 内先判
 * {@link FMLEnvironment#dist} 是否物理客户端，再用独立分支触达客户端类
 * {@link ModdingClientHandler}，避免专用服务器加载客户端界面类。</p>
 *
 * @param requestId   回显的请求序号
 * @param action      {@link #ACTION_CATALYZE} 或 {@link #ACTION_SET_POLARITY}
 * @param containerId 结果对应的菜单 id
 * @param status      {@link Status#ordinal()}；未知数值原样保留
 */
public record ModdingResultS2CPacket(int requestId, int action, int containerId, int status)
        implements CustomPacketPayload {

    /** 动作：催化。 */
    public static final int ACTION_CATALYZE = 0;
    /** 动作：设置/更换极性。 */
    public static final int ACTION_SET_POLARITY = 1;

    /** 载荷类型 id：{@code xlcc:modding_result}。 */
    public static final CustomPacketPayload.Type<ModdingResultS2CPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "modding_result"));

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

    /** 网络编解码：委托本类的 {@link #encode}/{@link #decode}，字段与校验语义与旧通道一致。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, ModdingResultS2CPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public ModdingResultS2CPacket decode(RegistryFriendlyByteBuf buf) {
                    return ModdingResultS2CPacket.decode(buf);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, ModdingResultS2CPacket packet) {
                    packet.encode(buf);
                }
            };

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

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(this.requestId);
        buf.writeVarInt(this.action);
        buf.writeVarInt(this.containerId);
        buf.writeVarInt(this.status);
    }

    public static ModdingResultS2CPacket decode(RegistryFriendlyByteBuf buf) {
        int requestId = buf.readVarInt();
        int action = buf.readVarInt();
        int containerId = buf.readVarInt();
        int status = buf.readVarInt();
        // 未知 action/status 不在解码阶段拒绝：原样保留，客户端按失败处理，避免越界
        return new ModdingResultS2CPacket(requestId, action, containerId, status);
    }

    /**
     * 客户端载荷处理器：在客户端主线程执行；只有物理客户端才触达
     * {@link ModdingClientHandler#handle(ModdingResultS2CPacket)}，专用服务端永不加载客户端类。
     */
    public static void handle(ModdingResultS2CPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            // 该包只在客户端投递；这里再判一次物理端，避免专用服务器加载客户端类。
            if (FMLEnvironment.dist.isClient()) {
                ModdingClientHandler.handle(packet);
            }
        });
    }
}
