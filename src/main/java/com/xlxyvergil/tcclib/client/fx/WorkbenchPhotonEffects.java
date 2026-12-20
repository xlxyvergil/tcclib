package com.xlxyvergil.tcclib.client.fx;

import com.lowdragmc.photon.client.fx.FX;
import com.lowdragmc.photon.client.fx.FXHelper;
import com.lowdragmc.photon.client.fx.FXRuntime;
import com.lowdragmc.photon.client.fx.IEffectExecutor;
import com.lowdragmc.photon.client.gameobject.IFXObject;
import com.lowdragmc.photon.client.gameobject.emitter.beam.BeamEmitter;
import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.client.workbench.WorkbenchCoreMath;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

/**
 * 两台工作台 Photon 特效的运行时绑定 —— 效果本体全部来自 .fx 资源
 * （{@link LibFxAssets} 生成默认值，{@code /photon_editor} 调参导出后重启生效）。
 *
 * <h3>分层与生命周期</h3>
 * <ul>
 *   <li><b>ambient</b>（成型常驻）：四角光束、泰辛符文星火 ——
 *       幂等 {@code ensureAmbient}，由客户端 BlockEntityTicker 每 tick 驱动；
 *       泰辛主环 / 卫星轨道路线环是 BER 几何细线环（{@code SpinningCoreRenderer}），不在本类；</li>
 *   <li><b>converting</b>（裂罅 ACTIVE=true 叠加）：中心深色光柱 + 间歇盘旋拖尾 + 光束换成加粗版；
 *       ACTIVE 翻回 false 时 {@code stopConverting}，只拆叠加层、保留 ambient；</li>
 *   <li>方块拆除 / 区块卸载（BE setRemoved / onChunkUnloaded）→ {@link #stopAll} 清场，
 *       超出渲染范围同样停，避免孤儿粒子。</li>
 * </ul>
 *
 * <h3>卫星轨道路线环</h3>
 * <p>路线环已改由 BER（{@code SpinningCoreRenderer}）用几何细线直接绘制：
 * 半径 = {@link WorkbenchCoreMath#ORBIT_RADIUS}、高度 = {@link WorkbenchCoreMath#coreY}，
 * 与卫星立方体同一份公式，天然逐帧同步；本类不再管理任何环类发射器。</p>
 *
 * <p>全部发射器 looping=true：生命周期由本类 destroy 管理（destroy(false) 让残粒
 * 自然消散），不依赖 xlvb 的 keepAlive 续命 —— 那种写法对 ParticleEmitter.reset()
 * 是否清粒子有版本敏感性，这里绕开。</p>
 *
 * <h3>Photon 2.x 适配</h3>
 * <p>{@code IEffect} 更名 {@link IEffectExecutor}；{@code emmit} 用正名 {@code emit}；
 * {@code FX.getMainFX()} → {@code getFxData()}。其余加载/定位/生命周期手法与 1.20.1 一致。</p>
 */
public final class WorkbenchPhotonEffects {

    private static final Logger LOGGER = LoggerFactory.getLogger("LibFx");

    /** 每台工作台的活动效果：key = 方块坐标。仅客户端线程访问。 */
    private static final Map<BlockPos, LibFx> ACTIVE = new HashMap<>();

    private WorkbenchPhotonEffects() {
    }

    /**
     * 模型可见范围（水平 64 格，与 BER 默认 viewDistance 一致）：
     * 超出范围模型不渲染，特效也应停。
     */
    public static boolean inRenderRange(BlockPos pos) {
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double dx = pos.getX() + 0.5 - cam.x;
        double dz = pos.getZ() + 0.5 - cam.z;
        return dx * dx + dz * dz <= 64.0 * 64.0;
    }

