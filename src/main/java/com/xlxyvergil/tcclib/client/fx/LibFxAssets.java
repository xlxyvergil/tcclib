package com.xlxyvergil.tcclib.client.fx;

import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.math.GradientColor;
import com.lowdragmc.photon.client.fx.FX;
import com.lowdragmc.photon.client.gameobject.emitter.beam.BeamConfig;
import com.lowdragmc.photon.client.gameobject.emitter.beam.BeamEmitter;
import com.lowdragmc.photon.client.gameobject.emitter.data.EmissionSetting;
import com.lowdragmc.photon.client.gameobject.emitter.data.MaterialSetting;
import com.lowdragmc.photon.client.gameobject.emitter.data.material.TextureMaterial;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.Constant;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction3;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.RandomConstant;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.color.Gradient;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.color.RandomGradient;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.curve.Curve;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.curve.ECBCurves;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Circle;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Cone;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleConfig;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleEmitter;
import com.lowdragmc.photon.gui.editor.FXProject;
import com.mojang.blaze3d.platform.GlStateManager;
import com.xlxyvergil.tcclib.client.workbench.WorkbenchCoreMath;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;

/**
 * 工作台 Photon 特效的 .fx 资源生成器 —— 全部效果参数外置在这里生成的默认资源里，
 * 运行时绑定（{@link WorkbenchPhotonEffects}）不写死任何颜色/速率/拖尾参数。
 *
 * <h3>产物与目录（Photon 2.x / LDLib2，照 xlvb AltarFxAssets 模式）</h3>
 * <ul>
 *   <li>{@code ldlib2/assets/tcclib/fx/<name>.fx}：压缩 NBT，{@code FXHelper.getFX(tcc:<name>)}
 *       经 {@link LibFxPack} 注册的内置资源包读取；</li>
 *   <li>{@code ldlib2/projects/fxproj/<name>.fxproj}：未压缩 NBT 工程，
 *       {@code /photon_editor} 打开可视化调参，导出同名 .fx 后重启生效。</li>
 * </ul>
 *
 * <h3>版本戳</h3>
 * <p>{@code _tcclib_gen} &lt; {@link #GEN_VERSION} 的旧生成文件会被重写；
 * 玩家改过导出的（戳 &gt;= 当前版本）不覆盖。改默认参数时 GEN_VERSION +1。</p>
 *
 * <h3>局部坐标约定</h3>
 * <p>原点 = 宿主格中心、y = 方块底面。四角光束（{@link BeamEmitter}）的局部位置写在
 * 立柱顶 {@link WorkbenchCoreMath#sourceOffset}，end 指向核心；运行时每 tick 按核心
 * bob 覆写 end.y。星火/盘旋拖尾的高度偏移写在 shape.position 里。泰辛主环与卫星
 * 轨道路线环是几何细线环，由 BER（{@code SpinningCoreRenderer}）直接画线，不在这里。</p>
 *
 * <h3>Photon 2.x 相对 1.1.17 的适配（与 xlvb 1.21.1 同一套已验证手法）</h3>
 * <ul>
 *   <li>{@code FX.getMainFX().objects()} → {@code FX.getFxData().objects()}；序列化需要
 *       {@link HolderLookup.Provider}，根标签即 {@code fx.serializeNBT(provider)}（含 fxData），
 *       并打上 {@code version=FXProject.VERSION} 以免被当成旧版走 datafixer。</li>
 *   <li>材质从 {@code cfg.material} 移到 {@code cfg.renderer.getMaterials()}（列表，取第 0 个）。</li>
 *   <li>逐发射器泛光 {@code setBloomEffect/setBloomColor} 已移除 —— 2.x 泛光改为全局后处理
 *       （PhotonConfig.enable_bloom，按 HDR 亮度阈值），这里不再逐发射器设置。</li>
 *   <li>{@code RandomConstant} 去掉第三参（isDecimals）；{@code Curve.setCurves} 改为对
 *       {@code getCurves().getSegments()} 清空重填；{@code GradientColor} 的 RGB 合并为
 *       {@code getRgbP()}（Vector4f），alpha 仍是 {@code getAP()}。</li>
 *   <li>星火 noise 显式 {@code setLegacy(true)}：2.x 默认改解析式 curl-noise 场，
 *       legacy 路径才与 1.1.17 的逐粒子抖动观感一致。</li>
 * </ul>
 */
