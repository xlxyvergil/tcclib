package com.xlxyvergil.tcclib.modding.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 → 服务端（包 id 0）：请求催化当前泰辛商店菜单里的武器。
 *
 * <p>只表达意图：{@code requestId}（≥0）用于匹配结果提示，{@code containerId} 用于核对玩家当前打开的菜单。
 * 不携带任何武器、等级、成本、材料数量或 NBT；服务端一律重查。</p>
 *
 * @param requestId   客户端生成的请求序号（VarInt，≥0）
 * @param containerId 客户端认为当前打开的菜单 id（VarInt，≥0）；与服务端不一致即拒绝
 */
public record CatalyzeC2SPacket(int requestId, int containerId) {

    public CatalyzeC2SPacket {
        if (requestId < 0) {
            throw new IllegalArgumentException("catalyze packet has negative requestId " + requestId);
        }
        if (containerId < 0) {
            throw new IllegalArgumentException("catalyze packet has negative containerId " + containerId);
        }
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.requestId);
        buf.writeVarInt(this.containerId);
    }

    public static CatalyzeC2SPacket decode(FriendlyByteBuf buf) {
        int requestId = buf.readVarInt();
        int containerId = buf.readVarInt();
        if (requestId < 0 || containerId < 0) {
            throw new IllegalArgumentException("catalyze packet has negative field: requestId=" + requestId
                    + ", containerId=" + containerId);
        }
        return new CatalyzeC2SPacket(requestId, containerId);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        CatalyzeC2SPacket packet = this;
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                // 骨架阶段：处理器为空实现（TODO C2）；真实校验/扣料/NBT 写入全部在服务端
                ModdingServerHandler.handleCatalyze(player, packet.requestId(), packet.containerId());
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