    /**
     * 客户端每 tick 入口（由 LibFxTickers 提供的 BlockEntityTicker 调用）。
     *
     * @param riven      裂罅台 true / 泰辛台 false
     * @param converting 裂罅 BlockState ACTIVE（泰辛恒 false）
     * @param spinDir    自转方向：裂罅 -1 / 泰辛 +1（与 BER 注册一致）
     */
    public static void clientTick(Level level, BlockPos pos, boolean riven, boolean converting, float spinDir) {
        if (!inRenderRange(pos)) {
            stopAll(pos);
            return;
        }
        LibFx fx = ACTIVE.get(pos);
        if (fx != null && fx.level != level) {
            stopAll(pos); // 换维度 / 重进世界：旧效果作废
            fx = null;
        }
        if (fx == null) {
            fx = new LibFx();
            fx.level = level;
            fx.riven = riven;
            fx.spinDir = spinDir;
            ACTIVE.put(pos, fx);
        }
        if (!fx.initialized) {
            ensureAmbient(level, pos, fx);
            fx.initialized = true;
        }

        // ── 四角光束终点跟随核心 bob：每 tick 覆写 end.y（x/z 源点偏移固定）──
        float t = level.getGameTime();
        float beamEndY = WorkbenchCoreMath.coreY(t) - WorkbenchCoreMath.SOURCE_Y;
        for (BeamEmitter beam : fx.beamEmitters) {
            if (beam != null) {
                beam.getConfig().getEnd().y = beamEndY;
            }
        }
        // 中心光柱（外层 + 内芯）同样每 tick 跟随核心 bob：底端固定盘面中心
        if (fx.converting) {
            float pillarEndY = WorkbenchCoreMath.coreY(t) - LibFxAssets.PILLAR_BASE_Y;
            for (BeamEmitter beam : fx.pillarBeams) {
                if (beam != null) {
                    beam.getConfig().getEnd().y = pillarEndY;
                }
            }
        }

        // ── 裂罅转换叠加层：ACTIVE 切换时启停 ──
        if (riven) {
            if (converting && !fx.converting) {
                startConverting(level, pos, fx);
            } else if (!converting && fx.converting) {
                stopConverting(level, pos, fx);
            }
        }
    }

    /** 幂等启动常驻层：四角光束 + 泰辛符文星火。已建则直接返回。 */
    private static void ensureAmbient(Level level, BlockPos pos, LibFx fx) {
        // 泰辛装饰：符文星火（主环 / 路线环已改 BER 几何细线环，不走粒子）
        if (!fx.riven && fx.decor == null) {
            FX def = new FX();
            addIfPresent(def, LibFxAssets.TESHIN_SPARK);
            if (!def.getFxData().objects().isEmpty()) {
                fx.decor = def.createRuntime();
                fx.decor.getRoot().updatePos(center(pos, 0));
                fx.decor.emit(new SimpleEffect(level));
            }
        }
        // 四角光束
        if (fx.beams == null) {
            spawnBeams(level, pos, fx, fx.riven ? LibFxAssets.RIVEN_BEAM : LibFxAssets.TESHIN_BEAM);
        }
    }

    /** 裂罅进入转换：光束换加粗版 + 启动中心深色光柱与间歇盘旋拖尾。 */
    private static void startConverting(Level level, BlockPos pos, LibFx fx) {
        if (fx.beams != null) {
            fx.beams.destroy(false); // 旧光束自然消散，过渡读作「涌进来」
            fx.beams = null;
        }
        spawnBeams(level, pos, fx, LibFxAssets.RIVEN_BEAM_ACTIVE);
        if (fx.pillar == null) {
            spawnPillar(level, pos, fx);
        }
        fx.converting = true;
    }

    /** 裂罅结束转换：拆中心光柱与加粗光束，恢复常驻光束。ambient 其余层不动。 */
    private static void stopConverting(Level level, BlockPos pos, LibFx fx) {
        if (fx.pillar != null) {
            fx.pillar.destroy(false);
            fx.pillar = null;
        }
        java.util.Arrays.fill(fx.pillarBeams, null);
        if (fx.beams != null) {
            fx.beams.destroy(false);
            fx.beams = null;
        }
        spawnBeams(level, pos, fx, LibFxAssets.RIVEN_BEAM);
        fx.converting = false;
    }

    /** 仅停转换叠加层（保留 ambient）。外部钩子用。 */
    public static void stopConverting(BlockPos pos) {
        LibFx fx = ACTIVE.get(pos);
        if (fx != null && fx.converting && fx.level != null) {
            stopConverting(fx.level, pos, fx);
        }
    }