public final class LibFxAssets {

    /**
     * 效果名清单：与 FXHelper.getFX 的 path 一一对应。
     * 环类效果（泰辛光刃环 / 卫星轨道路线环）已改为 BER 几何细线环
     * （{@code client.renderer.SpinningCoreRenderer}），不再走粒子 .fx。
     */
    public static final String TESHIN_BEAM = "teshin_beam";
    public static final String TESHIN_SPARK = "teshin_spark";
    public static final String RIVEN_BEAM = "riven_beam";
    public static final String RIVEN_BEAM_ACTIVE = "riven_beam_active";
    /** 裂罅中心深色光柱 + 间歇盘旋细拖尾（替代旧粘性流体柱 riven_column）。 */
    public static final String RIVEN_PILLAR = "riven_pillar";

    /** 中心光柱底端高度：基座/盘面中心 = 柱顶平面（与四源光束源点同高）。 */
    public static final float PILLAR_BASE_Y = WorkbenchCoreMath.SOURCE_Y;

    private static final String[] ALL = {
            TESHIN_BEAM, TESHIN_SPARK,
            RIVEN_BEAM, RIVEN_BEAM_ACTIVE, RIVEN_PILLAR
    };

    /** 已废弃的粒子环 / 卫星拖尾 / 流体柱资源名：ensureAll 时顺手清掉，避免 ldlib 目录里留死资源。 */
    private static final String[] LEGACY_REMOVED = {
            "satellite_trail_teshin", "satellite_trail_riven",
            "teshin_ring", "orbit_ring_teshin", "orbit_ring_riven",
            "riven_column"
    };

    // ── 默认配色（ARGB）──
    private static final int T_BLUE = 0xFF7FC4FF;
    private static final int T_PALE = 0xFFBFE0FF;
    private static final int T_GOLD = 0xFFFFD27A;
    private static final int T_WHITE = 0xFFFFF3D6;
    /** 裂罅 = 赤毒「浓稠液体」：深饱和赤红 / 氧化血红，刻意避开橙白火焰色。 */
    private static final int R_RED = 0xFFB3161F;
    private static final int R_DEEP = 0xFF7C0E16;
    private static final int BLOOM_T = 0xFFBFE0FF;
    /** 裂罅泛光压暗：只留一层暗红余晖，不再加法提亮成「着火」。 */
    private static final int BLOOM_R = 0xFF8A141A;
    /** 中心光柱 = 深色氧化血红（oxblood）：整体深、内芯略亮一档，绝不火焰橙白。 */
    private static final int K_DARK = 0xFF7A0F1C;
    private static final int K_MID = 0xFFA01828;
    private static final int K_CORE = 0xFFB02432;

    /** 默认参数版本号：改默认效果参数时 +1。与 1.20.1 蓝本一致。 */
    private static final int GEN_VERSION = 6;

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("LibFxAssets");

    private LibFxAssets() {
    }

