package com.xlxyvergil.tcclib.workbench.net;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务端 → 客户端：购买成功，清空购物车（失败不需要特别通知，客户端会自己按余额置灰按钮）。
 */
public record ShopResultS2CPacket(boolean success) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ShopResultS2CPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, "shop_result"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ShopResultS2CPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public ShopResultS2CPacket decode(RegistryFriendlyByteBuf buf) {
                    return new ShopResultS2CPacket(buf.readBoolean());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, ShopResultS2CPacket packet) {
                    buf.writeBoolean(packet.success());
                }
            };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ShopResultS2CPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            // 该包只在客户端投递；这里再判一次物理端，避免专用服务器加载 Screen 相关类。
            if (FMLEnvironment.dist.isClient()) {
                ClientPacketHandler.handleShopResult(packet);
            }
        });
    }
}