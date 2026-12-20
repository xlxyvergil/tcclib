package com.xlxyvergil.tcclib.workbench;

import com.xlxyvergil.tcclib.client.fx.LibFxTickers;
import com.xlxyvergil.tcclib.registry.LibContent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import javax.annotation.Nullable;
import java.util.List;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 泰辛工作台：方块本体、顶部自旋核心的渲染锚点，右键打开泰辛商店。
 *
 * <p>视觉特效全部交给 Photon（{@code client.fx.WorkbenchPhotonEffects}）：
 * 旧的 RING/SPARK dust 粒子 animateTick 已删除，客户端 ticker 每 tick 驱动
 * 四柱能量流 / 光刃环 / 星火 / 卫星拖尾。</p>
 *
 * <p>商店链路：{@code TeshinWorkbenchBlock#use} → {@code TeshinShopMenuProvider} →
 * {@code teshin_shop} 菜单（{@code LibContent.TESHIN_SHOP}）→ 客户端 {@code TeshinShopScreen}；
 * 下单走 {@code network.ShopBuyC2SPacket}，服务端在 {@code ShopPurchaseHandler} 里扣货币发改装件。</p>
 */
public class TeshinWorkbenchBlock extends Block implements EntityBlock {

    public TeshinWorkbenchBlock(Properties properties) {
        super(properties);
    }


    /**
     * 右键入口：打开泰辛商店。
     *
     * <p>方块坐标随开界面包一起下发（{@code NetworkHooks.openScreen(player, provider, pos)} 的
     * 第三参），菜单里只用它做 {@code stillValid} 校验；服务端不保存任何商店状态。
     * 潜行右键保持 PASS，方便叠方块。</p>
     */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (player.isSecondaryUseActive()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            net.minecraftforge.network.NetworkHooks.openScreen(serverPlayer,
                    new com.xlxyvergil.tcclib.workbench.menu.TeshinShopMenuProvider(pos), pos);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    /**
     * 客户端 Photon ticker：常驻 ambient（四柱能量流/光刃环/星火/卫星拖尾）。
     * 服务端返回 null；client-only 类只在 isClientSide 分支触达，专用服务器不加载。
     */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                 BlockEntityType<T> type) {
        if (level.isClientSide && type == LibContent.TESHIN_WORKBENCH_BE.get()) {
            // 仅客户端分支触达 client-only 类（JVM 惰性解析：服务端不执行此行即不加载）
            return LibFxTickers.teshin();
        }
        return null;
    }

    /** 只用于给顶部自旋核心提供渲染锚点。 */
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WorkbenchCoreBlockEntity(pos, state);
    }

    /**
     * 原版掉落链一律不给东西：方块内容由 {@link #playerDestroy} 装进方块物品弹出，
     * 两边都掉就会复制。{@code BlockBehaviour.BlockStateBase#getDrops} 会转发到这里。
     *
     * <p>与裂罅工作台（{@code RivenWorkbenchBlock}）保持同一套分区原则：只有一个出口。</p>
     */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of();
    }

    /**
     * 玩家用正确工具挖掘时才掉方块物品；创造模式不产生掉落物。
     *
     * <p>池只活在这个方块实体的 NBT 里（{@code tcc_fusion_pool}），没有第二份存储：
     * 不在这里把它写进方块物品，拆掉就等于销毁玩家攒下的内融核心。
     * 写进物品后，原版 {@code BlockItem} 放置时会带着 {@code BlockEntityTag} 调
     * {@code BlockEntity#load}，池随之回到新方块。</p>
     */
    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                              @Nullable BlockEntity blockEntity, ItemStack tool) {
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
        if (player.isCreative()) {
            return;
        }
        if (blockEntity instanceof WorkbenchCoreBlockEntity core) {
            ItemStack drop = new ItemStack(this.asItem());
            core.saveToItem(drop);
            popResource(level, pos, drop);
        }
    }

    /** 创造模式中键：同样带上池。 */
    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, BlockGetter level, BlockPos pos,
                                       Player player) {
        ItemStack stack = super.getCloneItemStack(state, target, level, pos, player);
        if (level.getBlockEntity(pos) instanceof WorkbenchCoreBlockEntity core) {
            core.saveToItem(stack);
        }
        return stack;
    }
}
