package com.xlxyvergil.xlvlib.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;
import java.util.LinkedHashMap;
import java.util.Map;

/** Complete server generation; its tables are never delivered independently. */
public final class ItemVariantSyncS2CPacket implements CustomPacketPayload {
    public static final int MAX_JSON = VariantGeneration.MAX_STRING_BYTES;
    public static final int MAX_ENTRIES = VariantGeneration.MAX_ENTRIES;
    public static final long MAX_TOTAL_JSON_CHARS = VariantGeneration.MAX_WIRE_BYTES;
    public static final Type<ItemVariantSyncS2CPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "sync_item_variants"));
    private final VariantGeneration generation;

    public ItemVariantSyncS2CPacket(VariantGeneration generation) { this.generation = java.util.Objects.requireNonNull(generation); }
    public ItemVariantSyncS2CPacket(String source, Map<ResourceLocation, String> raw) { this(new VariantGeneration(0, Map.of(source, raw))); }

    public static final StreamCodec<RegistryFriendlyByteBuf, ItemVariantSyncS2CPacket> STREAM_CODEC = new StreamCodec<>() {
        @Override public ItemVariantSyncS2CPacket decode(RegistryFriendlyByteBuf buf) {
            if (buf.readableBytes() > VariantGeneration.MAX_WIRE_BYTES) throw new DecoderException("Generation exceeds wire limit");
            long generation = buf.readLong();
            int count = buf.readVarInt();
            if (count < 0 || count > VariantGeneration.MAX_TABLES) throw new DecoderException("Invalid table count");
            Map<String, Map<ResourceLocation, String>> tables = new LinkedHashMap<>();
            int total = 0;
            for (int i = 0; i < count; i++) {
                String name = buf.readUtf(64);
                int entries = buf.readVarInt();
                if (entries < 0 || entries > MAX_ENTRIES - total) throw new DecoderException("Invalid entry count");
                total += entries;
                Map<ResourceLocation, String> values = new LinkedHashMap<>();
                for (int j = 0; j < entries; j++) {
                    ResourceLocation id = buf.readResourceLocation();
                    String value = buf.readUtf(MAX_JSON);
                    if (values.putIfAbsent(id, value) != null) throw new DecoderException("Duplicate entry " + id);
                }
                if (tables.putIfAbsent(name, values) != null) throw new DecoderException("Duplicate table " + name);
            }
            try { return new ItemVariantSyncS2CPacket(new VariantGeneration(generation, tables)); }
            catch (IllegalArgumentException ex) { throw new DecoderException(ex); }
        }
        @Override public void encode(RegistryFriendlyByteBuf buf, ItemVariantSyncS2CPacket packet) {
            VariantGeneration data = packet.generation;
            buf.writeLong(data.generation());
            buf.writeVarInt(data.tables().size());
            data.tables().forEach((name, entries) -> {
                buf.writeUtf(name, 64);
                buf.writeVarInt(entries.size());
                entries.forEach((id, text) -> { buf.writeResourceLocation(id); buf.writeUtf(text, MAX_JSON); });
            });
        }
    };

    @Override public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void handle(ItemVariantSyncS2CPacket packet, IPayloadContext context) {
        ClientSink.apply(packet.generation);
    }
    private static final class ClientSink {
        private static void apply(VariantGeneration data) {
            VariantSyncHandler.onGenerationReceived(data, net.minecraft.client.Minecraft.getInstance().hasSingleplayerServer());
        }
    }
}