    /**
     * 确保全部 .fx / .fxproj 存在且为当前默认版本。客户端启动时调一次；幂等。
     *
     * @param assetsDir LDLib2 资源目录（{@code LDLib2.getAssetsDir()}，即游戏目录下 ldlib2/assets/）
     */
    public static void ensureAll(File assetsDir) {
        File fxDir = new File(assetsDir, "tcclib/fx");
        File projDir = new File(assetsDir.getParentFile(), "projects/fxproj");
        if (!fxDir.exists() && !fxDir.mkdirs()) {
            return;
        }
        if (!projDir.exists() && !projDir.mkdirs()) {
            return;
        }
        // 清理已被路线环取代的旧卫星拖尾资源（只删生成目录里的同名文件，玩家自建的不动）
        for (String legacy : LEGACY_REMOVED) {
            File fxFile = new File(fxDir, legacy + ".fx");
            if (fxFile.exists() && isGenerated(fxFile) && !fxFile.delete()) {
                LOGGER.warn("旧特效资源删除失败: {}", legacy);
            }
            File projFile = new File(projDir, legacy + ".fxproj");
            if (projFile.exists() && !projFile.delete()) {
                LOGGER.warn("旧特效工程删除失败: {}", legacy);
            }
        }
        HolderLookup.Provider provider = Platform.getFrozenRegistry();
        for (String name : ALL) {
            File fxFile = new File(fxDir, name + ".fx");
            File projFile = new File(projDir, name + ".fxproj");
            if (fxFile.exists() && projFile.exists() && isCurrentGen(fxFile)) {
                continue; // 当前版本或玩家自定义（_tcclib_gen >= GEN_VERSION）：不覆盖
            }
            FX fx = build(name);
            if (fx == null) {
                continue;
            }
            try {
                // 运行时 .fx：根标签就是 FX 的序列化（含 fxData）。打上当前版本号，
                // 避免 FXHelper.applyVersionFixes 把它当旧文件跑 datafixer。
                CompoundTag tag = fx.serializeNBT(provider);
                tag.putInt("version", FXProject.VERSION);
                tag.putInt("_tcclib_gen", GEN_VERSION);
                NbtIo.writeCompressed(tag, fxFile.toPath());
                // 工程文件走 IProject 的 {meta, data:{fx:...}} 形态，编辑器打开才有材质/渐变面板
                CompoundTag projTag = new CompoundTag();
                CompoundTag meta = new CompoundTag();
                meta.putString("version", FXProject.VERSION + ".0");
                meta.putString("suffix", ".fxproj");
                meta.putString("name", name);
                meta.putInt("version_num", FXProject.VERSION);
                projTag.put("meta", meta);
                CompoundTag data = new CompoundTag();
                data.put("fx", fx.serializeNBT(provider));
                projTag.put("data", data);
                NbtIo.write(projTag, projFile.toPath());
            } catch (IOException e) {
                LOGGER.warn("工作台特效资源写入失败: {}", name, e);
            }
        }
    }

    /** 读 .fx 是否带生成戳：清理旧资源时只删我们生成的文件，玩家手建的不动。 */
    private static boolean isGenerated(File fxFile) {
        try {
            return NbtIo.readCompressed(fxFile.toPath(), NbtAccounter.unlimitedHeap()).contains("_tcclib_gen");
        } catch (IOException e) {
            return false;
        }
    }

    /** 读 .fx 的 {@code _tcclib_gen}：>= GEN_VERSION 视为当前/玩家自定义，不覆盖。 */
    private static boolean isCurrentGen(File fxFile) {
        try {
            CompoundTag tag = NbtIo.readCompressed(fxFile.toPath(), NbtAccounter.unlimitedHeap());
            return tag.getInt("_tcclib_gen") >= GEN_VERSION;
        } catch (IOException e) {
            return false;
        }
    }

    private static FX build(String name) {
        FX fx = new FX();
        switch (name) {
            case TESHIN_BEAM -> buildBeams(fx, false, false);
            case TESHIN_SPARK -> fx.getFxData().objects().add(buildSpark());
            case RIVEN_BEAM -> buildBeams(fx, true, false);
            case RIVEN_BEAM_ACTIVE -> buildBeams(fx, true, true);
            case RIVEN_PILLAR -> buildPillar(fx);
            default -> {
                return null;
            }
        }
        return fx;
    }

    // ------------------------------------------------------------------
    // 四角光束（立柱/管线顶 → 核心）—— BeamEmitter 替代旧拖尾粒子流
    // ------------------------------------------------------------------

