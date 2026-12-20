package com.xlxyvergil.tcclib.workbench;

import com.xlxyvergil.tcclib.registry.LibContent;

import com.xlxyvergil.tcclib.client.fx.LibFxTickers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 裂罅工作台方块：9 格共享转换材料 + 共享赤毒（整数），挖下来时方块物品携带全部内容。
 *
 * <p>掉落模型的分区规则：
 * <ul>
 *     <li><b>菜单本地槽</b>（玩家自己放进去的那一个裂罅）由 {@code Menu.removed} 归还，与方块内容无关；</li>
 *     <li><b>方块实体内容</b>（9 格转换输入 + 赤毒）只有 {@link #playerDestroy} 一个出口，
 *     装进带 {@code BlockEntityTag} 的方块物品后弹出；</li>
 *     <li>{@link #getDrops} 返回空列表，原版掉落链不再产出任何东西，避免与上面的掉落重复。</li>
 * </ul>
 */
public class RivenWorkbenchBlock extends Block implements EntityBlock {

    /** 正面朝向：供悬浮倒三角决定自转轴，模型本身是中心对称的，四个朝向共用一份模型。 */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    /**
     * 是否正在转换（赤毒转换进行中）。
     *
     * <p>这个状态放在**方块状态**里而不是只放在方块实体里：方块状态由原版自动同步给客户端，
     * 渲染器、粒子、音效都能直接读到它，不必依赖方块实体数据包 —— 通用机械那类机器也是用
     * {@code active} 方块状态驱动模型与特效的。</p>
     */
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    public RivenWorkbenchBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(ACTIVE, Boolean.FALSE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ACTIVE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(ACTIVE, Boolean.FALSE);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }



    /**
     * 旧 RING/EMBER dust 粒子已全部删除（视觉改由 Photon 承担，见
     * {@code client.fx.WorkbenchPhotonEffects}）。这里只保留转换中的低频嗡鸣。
     */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(ACTIVE)) {
            return;
        }
        // 低频嗡鸣：每 3 秒一次，音量压得很低，只在工作站附近听得到。
        if (level.getGameTime() % 60L == 0L) {
            level.playLocalSound(pos.getX() + 0.5D, pos.getY() + 0.9D, pos.getZ() + 0.5D,
                    SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 0.45F, 1.35F, false);
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RivenWorkbenchBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                 BlockEntityType<T> type) {
        if (type != LibContent.RIVEN_WORKBENCH_BE.get()) {
            return null;
        }
        // 客户端：Photon 特效 ticker（ACTIVE 方块状态驱动 converting 叠加层）。
        // client-only 类只在 isClientSide 分支触达，专用服务器不加载。
        if (level.isClientSide) {
            // 仅客户端分支触达 client-only 类（JVM 惰性解析：服务端不执行此行即不加载）
            return LibFxTickers.riven();
        }
        return (tickLevel, pos, tickState, blockEntity) -> {
            if (blockEntity instanceof RivenWorkbenchBlockEntity workbench) {
                RivenWorkbenchBlockEntity.serverTick(tickLevel, pos, tickState, workbench);
            }
        };
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack heldStack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.isSecondaryUseActive()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof RivenWorkbenchBlockEntity workbench) {
            net.minecraft.world.MenuProvider provider = new net.minecraft.world.SimpleMenuProvider(
                    (id, inventory, p) -> new com.xlxyvergil.tcclib.workbench.menu.RivenWorkbenchMenu(id, inventory, pos),
                    workbench.getDisplayName());
            serverPlayer.openMenu(provider, pos);
            return ItemInteractionResult.CONSUME;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /**
     * 原版掉落链一律不给东西：方块内容由 {@link #playerDestroy} 装进方块物品弹出，
     * 两边都掉就会复制。{@code BlockBehaviour.BlockStateBase#getDrops} 会转发到这里。
     */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of();
    }

    /**
     * 方块内容的唯一权威出口 —— 分区原则：
     * <ul>
     *     <li>菜单本地槽（玩家放进去的裂罅）由 {@code Menu.removed} 回收，这里不碰；</li>
     *     <li>方块实体的 9 格输入 + 赤毒只在这里一次性交给方块物品，其它破坏路径（玩家正常挖掘、
     *     爆炸、创造模式、{@code /setblock}、结构方块）都不再单独掉落；</li>
     *     <li>因此不存在「两边都碰同一份数据」的复制窗口。</li>
     * </ul>
     */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
    }

    /** 玩家用正确工具挖掘时才掉方块物品；创造模式不产生掉落物。 */
    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                              @Nullable BlockEntity blockEntity, ItemStack tool) {
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
        if (player.isCreative()) {
            return;
        }
        if (blockEntity instanceof RivenWorkbenchBlockEntity workbench) {
            ItemStack drop = new ItemStack(this.asItem());
            workbench.saveToItem(drop, level.registryAccess());
            popResource(level, pos, drop);
        }
    }

    /** 创造模式中键：同样带上赤毒与输入格。 */
    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        ItemStack stack = super.getCloneItemStack(level, pos, state);
        if (level.getBlockEntity(pos) instanceof RivenWorkbenchBlockEntity workbench) {
            workbench.saveToItem(stack, level.registryAccess());
        }
        return stack;
    }
}
