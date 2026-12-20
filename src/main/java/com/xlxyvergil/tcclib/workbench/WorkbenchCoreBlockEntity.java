package com.xlxyvergil.tcclib.workbench;

import com.xlxyvergil.tcclib.currency.EndoLedger;
import com.xlxyvergil.tcclib.registry.LibContent;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 泰辛工作台的方块实体。
 *
 * <p>原本只给顶部自旋核心当渲染锚点；现在多存一样东西：玩家在「出售」页卖掉改装件换到的内融核心。
 * 池是<b>这个方块自己</b>的一份 long，不进 SavedData、不做全服共享——拆掉方块时由
 * {@code TeshinWorkbenchBlock#playerDestroy} 把池写进掉落的方块物品，重新放置后原样回来。</p>
 *
 * <p>不覆写 {@code getUpdateTag} / {@code getUpdatePacket}：池的变化量小、只在界面里看，
 * 走菜单的数据槽同步即可，没必要为它往区块包里塞 NBT。</p>
 */
public class WorkbenchCoreBlockEntity extends BlockEntity {

    /** 存档键。旧存档里这个键是 int tag，这里按 long 读，读不到就是 0（不写迁移代码）。 */
    public static final String POOL_TAG = "tcclib_fusion_pool";

    /** 内部池（0.3.0 起由 {@link EndoLedger} 记账）：入池走 {@link #addPool}，出池走 {@link #consumePool}。 */
    private final EndoLedger endoLedger = new EndoLedger(this::setChanged);

    public WorkbenchCoreBlockEntity(BlockPos pos, BlockState state) {
        super(LibContent.TESHIN_WORKBENCH_BE.get(), pos, state);
    }

    public long getPool() {
        return this.endoLedger.balance();
    }

    /**
     * 累加池，饱和到 {@link Long#MAX_VALUE}；返回实际接受的量。
     *
     * <p>返回「实际接受量」而不是「加完之后的池」，是为了让调用方（出售事务）能按真实入池量反馈，
     * 池顶到上限时不会告诉玩家多拿了其实没进池的核心。</p>
     */
    public long addPool(long amount) {
        return this.endoLedger.deposit(amount);
    }

    /**
     * 扣池：不足返回 false 且<b>什么都不改</b>；成功时 {@code setChanged()} 并返回 true。
     *
     * <p>这条方法是池唯一的出口（强化页的「升级」走它）。刻意不把
     * {@link #addPool(long)} 改成「支持负数」：入池那条路径的饱和、返回值语义都是围绕「只进」写的，
     * 混进负数会让「池顶到上限时整单拒绝」这类判断失去意义。</p>
     *
     * <p>先校验、后扣减，中间没有可能失败的步骤，所以调用方拿到 true 之后就不用再担心
     * 「池扣了但物品没改」——顺序由调用方保证（{@code ShopUpgradeHandler}）。</p>
     */
    public boolean consumePool(long amount) {
        return this.endoLedger.withdraw(amount);
    }

    /** 返还（等价于入账），返回实际接受量。 */
    public long refundPool(long amount) {
        return this.endoLedger.refund(amount);
    }

    /** 账本只读视图（供事务代码查余额 / 记账）。 */
    public EndoLedger endoLedger() {
        return this.endoLedger;
    }

    // 1.21.1 的 BlockEntity 把存档读写拆成带 HolderLookup.Provider 的 *Additional 方法，
    // 调用顺序由基类保证（先 super，再读本模组自己的键）。

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putLong(POOL_TAG, this.endoLedger.balance());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        // 旧存档的池是 int tag；这里只认 long，读不到就按 0（用户明确不要 IntTag 兼容分支）。
        this.endoLedger.setSilently(tag.getLong(POOL_TAG));
    }

    // 渲染包围盒不再由 BlockEntity 暴露（1.21.1 改由渲染器提供，见 SpinningCoreRenderer#getRenderBoundingBox）。

    // Photon 特效生命周期：方块拆除 / 区块卸载时清场，避免孤儿粒子。
    // client-only 类只在物理客户端分支触达（JVM 惰性解析），专用服务器不加载。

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
        if (this.level != null && this.level.isClientSide
                && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            com.xlxyvergil.tcclib.client.fx.LibFxTickers.stop(this.worldPosition);
        }
    }
}