    /**
     * 每角一条 {@link BeamEmitter}：from = 立柱顶（局部 {@link WorkbenchCoreMath#sourceOffset}），
     * to = 核心（end 局部向量 = 核心 - 源点）。宽度脉动 + UV 流动 + 主题色。
     *
     * <p>泰辛 = 蓝金细光束（轻灵）；裂罅 = 深赤毒红粗光束、UV 流速更慢 → 「浓稠」观感；
     * boost（转换中）= 更粗、流速加快。end.y 由运行时每 tick 按核心 bob 覆写，
     * 与 BER 同步；x/z 在此写死（源点水平偏移固定）。</p>
     *
     * <p>四条光束的脉动周期各错开 1 tick（duration = base + k），避免整圈同步闪烁。
     * 照 xlvb AltarFxAssets.buildBeam / buildRuneBeams 已验证手法：laser 贴图 +
     * emitRate 曲线驱动 UV 偏移 + width 曲线脉动。2.x 泛光为全局后处理，不再逐发射器设置。</p>
     */
    private static void buildBeams(FX fx, boolean riven, boolean boost) {
        float width = riven ? (boost ? 0.17F : 0.13F) : 0.07F;
        // 裂罅 UV 流速慢（浓稠），转换中提速；泰辛轻灵快流
        int durationBase = riven ? (boost ? 20 : 36) : 24;
        float pulseMin = riven ? 0.75F : 0.6F;
        for (int k = 0; k < 4; k++) {
            BeamEmitter beam = new BeamEmitter();
            beam.setName("beam_" + k);
            Vector3f src = WorkbenchCoreMath.sourceOffset(k);
            beam.updatePos(src);
            BeamConfig cfg = beam.getConfig();
            cfg.setDuration(durationBase + k);
            cfg.setLooping(true);
            // end = 核心 - 源点（局部向量，root 无旋转/缩放 → 1:1 世界方向）
            cfg.getEnd().set(-src.x, WorkbenchCoreMath.CENTER_Y - WorkbenchCoreMath.SOURCE_Y, -src.z);

            // 宽度脉动
            Curve pulse = new Curve(0, width, width * pulseMin, width, width, "duration", "width");
            setCurves(pulse, new ECBCurves(0, pulseMin, 0.3F, 1, 0.7F, 1, 1, pulseMin));
            cfg.setWidth(pulse);

            // 主题色：泰辛蓝↔金；裂罅深赤红↔氧化血红（浓稠液体，避开橙白火焰感）
            RandomGradient color = new RandomGradient();
            if (riven) {
                copyGradient(color.getGradientColor0(), R_DEEP, R_RED);
                copyGradient(color.getGradientColor1(), R_RED, R_DEEP);
            } else {
                copyGradient(color.getGradientColor0(), T_BLUE, T_GOLD);
                copyGradient(color.getGradientColor1(), T_GOLD, T_BLUE);
            }
            cfg.setColor(color);

            // UV 流动：emitRate 0→1 线性滚动 laser 贴图
            Curve scroll = new Curve(0, 1, 0, 1, 0, "duration", "uv offset");
            setCurves(scroll, new ECBCurves(0, 0, 0.3F, 0.3F, 0.7F, 0.7F, 1, 1));
            cfg.setEmitRate(scroll);

            additive(beamMat(cfg));
            beamMat(cfg).setMaterial(new TextureMaterial(ResourceLocation.parse("photon:textures/particle/laser.png")));
            cfg.getLights().setEnable(true);
            fx.getFxData().objects().add(beam);
        }
    }

    // ------------------------------------------------------------------
    // 泰辛：浮游符文星火（常驻 ambient）
    // （光刃环 / 卫星路线环已改 BER 几何细线环，见 SpinningCoreRenderer）
    // ------------------------------------------------------------------

