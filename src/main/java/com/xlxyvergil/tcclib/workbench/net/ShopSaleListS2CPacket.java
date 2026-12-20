package com.xlxyvergil.tcclib.workbench.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 服务端 → 客户端：整份出售区列表。
 *
 * <p>出售区是服务端持有的动态列表（无容量上限），没有原版槽位可以借来同步，所以整份发给客户端。
 * 列表变化（放入 / 退回 / 出售 / 打开界面）后各发一次；客户端只把它当只读副本渲染，
 * 物品所有权仍在服务端那份列表上。</p>
 *
 * <p>用 {@link FriendlyByteBuf#writeItem(ItemStack)} 逐项编码，会带上完整 NBT（改装件等级 / 变体都在 NBT 里）。
 * 物品只能来自背包 36 格，实际体积远低于上限，所以这里<b>不加</b>人为条数上限。</p>
 */
public record ShopSaleListS2CPacket(List<ItemStack> items) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.items.size());
        for (ItemStack stack : this.items) {
            buf.writeItem(stack);
        }
    }

    public static ShopSaleListS2CPacket decode(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        // 与既有包的写法一致：读到非法的负数长度直接抛异常拒包，不进入后面的读取循环
        if (size < 0) {
            throw new IllegalArgumentException("shop sale list packet has negative size " + size);
        }
        // 不按 size 预分配：伪造的长度不该直接变成一次大块内存申请（真正的上限由缓冲区长度兜住）
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            items.add(buf.readItem());
        }
        return new ShopSaleListS2CPacket(items);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ShopSaleListS2CPacket packet = this;
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.onSaleList(packet.items()))
        );
        ctx.get().setPacketHandled(true);
    }
}
