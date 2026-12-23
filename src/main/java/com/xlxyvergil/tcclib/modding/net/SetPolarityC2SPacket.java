package com.xlxyvergil.tcclib.modding.net;

import com.xlxyvergil.tcclib.modding.ModdingPolarity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 → 服务端（包 id 1）：请求把当前泰辛商店菜单里武器的某个空槽设置为指定极性。
 *
 * <p>只表达意图，不带武器/等级/成本/材料数/NBT。字段约束在 encode 侧由规范构造器保证、在 decode 侧再次校验：</p>
 * <ul>
 *   <li>{@code requestId} ≥ 0、{@code containerId} ≥ 0；</li>
 *   <li>{@code group}：UTF 字符串长度 ≤ 64，且可解析为 {@link ResourceLocation}；</li>
 *   <li>{@code index}：0..63（TCCLib 槽组单组上限）；</li>
 *   <li>{@code polarityId}：1..6（{@link ModdingPolarity#selectableByNetworkId(int)}，永不允许 0=none 写入）。</li>
 * </ul>
 * 任一项非法时 decode 抛 {@link IllegalArgumentException} 丢包，不进入处理器。
 *
 * @param requestId   客户端请求序号（≥0）
 * @param containerId 客户端认为当前打开的菜单 id（≥0）
 * @param group       目标槽组 id（如 {@code tcclib:normal} / {@code tcc:special} / {@code tcc:arcane}）
 * @param index       目标槽在组内下标（0..63）
 * @param polarityId  目标极性网络数值（1..6）
 */
public record SetPolarityC2SPacket(int requestId, int containerId, ResourceLocation group, int index,
                                   int polarityId) {

    /** group 字符串最大长度（字符）。 */
    public static final int MAX_GROUP_LENGTH = 64;
    /** 组内下标最大值（含）。 */
    public static final int MAX_INDEX = 63;

    public SetPolarityC2SPacket {
        if (requestId < 0) {
            throw new IllegalArgumentException("set polarity packet has negative requestId " + requestId);
        }
        if (containerId < 0) {
            throw new IllegalArgumentException("set polarity packet has negative containerId " + containerId);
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

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.requestId);
        buf.writeVarInt(this.containerId);
        buf.writeUtf(this.group.toString(), MAX_GROUP_LENGTH);
        buf.writeVarInt(this.index);
        buf.writeVarInt(this.polarityId);
    }

    public static SetPolarityC2SPacket decode(FriendlyByteBuf buf) {
        int requestId = buf.readVarInt();
        int containerId = buf.readVarInt();
        // 先按宽松上限读字符串，再统一做长度/格式校验并抛 IllegalArgumentException
        String rawGroup = buf.readUtf(MAX_GROUP_LENGTH * 3);
        int index = buf.readVarInt();
        int polarityId = buf.readVarInt();
        if (requestId < 0 || containerId < 0) {
            throw new IllegalArgumentException("set polarity packet has negative id field");
        }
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
        return new SetPolarityC2SPacket(requestId, containerId, group, index, polarityId);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        SetPolarityC2SPacket packet = this;
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                // 骨架阶段：处理器为空实现（TODO C2）；服务端仍会重新校验占用/材料/状态
                ModdingServerHandler.handleSetPolarity(player, packet.requestId(), packet.containerId(),
                        packet.group(), packet.index(), packet.polarityId());
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