    /** 浮游符文星火：核心周围随机迸出的小火花，带短拖尾缓缓上飘（常驻 looping）。 */
    private static ParticleEmitter buildSpark() {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName("teshin_spark");
        ParticleConfig cfg = emitter.config;
        cfg.setDuration(160);
        cfg.setLooping(true);
        cfg.setSimulationSpace(ParticleConfig.Space.World);
        cfg.setMaxParticles(90);
        cfg.setStartLifetime(new RandomConstant(6, 10));
        cfg.setStartSpeed(new RandomConstant(0.2F, 0.5F));
        cfg.setStartSize(new NumberFunction3(0.06, 0.06, 0.06));
        RandomGradient color = new RandomGradient();
        copyGradient(color.getGradientColor0(), T_WHITE, T_GOLD);
        copyGradient(color.getGradientColor1(), T_PALE, T_BLUE);
        cfg.setStartColor(color);
        cfg.emission.setEmissionRate(NumberFunction.constant(1.6F));

        Circle shape = new Circle();
        shape.setRadius(0.40F);
        shape.setRadiusThickness(0.30F);
        cfg.shape.setShape(shape);
        cfg.shape.setPosition(new NumberFunction3(0, WorkbenchCoreMath.CENTER_Y - 0.10F, 0));

        cfg.velocityOverLifetime.setEnable(true);
        cfg.velocityOverLifetime.setLinear(new NumberFunction3(0, 0.25F, 0));
        cfg.velocityOverLifetime.setOrbital(new NumberFunction3(0, 0.4F, 0));

        cfg.noise.setEnable(true);
        // 2.x 默认解析式 curl-noise 场与 1.1.17 观感不同；legacy 路径才是逐粒子抖动，照旧观感移植。
        cfg.noise.setLegacy(true);
        cfg.noise.setFrequency(0.6F);
        cfg.noise.setPosition(new NumberFunction3(0.06, 0.04, 0.06));

        cfg.sizeOverLifetime.setEnable(true);
        Curve shrink = new Curve(0, 1, 0, 1, 1, "lifetime", "size");
        setCurves(shrink, new ECBCurves(0, 1, 0.3F, 0.7F, 0.7F, 0.3F, 1, 0));
        cfg.sizeOverLifetime.setSize(new NumberFunction3(shrink, NumberFunction.copy(shrink), NumberFunction.copy(shrink)));

        cfg.colorOverLifetime.setEnable(true);
        Gradient fade = new Gradient();
        fade.getGradientColor().addAlpha(0, 0.0F);
        fade.getGradientColor().addAlpha(0.2F, 0.85F);
        fade.getGradientColor().addAlpha(1, 0.0F);
        cfg.colorOverLifetime.setColor(fade);

        cfg.trails.setEnable(true);
        cfg.trails.setRatio(0.6F);
        cfg.trails.setLifetime(NumberFunction.constant(0.25F));
        cfg.trails.config.setTime(3);
        cfg.trails.config.setMinVertexDistance(0.03F);
        cfg.trails.config.setWidthOverTrail(taperCurve(0.10F, 0.01F));
        additive(trailMat(cfg));
        glowTexture(trailMat(cfg));

        additive(particleMat(cfg));
        glowTexture(particleMat(cfg));
        cfg.lights.setEnable(true);
        return emitter;
    }

    // ------------------------------------------------------------------
    // 裂罅：中心深色光柱 + 间歇盘旋细拖尾（仅 ACTIVE=true 时由绑定代码启动）
    // ------------------------------------------------------------------