    /** 全停（含常驻）：方块拆除 / 区块卸载 / 超出渲染范围时用。 */
    public static void stopAll(BlockPos pos) {
        LibFx fx = ACTIVE.remove(pos);
        if (fx == null) {
            return;
        }
        if (fx.decor != null) {
            fx.decor.destroy(true);
        }
        if (fx.beams != null) {
            fx.beams.destroy(true);
        }
        if (fx.pillar != null) {
            fx.pillar.destroy(true);
        }
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private static FX load(String name) {
        FX fx = FXHelper.getFX(ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, name));
        if (fx == null) {
            LOGGER.warn("工作台特效资源缺失: tcclib:{}", name);
        }
        return fx;
    }

    /** 把某个 .fx 的全部对象并入目标 FX（共享定义，createRuntime 时才拷贝）。 */
    private static void addIfPresent(FX target, String name) {
        FX fx = load(name);
        if (fx != null) {
            target.getFxData().objects().addAll(fx.getFxData().objects());
        }
    }

    /**
     * 四角光束：一个 runtime 内含 4 条 {@link BeamEmitter}（局部位置 = 立柱顶源点，
     * root 平移到宿主格中心）。缓存发射器引用供每 tick 覆写 end.y 跟随核心 bob。
     *
     * <p>注意：{@code createRuntime()} 浅拷贝 BeamEmitter 时共享 {@code BeamConfig}，
     * 但同一主题的所有工作台在同一 gameTime 下算出的 end.y 完全一致（几何同源），
     * 故共享 config 的逐 tick 覆写是幂等的，不会互相打架。</p>
     */
    private static void spawnBeams(Level level, BlockPos pos, LibFx fx, String name) {
        FX def = load(name);
        if (def == null) {
            return;
        }
        FXRuntime runtime = def.createRuntime();
        runtime.getRoot().updatePos(center(pos, 0));
        int i = 0;
        for (IFXObject obj : runtime.getObjects().values()) {
            if (obj instanceof BeamEmitter beam && i < 4) {
                fx.beamEmitters[i++] = beam;
            }
        }
        // 初始 end.y 对齐当前 bob，避免首帧光束指向旧高度
        float endY = WorkbenchCoreMath.coreY(level.getGameTime()) - WorkbenchCoreMath.SOURCE_Y;
        for (BeamEmitter beam : fx.beamEmitters) {
            if (beam != null) {
                beam.getConfig().getEnd().y = endY;
            }
        }
        runtime.emit(new SimpleEffect(level));
        fx.beams = runtime;
    }

    /**
     * 中心深色光柱 + 间歇盘旋拖尾：一个 runtime（外层/内芯两条 {@link BeamEmitter} +
     * 一个 burst 式 ParticleEmitter）。缓存光束引用供每 tick 覆写 end.y 跟随核心 bob；
     * 底端固定 {@link LibFxAssets#PILLAR_BASE_Y}（盘面中心），与四源光束同一套同步手法。
     */
    private static void spawnPillar(Level level, BlockPos pos, LibFx fx) {
        FX def = load(LibFxAssets.RIVEN_PILLAR);
        if (def == null) {
            return;
        }
        FXRuntime runtime = def.createRuntime();
        runtime.getRoot().updatePos(center(pos, 0));
        int i = 0;
        for (IFXObject obj : runtime.getObjects().values()) {
            if (obj instanceof BeamEmitter beam && i < fx.pillarBeams.length) {
                fx.pillarBeams[i++] = beam;
            }
        }
        // 初始 end.y 对齐当前 bob，避免首帧光柱指向旧高度
        float endY = WorkbenchCoreMath.coreY(level.getGameTime()) - LibFxAssets.PILLAR_BASE_Y;
        for (BeamEmitter beam : fx.pillarBeams) {
            if (beam != null) {
                beam.getConfig().getEnd().y = endY;
            }
        }
        runtime.emit(new SimpleEffect(level));
        fx.pillar = runtime;
    }

    private static Vector3f center(BlockPos pos, float h) {
        return new Vector3f(pos.getX() + 0.5F, pos.getY() + h, pos.getZ() + 0.5F);
    }

    /** 最小 IEffectExecutor：只提供 level；生命周期由本类管理，tick/frame 用接口默认空实现。 */
    private record SimpleEffect(Level level) implements IEffectExecutor {
        @Override
        public Level getLevel() {
            return level;
        }
    }
}