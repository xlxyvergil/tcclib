package com.xlxyvergil.tcclib.client.fx;

import com.lowdragmc.photon.client.fx.FXRuntime;
import com.lowdragmc.photon.client.gameobject.emitter.beam.BeamEmitter;
import net.minecraft.world.level.Level;

/**
 * 单台工作台的活动 Photon 效果字段包（对应 xlvb 的 AltarFx 内部类）。
 *
 * <p>分层：ambient（成型常驻：四角光束 / 泰辛符文星火；主环与卫星路线环是 BER
 * 几何细线环，不在本包）与 converting（裂罅 ACTIVE=true 叠加：中心深色光柱 +
 * 间歇盘旋拖尾 + 加粗光束）分离，由 {@link WorkbenchPhotonEffects} 独占管理。</p>
 */
final class LibFx {

    /** 宿主客户端世界：换维度 / 重进世界时据此作废旧效果。 */
    Level level;
    /** 裂罅台？（泰辛=false） */
    boolean riven;
    /** 自转/公转方向：裂罅 -1、泰辛 +1（与 BER 注册参数同源）。 */
    float spinDir;
    /** ambient 是否已建（幂等 ensureAmbient 的标记）。 */
    boolean initialized;

    /** 泰辛常驻装饰层：符文星火；裂罅为 null。 */
    FXRuntime decor;
    /** 四角立柱/管线顶 → 核心的光束（一个 runtime 内含 4 条 BeamEmitter）。 */
    FXRuntime beams;
    /** 光束发射器引用：每 tick 覆写 end.y 跟随核心 bob（0..3 号角）。 */
    final BeamEmitter[] beamEmitters = new BeamEmitter[4];
    /** 裂罅中心深色光柱 + 间歇盘旋拖尾（一个 runtime）：仅转换中非 null。 */
    FXRuntime pillar;
    /** 中心光柱发射器引用（外层 + 内芯）：每 tick 覆写 end.y 跟随核心 bob。 */
    final BeamEmitter[] pillarBeams = new BeamEmitter[2];
    /** 当前是否处于转换叠加层（与 BlockState ACTIVE 对齐）。 */
    boolean converting;
}
