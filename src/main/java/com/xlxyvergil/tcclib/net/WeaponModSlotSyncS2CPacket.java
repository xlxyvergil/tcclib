package com.xlxyvergil.tcclib.net;

import com.xlxyvergil.tcclib.weapon.WeaponModSlotData;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 服务端 → 客户端：下发当前有效的数据包槽组定义层（id → 规范 JSON 文本）。空表也发送，用于
 * {@code /reload} 移除全部自定义槽组时清空客户端旧定义。客户端只替换数据包层，内置普通槽仍保留。
 */
public final class WeaponModSlotSyncS2CPacket {

    public static final int MAX_JSON = 16_384;
    public static final int MAX_ENTRIES = 256;

    private final Map<ResourceLocation, String> rawById;

    public WeaponModSlotSyncS2CPacket(Map<ResourceLocation, String> rawById) {
        this.rawById = Collections.unmodifiableMap(new LinkedHashMap<>(rawById == null ? Map.of() : rawById));
    }

    public Map<ResourceLocation, String> rawById() {
        return rawById;
    }

    public static void encode(WeaponModSlotSyncS2CPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.rawById.size());
        for (Map.Entry<ResourceLocation, String> entry : packet.rawById.entrySet()) {
            buf.writeResourceLocation(entry.getKey());
            buf.writeUtf(entry.getValue(), MAX_JSON);
        }
    }

    public static WeaponModSlotSyncS2CPacket decode(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_ENTRIES) {
            throw new DecoderException("武器改装槽组同步包条目数非法：" + count + "（上限 " + MAX_ENTRIES + "）");
        }
        Map<ResourceLocation, String> raw = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            ResourceLocation id = buf.readResourceLocation();
            String json = buf.readUtf(MAX_JSON);
            if (raw.put(id, json) != null) {
                throw new DecoderException("武器改装槽组同步包出现重复 id：" + id);
            }
        }
        return new WeaponModSlotSyncS2CPacket(raw);
    }

    public static void handle(WeaponModSlotSyncS2CPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSink.apply(packet.rawById)));
        context.setPacketHandled(true);
    }

    @OnlyIn(Dist.CLIENT)
    private static final class ClientSink {
        private ClientSink() {
        }

        private static void apply(Map<ResourceLocation, String> rawById) {
            WeaponModSlotData.applySynced(rawById);
        }
    }
}
