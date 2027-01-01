package com.xlxyvergil.xlvlib.modding.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.modding.ModdingPolarity;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinActionContext;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Protocol 2. No context-free actions. Client → server: set the polarity of one slot on the current Teshin page. */
public record SetPolarityC2SPacket(TeshinActionContext context, ResourceLocation group, int index,
                                   int polarityId) implements CustomPacketPayload {

    /** group 字符串最大长度（字符）。 */
    public static final int MAX_GROUP_LENGTH = 64;
    /** 组内下标最大值（含）。 */
    public static final int MAX_INDEX = 63;

    /** 载荷类型 id：{@code xlvlib:modding_set_polarity}。 */
    public static final CustomPacketPayload.Type<SetPolarityC2SPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "modding_set_polarity"));

    /** 网络编解码：委托本类的 encode/decode，字段校验语义与旧通道一致。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, SetPolarityC2SPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public SetPolarityC2SPacket decode(RegistryFriendlyByteBuf buf) {
                    return SetPolarityC2SPacket.decode(buf);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, SetPolarityC2SPacket packet) {
                    packet.encode(buf);
                }
            };

    public SetPolarityC2SPacket {
        if (context == null) {
            throw new IllegalArgumentException("set polarity packet has null context");
        }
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

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        TeshinWire.put(context, buf);
        buf.writeUtf(this.group.toString(), MAX_GROUP_LENGTH);
        buf.writeVarInt(this.index);
        buf.writeVarInt(this.polarityId);
    }

    public static SetPolarityC2SPacket decode(RegistryFriendlyByteBuf buf) {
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

    /**
     * 服务端载荷处理器：在服务端主线程执行，只接受服务端玩家，随后交给权威事务
     * {@link ModdingServerHandler#paid} 重新校验材料/状态并回传终态结果。
     */
    public static void handle(SetPolarityC2SPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ModdingServerHandler.paid(player, packet.context(), packet.group(), packet.index(),
                        packet.polarityId());
            }
        });
    }
}
