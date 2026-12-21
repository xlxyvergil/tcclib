package com.xlxyvergil.tcclib.weapon.api;

/**
 * 改装件安装准入的附加校验器（函数式接口，通用中性）。
 *
 * <p>只回答「这次放入是否允许」；不修改上下文、不负责扣料或写盘。
 * 通过 {@link WeaponModInstallRules#register(int, WeaponModInstallValidator)} 注册后，
 * 会在 {@code TeshinModSession.canInstall} 原有全部检查通过之后被调用。</p>
 */
@FunctionalInterface
public interface WeaponModInstallValidator {

    /**
     * @param context 本次放入的只读快照（武器、目标位、候选卡、全部槽位当前卡、查看者）
     * @return {@code true} 放行；{@code false} 拒绝
     */
    boolean canInstall(WeaponModInstallContext context);
}
