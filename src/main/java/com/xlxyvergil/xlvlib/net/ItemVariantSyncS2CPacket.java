package com.xlxyvergil.xlvlib.net;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** One complete generation per packet, never one independent packet per table. */
public final class ItemVariantSyncS2CPacket {
    public static final int MAX_JSON = VariantGeneration.MAX_STRING_BYTES;
    public static final int MAX_ENTRIES = VariantGeneration.MAX_ENTRIES;
    public static final long MAX_TOTAL_JSON_CHARS = VariantGeneration.MAX_WIRE_BYTES;
    private final VariantGeneration generation;

    public ItemVariantSyncS2CPacket(VariantGeneration generation) {
        this.generation = java.util.Objects.requireNonNull(generation);
    }

    /** Kept for source compatibility; network publication requires all tables. */
    public ItemVariantSyncS2CPacket(String source, Map<ResourceLocation, String> raw) {
        this(new VariantGeneration(0, Map.of(source, raw)));
    }

    public static void encode(ItemVariantSyncS2CPacket packet, FriendlyByteBuf buf) {
        VariantGeneration data = packet.generation;
        buf.writeLong(data.generation());
        buf.writeVarInt(data.tables().size());
        data.tables().forEach((name, entries) -> {
            buf.writeUtf(name, 64);
            buf.writeVarInt(entries.size());
            entries.forEach((id, text) -> {
                buf.writeResourceLocation(id);
                buf.writeUtf(text, MAX_JSON);
            });
        });
    }

    public static ItemVariantSyncS2CPacket decode(FriendlyByteBuf buf) {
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

    public static void handle(ItemVariantSyncS2CPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSink.apply(packet.generation)));
        context.setPacketHandled(true);
    }

    @OnlyIn(Dist.CLIENT)
    private static final class ClientSink {
        private static void apply(VariantGeneration data) {
            VariantSyncHandler.onGenerationReceived(data, net.minecraft.client.Minecraft.getInstance().hasSingleplayerServer());
        }
    }
}
