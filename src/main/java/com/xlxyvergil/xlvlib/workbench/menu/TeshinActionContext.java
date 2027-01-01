package com.xlxyvergil.xlvlib.workbench.menu;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.modding.net.TeshinWire;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Correlation key, not authority. pageId identifies the source page even for a tab change. */
public record TeshinActionContext(int containerId, long session, ResourceLocation pageId,
                                  long revision, int requestId) {
    /** Client → server: switch the current Teshin page to {@code target}. */
    public record Select(TeshinActionContext context, ResourceLocation target) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Select> TYPE = new CustomPacketPayload.Type<>(
                ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "modding_select"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Select> STREAM_CODEC = new StreamCodec<>() {
            @Override public Select decode(RegistryFriendlyByteBuf buf) { return TeshinWire.select(buf); }
            @Override public void encode(RegistryFriendlyByteBuf buf, Select packet) { TeshinWire.select(packet, buf); }
        };
        @Override public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    public enum Operation { PICK, SHIFT, HOTBAR }
    public enum Endpoint { HOST, INSTALLED, INVENTORY }
    /** Host index 0; installed local ordinal; inventory player index 0..35. Unused hotbar = -1. */
    public record Exchange(TeshinActionContext context, int stateId, Operation operation,
                           Endpoint endpoint, int index, int hotbar) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Exchange> TYPE = new CustomPacketPayload.Type<>(
                ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "modding_exchange"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Exchange> STREAM_CODEC = new StreamCodec<>() {
            @Override public Exchange decode(RegistryFriendlyByteBuf buf) { return TeshinWire.exchange(buf); }
            @Override public void encode(RegistryFriendlyByteBuf buf, Exchange packet) { TeshinWire.exchange(packet, buf); }
        };
        @Override public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
