package com.xlxyvergil.tcclib.net;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.weapon.WeaponModSlotData;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 服务端 → 客户端：下发当前有效的数据包槽组定义层（id → 规范 JSON 文本）。空表也发送，用于
 * {@code /reload} 移除全部自定义槽组时清空客户端旧定义。客户端只替换数据包层，内置普通槽仍保留。
 */
public final class WeaponModSlotSyncS2CPacket implements CustomPacketPayload {

    public static final int MAX_JSON = 16_384;
    public static final int MAX_ENTRIES = 256;

    public static final Type<WeaponModSlotSyncS2CPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, "sync_weapon_mod_slots"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WeaponModSlotSyncS2CPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public WeaponModSlotSyncS2CPacket decode(final RegistryFriendlyByteBuf buffer) {
                    final int count = buffer.readVarInt();
                    if (count < 0 || count > MAX_ENTRIES) {
                        throw new DecoderException("武器改装槽组同步包条目数非法：" + count + "（上限 " + MAX_ENTRIES + "）");
                    }
                    final Map<ResourceLocation, String> raw = new LinkedHashMap<>();
                    for (int i = 0; i < count; i++) {
                        final ResourceLocation id = buffer.readResourceLocation();
                        final String json = buffer.readUtf(MAX_JSON);
                        if (raw.put(id, json) != null) {
                            throw new DecoderException("武器改装槽组同步包出现重复 id：" + id);
                        }
                    }
                    return new WeaponModSlotSyncS2CPacket(raw);
                }

                @Override
                public void encode(final RegistryFriendlyByteBuf buffer, final WeaponModSlotSyncS2CPacket packet) {
                    buffer.writeVarInt(packet.rawById.size());
                    for (Map.Entry<ResourceLocation, String> entry : packet.rawById.entrySet()) {
                        buffer.writeResourceLocation(entry.getKey());
                        buffer.writeUtf(entry.getValue(), MAX_JSON);
                    }
                }
            };

    private final Map<ResourceLocation, String> rawById;

    public WeaponModSlotSyncS2CPacket(Map<ResourceLocation, String> rawById) {
        this.rawById = Collections.unmodifiableMap(new LinkedHashMap<>(rawById == null ? Map.of() : rawById));
    }

    public Map<ResourceLocation, String> rawById() {
        return rawById;
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(final WeaponModSlotSyncS2CPacket packet, final IPayloadContext context) {
        WeaponModSlotData.applySynced(packet.rawById);
    }
}
