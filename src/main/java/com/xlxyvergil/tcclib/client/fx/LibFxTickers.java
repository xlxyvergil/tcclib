package com.xlxyvergil.tcclib.client.fx;

import com.xlxyvergil.tcclib.workbench.RivenWorkbenchBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;

/**
 * 客户端 ticker / 卸载钩子的唯一入口 —— common 侧（方块 / 方块实体）只在
 * {@code level.isClientSide} 分支内引用本类（JVM 惰性解析：服务端不执行该分支
 * 就不会加载本类），卸载钩子另经 {@code DistExecutor.unsafeRunWhenOn} 双保险，
 * 专用服务器永远不会静态触达 Photon 客户端类。
 *
 * <p>自转方向与 BER 注册逐字一致：裂罅 -1.0F、泰辛 +1.0F
 * （见 {@code LibWorkbenchClient.onRegisterRenderers}）。</p>
 */
public final class LibFxTickers {

    private LibFxTickers() {
    }

    /** 泰辛工作台客户端 ticker：常驻 ambient，无转换态。 */
    public static <T extends BlockEntity> BlockEntityTicker<T> teshin() {
        return (level, pos, state, be) -> WorkbenchPhotonEffects.clientTick(level, pos, false, false, 1.0F);
    }

    /** 裂罅工作台客户端 ticker：ACTIVE 方块状态驱动 converting 叠加层。 */
    public static <T extends BlockEntity> BlockEntityTicker<T> riven() {
        return (level, pos, state, be) -> WorkbenchPhotonEffects.clientTick(
                level, pos, true, state.getValue(RivenWorkbenchBlock.ACTIVE), -1.0F);
    }

    /** 方块拆除 / 区块卸载：清掉该坐标的全部活动效果，避免孤儿粒子。 */
    public static void stop(BlockPos pos) {
        WorkbenchPhotonEffects.stopAll(pos);
    }
}
