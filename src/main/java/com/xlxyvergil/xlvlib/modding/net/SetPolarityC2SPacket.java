package com.xlxyvergil.xlvlib.modding.net;

import com.xlxyvergil.xlvlib.workbench.menu.TeshinActionContext;

import com.xlxyvergil.xlvlib.modding.ModdingPolarity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Protocol 2. No context-free actions. */
public record SetPolarityC2SPacket(TeshinActionContext context, ResourceLocation group, int index,
                                   int polarityId) {

    /** group 字符串最大长度（字符）。 */
    public static final int MAX_GROUP_LENGTH = 64;
    /** 组内下标最大值（含）。 */
    public static final int MAX_INDEX = 63;

    public SetPolarityC2SPacket {
        java.util.Objects.requireNonNull(context);
        if (group == null) {
            throw new IllegalArgumentException("set polarity packet has null group");
        }
        String encoded = group.toString();
        if (encoded.length() > MAX_GROUP_LENGTH || encoded.isEmpty()) {
            throw new IllegalArgumentException("set polarity packet group too long or empty: " + encoded.length());
        }
        if (index < 0 || index > MAX_INDEX) {
            throw new IllegalArgumentException("set polarity packet index out of range 0..63: " + index);
        }
        if (ModdingPolarity.selectableByNetworkId(polarityId) == null) {
            throw new IllegalArgumentException("set polarity packet polarityId not selectable: " + polarityId);
        }
    }

    public void encode(FriendlyByteBuf buf) {
        TeshinWire.put(context, buf);
        buf.writeUtf(this.group.toString(), MAX_GROUP_LENGTH);
        buf.writeVarInt(this.index);
        buf.writeVarInt(this.polarityId);
    }

    public static SetPolarityC2SPacket decode(FriendlyByteBuf buf) {
        var context = TeshinWire.read(buf, false);
        // 先按宽松上限读字符串，再统一做长度/格式校验并抛 IllegalArgumentException
        String rawGroup = buf.readUtf(MAX_GROUP_LENGTH * 3);
        int index = buf.readVarInt();
        int polarityId = buf.readVarInt();
        if (rawGroup == null || rawGroup.isEmpty() || rawGroup.length() > MAX_GROUP_LENGTH) {
            throw new IllegalArgumentException("set polarity packet has invalid group length");
        }
        ResourceLocation group = ResourceLocation.tryParse(rawGroup);
        if (group == null) {
            throw new IllegalArgumentException("set polarity packet has invalid group id");
        }
        if (index < 0 || index > MAX_INDEX) {
            throw new IllegalArgumentException("set polarity packet index out of range 0..63: " + index);
        }
        if (ModdingPolarity.selectableByNetworkId(polarityId) == null) {
            throw new IllegalArgumentException("set polarity packet polarityId not selectable: " + polarityId);
        }
        return new SetPolarityC2SPacket(context, group, index, polarityId);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        SetPolarityC2SPacket packet = this;
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                // 服务端会重新校验材料/状态并权威裁决
                ModdingServerHandler.paid(player, packet.context(),
                        packet.group(), packet.index(), packet.polarityId());
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
