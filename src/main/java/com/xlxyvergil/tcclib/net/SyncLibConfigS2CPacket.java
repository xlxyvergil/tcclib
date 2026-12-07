package com.xlxyvergil.tcclib.net;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.config.LibConfig;
import com.xlxyvergil.tcclib.util.LibEffectValues;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;

/**
 * 服务端 → 客户端：整份 {@code tcclib-common.toml} 全文。
 *
 * <p>客户端收到后先 {@link LibConfig#applySynced(String)} 让本地 spec 与服务端一致，
 * 再重施一遍玩家身上本库效果的属性修饰符（配置变了，已有效果实例的修饰符不会自己重算）。</p>
 *
 * <p><b>1.21.1 迁移</b>：旧版 Forge 的「单通道 + 上下文入队」整套换成
 * {@link CustomPacketPayload} + {@link StreamCodec}；{@code PayloadRegistrar} 默认就把处理器包在
 * 主线程执行（{@code HandlerThread.MAIN}），所以这里不再自己 enqueueWork 到主线程。
 * 按物理端分发的工具类也随 Forge 一起消失，客户端专属代码收在同包的 {@code ClientSink} 里——
 * 它在服务端永远不会被初始化，因此 {@code net.minecraft.client.*} 的引用不会在专用服务端爆炸。</p>
 */
public record SyncLibConfigS2CPacket(String toml) implements CustomPacketPayload {

    /** TOML 文本长度上限，防止异常数据导致解码越界。 */
    private static final int MAX_TOML_LENGTH = 262144;

    public static final CustomPacketPayload.Type<SyncLibConfigS2CPacket> TYPE =
        new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, "sync_lib_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncLibConfigS2CPacket> STREAM_CODEC =
        new StreamCodec<>() {
            @Override
            public SyncLibConfigS2CPacket decode(RegistryFriendlyByteBuf buf) {
                return new SyncLibConfigS2CPacket(buf.readUtf(MAX_TOML_LENGTH));
            }

            @Override
            public void encode(RegistryFriendlyByteBuf buf, SyncLibConfigS2CPacket packet) {
                buf.writeUtf(packet.toml(), MAX_TOML_LENGTH);
            }
        };

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /**
     * 包处理入口，注册时挂成 {@code playToClient}，只有客户端会收到这个包。
     */
    public static void handle(SyncLibConfigS2CPacket packet, IPayloadContext context) {
        ClientSink.accept(packet.toml());
    }

    /**
     * 客户端侧的实际动作。
     *
     * <p>单独成类而不是写在方法里的 lambda：语义上等价于旧工程的
     * 旧版的「仅在客户端执行」包装，把 {@code net.minecraft.client.*}
     * 的引用全压在一个服务端永不初始化的内部类里。</p>
     */
    private static final class ClientSink {

        private ClientSink() {
        }

        static void accept(String toml) {
            // applySynced 返回 false 有两种情况：应用失败（本地配置保持原样），或正文与已应用的一致而幂等跳过。
            // 两种情况下数值都没变，不需要重放修饰符。
            if (!LibConfig.applySynced(toml)) {
                return;
            }
            refreshLocalPlayerModifiers();
        }

        /** 按新配置重施玩家身上本库效果的属性修饰符（效果的 addAttributeModifiers 会先移除同 id 旧值）。 */
        private static void refreshLocalPlayerModifiers() {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) {
                return;
            }
            for (MobEffectInstance instance : new ArrayList<>(player.getActiveEffects())) {
                if (instance == null || !LibEffectValues.isLibEffect(instance.getEffect())) {
                    continue;
                }
                instance.getEffect().value()
                    .addAttributeModifiers(player.getAttributes(), instance.getAmplifier());
            }
        }
    }
}
