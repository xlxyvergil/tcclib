package com.xlxyvergil.xlvlib.modding.net;

import com.xlxyvergil.xlvlib.workbench.menu.TeshinActionContext;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Protocol 2. No context-free actions. */
public record CatalyzeC2SPacket(TeshinActionContext context) {

    public CatalyzeC2SPacket {
        java.util.Objects.requireNonNull(context);
    }

    public void encode(FriendlyByteBuf buf) {
        TeshinWire.put(context, buf);
    }

    public static CatalyzeC2SPacket decode(FriendlyByteBuf buf) {
        return new CatalyzeC2SPacket(TeshinWire.read(buf, false));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        CatalyzeC2SPacket packet = this;
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                ModdingServerHandler.paid(player, packet.context(), null, -1, 0);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
