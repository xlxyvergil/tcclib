package com.xlxyvergil.tcclib.workbench.net;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端 → 客户端：整份出售区列表。
 *
 * <p>出售区是服务端持有的动态列表（无容量上限），没有原版槽位可以借来同步，所以整份发给客户端。
 * 列表变化（放入 / 退回 / 出售 / 打开界面）后各发一次；客户端只把它当只读副本渲染，
 * 物品所有权仍在服务端那份列表上。</p>
 *
 * <p>逐项用 {@link ItemStack#STREAM_CODEC} 编码，会带上完整 NBT（饰品等级 / 变体都在 NBT 里）。
 * 物品只能来自背包 36 格，实际体积远低于上限，所以这里<b>不加</b>人为条数上限。</p>
 *
 * <p>1.21.1 的 NeoForge 没有 1.20.1 那种「单通道 + 编号注册」的网络模型：本载荷自带
 * {@link CustomPacketPayload.Type} 与 {@link StreamCodec}，由 {@code WorkbenchNet#register}
 * 统一登记；与购买包共用同一个协议版本号。</p>
 */
public record ShopSaleListS2CPacket(List<ItemStack> items) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ShopSaleListS2CPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, "shop_sale_list"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ShopSaleListS2CPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public ShopSaleListS2CPacket decode(RegistryFriendlyByteBuf buf) {
                    return ShopSaleListS2CPacket.decode(buf);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, ShopSaleListS2CPacket packet) {
                    packet.encode(buf);
                }
            };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(this.items.size());
        for (ItemStack stack : this.items) {
            ItemStack.STREAM_CODEC.encode(buf, stack);
        }
    }

    public static ShopSaleListS2CPacket decode(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        // 与既有包的写法一致：读到非法的负数长度直接抛异常拒包，不进入后面的读取循环
        if (size < 0) {
            throw new IllegalArgumentException("shop sale list packet has negative size " + size);
        }
        // 不按 size 预分配：伪造的长度不该直接变成一次大块内存申请（真正的上限由缓冲区长度兜住）
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            items.add(ItemStack.STREAM_CODEC.decode(buf));
        }
        return new ShopSaleListS2CPacket(List.copyOf(items));
    }

    /**
     * 1.21.1 的载荷处理器签名是 {@code handle(T, IPayloadContext)}；
     * 默认在 {@code HandlerThread.MAIN} 上执行，等价于旧版 {@code enqueueWork} 之后的状态。
     */
    public static void handle(ShopSaleListS2CPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            // 该包只在客户端投递；这里再判一次物理端，避免专用服务器加载 Screen 相关类。
            if (FMLEnvironment.dist.isClient()) {
                ClientPacketHandler.onSaleList(packet.items());
            }
        });
    }
}
