package com.xlxyvergil.tcclib.workbench;

import com.xlxyvergil.tcclib.currency.EndoLedger;
import com.xlxyvergil.tcclib.registry.LibContent;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 泰辛工作台的方块实体：顶部自旋核心渲染锚点 + 内融核心池（{@link EndoLedger}）。
 *
 * <p>池是这个方块自己的一份 long，不进 SavedData、不做全服共享；拆掉方块时由
 * {@code TeshinWorkbenchBlock#playerDestroy} 把池写进掉落的方块物品，重新放置后原样回来。
 * 增减 / 封顶 / 扣除 / 返还全部委托给库的 {@link EndoLedger}。</p>
 */
public class WorkbenchCoreBlockEntity extends BlockEntity {

    /** 存档键 {@code tcclib_fusion_pool}。 */
    public static final String POOL_TAG = "tcclib_fusion_pool";

    /** 内融核心账本：余额恒在 [0, Long.MAX_VALUE]，任何变更 setChanged。 */
    private final EndoLedger endoLedger = new EndoLedger(this::setChanged);

    public WorkbenchCoreBlockEntity(BlockPos pos, BlockState state) {
        super(LibContent.TESHIN_WORKBENCH_BE.get(), pos, state);
    }

    /** 内融核心池余额。 */
    public long getPool() {
        return this.endoLedger.balance();
    }

    /** 入池（封顶到 Long.MAX_VALUE），返回实际接受量。 */
    public long addPool(long amount) {
        return this.endoLedger.deposit(amount);
    }

    /** 出池（不足返回 false 且不修改）。 */
    public boolean consumePool(long amount) {
        return this.endoLedger.withdraw(amount);
    }

    /** 返还入池，返回实际接受量。 */
    public long refundPool(long amount) {
        return this.endoLedger.refund(amount);
    }

    /** 账本本身（公共货币 API）。 */
    public EndoLedger endoLedger() {
        return this.endoLedger;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putLong(POOL_TAG, this.endoLedger.balance());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        this.endoLedger.setSilently(tag.getLong(POOL_TAG));
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(this.worldPosition).inflate(0.5D).expandTowards(0.0D, 1.7D, 0.0D);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        stopClientFx();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        stopClientFx();
    }

    private void stopClientFx() {
        if (this.level != null && this.level.isClientSide) {
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> com.xlxyvergil.tcclib.client.fx.LibFxTickers.stop(this.worldPosition));
        }
    }
}