    /**
     * 深色赤毒光柱（替代旧粘性流体柱）：基座/盘面中心（{@link #PILLAR_BASE_Y}）→ 核心。
     *
     * <ul>
     *   <li>外层 {@link BeamEmitter}：氧化血红深红（{@link #K_DARK}↔{@link #K_MID}）、
     *       宽 ~0.12、UV 慢速流动 —— 整体深、不发火焰橙白；</li>
     *   <li>内芯一条略亮的细光束（{@link #K_CORE}，宽 ~0.045）：同一根深红里的「芯」，
     *       仍远暗于四源光束；</li>
     *   <li>end.y 由运行时每 tick 按核心 bob 覆写（照四源光束同步手法），x/z 恒 0；</li>
     *   <li>间歇盘旋细拖尾（{@link #buildSpiral}）：每 ~48 tick 一波少量粒子，
     *       从基座中心切向旋绕 + 上升，螺旋汇入核心附近消散 —— 「时不时」而非常驻。</li>
     * </ul>
     */
    private static void buildPillar(FX fx) {
        float rise = WorkbenchCoreMath.CENTER_Y - PILLAR_BASE_Y;
        // ── 外层深色光柱 ──
        BeamEmitter outer = new BeamEmitter();
        outer.setName("kuva_pillar");
        outer.updatePos(new Vector3f(0, PILLAR_BASE_Y, 0));
        BeamConfig oc = outer.getConfig();
        oc.setDuration(48); // UV 慢流：深红能量缓缓上涌
        oc.setLooping(true);
        oc.getEnd().set(0, rise, 0); // 运行时每 tick 覆写 end.y 跟随核心 bob
        Curve outerPulse = new Curve(0, 0.12F, 0.10F, 0.12F, 0.12F, "duration", "width");
        setCurves(outerPulse, new ECBCurves(0, 0.85F, 0.3F, 1, 0.7F, 1, 1, 0.85F));
        oc.setWidth(outerPulse);
        RandomGradient outerColor = new RandomGradient();
        copyGradient(outerColor.getGradientColor0(), K_DARK, K_MID);
        copyGradient(outerColor.getGradientColor1(), K_MID, K_DARK);
        oc.setColor(outerColor);
        Curve outerScroll = new Curve(0, 1, 0, 1, 0, "duration", "uv offset");
        setCurves(outerScroll, new ECBCurves(0, 0, 0.3F, 0.3F, 0.7F, 0.7F, 1, 1));
        oc.setEmitRate(outerScroll);
        additive(beamMat(oc));
        beamMat(oc).setMaterial(new TextureMaterial(ResourceLocation.parse("photon:textures/particle/laser.png")));
        oc.getLights().setEnable(true);
        fx.getFxData().objects().add(outer);

        // ── 内芯：略亮一档的细芯，周期错开避免同步脉动 ──
        BeamEmitter core = new BeamEmitter();
        core.setName("kuva_pillar_core");
        core.updatePos(new Vector3f(0, PILLAR_BASE_Y, 0));
        BeamConfig cc = core.getConfig();
        cc.setDuration(41);
        cc.setLooping(true);
        cc.getEnd().set(0, rise, 0);
        Curve corePulse = new Curve(0, 0.045F, 0.035F, 0.045F, 0.045F, "duration", "width");
        setCurves(corePulse, new ECBCurves(0, 0.8F, 0.3F, 1, 0.7F, 1, 1, 0.8F));
        cc.setWidth(corePulse);
        RandomGradient coreColor = new RandomGradient();
        copyGradient(coreColor.getGradientColor0(), K_MID, K_CORE);
        copyGradient(coreColor.getGradientColor1(), K_CORE, K_MID);
        cc.setColor(coreColor);
        Curve coreScroll = new Curve(0, 1, 0, 1, 0, "duration", "uv offset");
        setCurves(coreScroll, new ECBCurves(0, 0, 0.3F, 0.3F, 0.7F, 0.7F, 1, 1));
        cc.setEmitRate(coreScroll);
        additive(beamMat(cc));
        beamMat(cc).setMaterial(new TextureMaterial(ResourceLocation.parse("photon:textures/particle/laser.png")));
        cc.getLights().setEnable(true);
        fx.getFxData().objects().add(core);

        // ── 间歇盘旋细拖尾：时不时一波，螺旋上升汇入核心 ──
        fx.getFxData().objects().add(buildSpiral());
    }

