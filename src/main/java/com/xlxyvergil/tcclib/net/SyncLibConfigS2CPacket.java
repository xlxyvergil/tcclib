package com.xlxyvergil.tcclib.net;

import com.xlxyvergil.tcclib.config.LibConfig;
import com.xlxyvergil.tcclib.util.LibEffectValues;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 服务端 → 客户端：把服务端那份 {@code tcclib-common.toml} 的<b>全文</b>下发给玩家。
 *
 * <p>为什么整份同步，而不是只同步 15 个数值：同步数值要维护一份「两端各自的生效值」两套逻辑，
 * 一旦服务端加了新配置键（注释、新效果、取值范围），客户端就得跟着改包结构。
 * 整份 TOML 传过去、客户端写盘后走同一套 {@code ForgeConfigSpec}，这件事就退化成一个文件复制：
 * 之后两端读配置的代码完全一样，没有「客户端缓存值」这一层。</p>
 *
 * <p>载荷只有一个字符串，编码用 {@code writeUtf(toml, 262144)}：本库配置带注释也只有 2~4 KB，
 * 上限按 Forge 自定义载荷实际可用的余量给足，既防异常包把客户端内存打爆，也不会误伤正常配置。</p>
 */
public final class SyncLibConfigS2CPacket {

    /**
     * TOML 全文的长度上限（字符数），编码与解码两侧用同一个值。
     *
     * <p>选 262144（256 KiB）而不是旧工程里按 spec 序列化的更小值：这里传的是带注释的原文，
     * 注释与空行占的体积比「键值对」大得多，留 256 倍的余量足够任何玩家手写的配置文件。</p>
     */
    private static final int MAX_TOML_LENGTH = 262144;

    /** 配置全文；服务端读到的文件内容，原样保留换行与注释。 */
    private final String toml;

    public SyncLibConfigS2CPacket(@Nullable String toml) {
        this.toml = toml == null ? "" : toml;
    }

    /** 配置全文。 */
    public String toml() {
        return toml;
    }

    /** 写出：单个 UTF 字符串。 */
    public static void encode(SyncLibConfigS2CPacket packet, FriendlyByteBuf buf) {
        buf.writeUtf(packet.toml, MAX_TOML_LENGTH);
    }

    /** 读入：长度由 {@code readUtf} 自己按 {@link #MAX_TOML_LENGTH} 校验，超长直接抛异常由网络层丢弃。 */
    public static SyncLibConfigS2CPacket decode(FriendlyByteBuf buf) {
        return new SyncLibConfigS2CPacket(buf.readUtf(MAX_TOML_LENGTH));
    }

    /**
     * 处理：<b>必须</b> {@code enqueueWork} 后立刻 {@code setPacketHandled(true)}。
     *
     * <p>写盘、重载配置、重放属性修饰符都要碰文件与客户端世界状态，只能在客户端主线程做；
     * 网络线程只负责把包交给 {@code enqueueWork}。</p>
     */
    public static void handle(SyncLibConfigS2CPacket packet, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
            () -> () -> ClientSink.accept(packet.toml)));
        ctx.setPacketHandled(true);
    }

    /**
     * 客户端分支的类加载隔离：只有 {@link DistExecutor} 判定为物理客户端时才会解析本类，
     * 独立服务端的类加载器不会去链接 {@link Minecraft} / {@link LocalPlayer}。
     */
    private static final class ClientSink {

        private ClientSink() {
        }

        private static void accept(@Nullable String toml) {
            // 写盘失败时 applySynced 返回 false 并保留本地配置，此时数值没变，不必重放修饰符
            if (!LibConfig.applySynced(toml)) {
                return;
            }
            refreshLocalPlayerModifiers();
        }

        /**
         * 用刚写进 spec 的新数值重建本地玩家身上本库效果的属性修饰符。
         *
         * <p>必须手动重放：效果修饰符只在「施加 / 等级变化」时写入，
         * {@code acceptConfig} 改了配置值也不会去动已经挂在玩家身上的修饰符，
         * 不重放的话本局会一直用进服那一刻的旧数值。效果的
         * {@code addAttributeModifiers} 会先按 UUID 移除旧修饰符再按新值重建，不会叠加。</p>
         */
        private static void refreshLocalPlayerModifiers() {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) {
                // 说明玩家已经离开世界（断开 / 退主菜单 / 被踢），而不是"登录早期"：
                // 服务端在 PlayerLoggedInEvent 发包，一定晚于 join game，正常进服时 player 必然已就位。
                // 这里为 null 只可能是包里还在队列里、主线程执行前 clearLevel() 已经把 player 置空了。
                // 此时没有"玩家身上的效果"需要重放，跳过是正确行为：配置已写进 spec，
                // tooltip 立刻正确，效果下次被施加时自然读到新值。
                return;
            }
            List<MobEffectInstance> active = new ArrayList<>(player.getActiveEffects());
            for (MobEffectInstance instance : active) {
                if (instance == null || !LibEffectValues.isLibEffect(instance.getEffect())) {
                    continue;
                }
                instance.getEffect().addAttributeModifiers(player, player.getAttributes(), instance.getAmplifier());
            }
        }
    }
}