    /**
     * 「时不时」的细拖尾盘旋入核心：emissionRate=0 + Burst（cycles=0 无限循环、
     * interval=48 tick ≈ 2.4s 一波、每波 4~7 颗）—— 低占空比间歇，不是常驻流。
     *
     * <p>出生于基座中心小圆盘（Cone angle=0 → 初速纯 +Y），orbital 切向角速度
     * 4.0 × 0.05 = 0.2 rad/tick × ~23 tick ≈ 260°：一边旋绕一边上升约 0.7 格
     * （0.05 × 0.6 × 23 ≈ 0.69，基座 → 核心），寿命末端尺寸/alpha 收到 0 →
     * 核心附近消散。细拖尾头宽 ~0.025 格（sizeAffectsWidth=false，宽度即真实格宽），
     * 深红 → 余烬渐变，短寿命。</p>
     */
    private static ParticleEmitter buildSpiral() {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName("kuva_spiral");
        ParticleConfig cfg = emitter.config;
        cfg.setDuration(240); // 48 的整数倍：循环边界不切波
        cfg.setLooping(true);
        cfg.setSimulationSpace(ParticleConfig.Space.World);
        cfg.setMaxParticles(24);
        cfg.setStartLifetime(new RandomConstant(20, 26));
        // 0.05 × 0.61 × 23 ≈ 0.70 格：基座中心 → 核心
        cfg.setStartSpeed(new RandomConstant(0.55F, 0.7F));
        cfg.setStartSize(new NumberFunction3(0.05, 0.05, 0.05));
        cfg.setStartColor(NumberFunction.color(-1)); // 本色交给生命周期渐变
        cfg.emission.setEmissionRate(NumberFunction.constant(0));
        EmissionSetting.Burst burst = new EmissionSetting.Burst();
        burst.time = 0;
        burst.setCount(new RandomConstant(4, 7));
        burst.cycles = 0;      // 无限循环
        burst.interval = 48;   // 每 ~2.4s 一波（「时不时」）
        burst.probability = 1;
        cfg.emission.getBursts().add(burst);

        Cone cone = new Cone();
        cone.setAngle(0);
        cone.setRadius(0.16F); // 出生小圆盘：旋绕半径 ~0.16 格的螺旋
        cfg.shape.setShape(cone);
        cfg.shape.setPosition(new NumberFunction3(0, PILLAR_BASE_Y, 0));

        // 切向旋绕（绕 Y 轴 AngularVelocity）：~260°/生命周期 → 盘旋上升
        cfg.velocityOverLifetime.setEnable(true);
        cfg.velocityOverLifetime.setOrbital(new NumberFunction3(0, 4.0F, 0));
        cfg.velocityOverLifetime.setOffset(new NumberFunction3(new Constant(0), new Constant(0), new Constant(0)));

        // 深红 → 余烬：全程暗红系，末端略暖但绝不橙白
        cfg.colorOverLifetime.setEnable(true);
        cfg.colorOverLifetime.setColor(stopsGradient(new float[][]{
                {0.0F, 0.45F, 0.05F, 0.10F},
                {0.55F, 0.62F, 0.10F, 0.14F},
                {1.0F, 0.66F, 0.15F, 0.09F}}));

        // 末端收到 0：到核心附近消散，不残留悬空光点
        cfg.sizeOverLifetime.setEnable(true);
        Curve shrink = new Curve(0, 1, 0, 1, 1, "lifetime", "size");
        setCurves(shrink, new ECBCurves(0, 1, 0.3F, 0.85F, 0.7F, 0.45F, 1, 0));
        cfg.sizeOverLifetime.setSize(new NumberFunction3(shrink, NumberFunction.copy(shrink), NumberFunction.copy(shrink)));

        // 细拖尾：头宽 ~0.025 格（关闭尺寸缩放，宽度即真实格宽）、短寿命、随粒子消散
        cfg.trails.setEnable(true);
        cfg.trails.setRatio(1.0F);
        cfg.trails.setLifetime(NumberFunction.constant(0.35F));
        cfg.trails.setDieWithParticles(true);
        cfg.trails.setInheritParticleColor(true);
        cfg.trails.setSizeAffectsWidth(false);
        cfg.trails.config.setTime(8);
        cfg.trails.config.setMinVertexDistance(0.03F);
        cfg.trails.config.setWidthOverTrail(taperCurve(0.025F, 0.003F));
        additive(trailMat(cfg));
        glowTexture(trailMat(cfg));

        additive(particleMat(cfg));
        glowTexture(particleMat(cfg));
        cfg.lights.setEnable(true);
        return emitter;
    }

    // ------------------------------------------------------------------
    // 工具（与 xlvb AltarFxAssets 同一套已验证写法）
    // ------------------------------------------------------------------

    /** 粒子发射器的主材质（2.x 材质挂在 renderer.materials 列表，取第 0 个）。 */
    private static MaterialSetting particleMat(ParticleConfig cfg) {
        return cfg.renderer.getMaterials().get(0);
    }

    /** 拖尾材质。 */
    private static MaterialSetting trailMat(ParticleConfig cfg) {
        return cfg.trails.config.renderer.getMaterials().get(0);
    }

    /** 光束材质。 */
    private static MaterialSetting beamMat(BeamConfig cfg) {
        return cfg.getRenderer().getMaterials().get(0);
    }

    /** 2.x 的 Curve.curves 是 final：清空段列表再重填，等价于 1.1.17 的 setCurves。 */
    private static void setCurves(Curve curve, ECBCurves curves) {
        curve.getCurves().getSegments().clear();
        curve.getCurves().getSegments().addAll(curves.getSegments());
    }

    private static void additive(MaterialSetting material) {
        material.getBlendMode().setSrcColorFactor(GlStateManager.SourceFactor.SRC_ALPHA);
        material.getBlendMode().setDstColorFactor(GlStateManager.DestFactor.ONE);
        material.getBlendMode().setSrcAlphaFactor(GlStateManager.SourceFactor.ONE);
        material.getBlendMode().setDstAlphaFactor(GlStateManager.DestFactor.ZERO);
        material.setDepthMask(false);
    }

    private static void glowTexture(MaterialSetting material) {
        material.setMaterial(new TextureMaterial(ResourceLocation.parse("minecraft:textures/particle/glow.png")));
    }

    private static Curve taperCurve(float head, float tail) {
        Curve curve = new Curve(0, head, 0, head, head, "trail position", "width");
        setCurves(curve, new ECBCurves(0, tail / head, 0.3F, tail / head + 0.1F, 0.7F, 0.6F, 1, 1));
        return curve;
    }

    /** 用 from→to 两端色重建目标渐变（2.x GradientColor 的 RGB 合并为 rgbP，直接拷点即可）。 */
    private static void copyGradient(GradientColor target, int from, int to) {
        GradientColor src = new GradientColor(from, to);
        target.getAP().clear();
        target.getAP().addAll(src.getAP());
        target.getRgbP().clear();
        target.getRgbP().addAll(src.getRgbP());
    }

    /**
     * 多段 RGB 渐变 + 统一 alpha 包络（出生淡入、末端淡出）。
     * 必须先清空默认控制点：new GradientColor() 自带纯白两端，
     * 直接 addRGB 会留重复点、插值命中默认白点（xlvb 已验证的坑）。
     */
    private static Gradient stopsGradient(float[][] stops) {
        Gradient gradient = new Gradient();
        GradientColor gc = gradient.getGradientColor();
        gc.getRgbP().clear();
        gc.getAP().clear();
        for (float[] s : stops) {
            gc.addRGB(s[0], s[1], s[2], s[3]);
        }
        gc.addAlpha(0.0F, 0.0F);
        gc.addAlpha(0.1F, 1.0F);
        gc.addAlpha(0.85F, 0.9F);
        gc.addAlpha(1.0F, 0.0F);
        return gradient;
    }
}