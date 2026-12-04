package com.xlxyvergil.tcclib.gun;

import com.xlxyvergil.tcclib.util.GunTypeChecker;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 枪型门禁：把「这件饰品当前是否该生效」的枪型判定收敛成可传值的对象。
 * <p>
 * 语义与 {@code BaseCurioItem.matchesRestriction} / {@code matchesRestrictionEitherHand} 完全一致，
 * 只是把「读哪只手的持物」拆成显式选项，避免各个内容模组各写一份三段判定：
 * </p>
 * <ul>
 *     <li>限制为空 → 无条件通过；</li>
 *     <li>限制只含 {@code "melee"} → 看手持近战武器；</li>
 *     <li>限制等于 {@link GunTypeChecker#ALL_GUN_TYPES_LIST} → 任意 TACZ 枪械；</li>
 *     <li>其余 → 配置内的枪械类型集合（DMR 归一为 rifle）。</li>
 * </ul>
 * <p>
 * 本类只做判定、不碰 TACZ 事件；{@link GunTriggers} 在派发回调前用 {@link #of(List)} 构造门禁并调用
 * {@link #test(LivingEntity)}，保证「枪型不符」的饰品不会收到回调。
 * </p>
 */
public final class WeaponGate {

    /** 近战武器的类型标记，与饰品配置里写死的字符串保持同一份口径。 */
    private static final String MELEE = "melee";

    private final List<String> gunTypes;
    private final boolean eitherHand;

    private WeaponGate(List<String> gunTypes, boolean eitherHand) {
        this.gunTypes = List.copyOf(gunTypes);
        this.eitherHand = eitherHand;
    }

    /** 只看主手的枪型门禁。 */
    public static WeaponGate mainHand(String... gunTypes) {
        return new WeaponGate(List.of(gunTypes), false);
    }

    /** 主手或副手任一满足即可的枪型门禁（气息遮蔽、生命恢复这类被动用）。 */
    public static WeaponGate eitherHand(String... gunTypes) {
        return new WeaponGate(List.of(gunTypes), true);
    }

    /** 任意 TACZ 枪械（主手）。 */
    public static WeaponGate anyGun() {
        return new WeaponGate(GunTypeChecker.ALL_GUN_TYPES_LIST, false);
    }

    /** 手持近战武器（主手）；对应配置里只写了 {@code "melee"} 的情形。 */
    public static WeaponGate melee() {
        return new WeaponGate(List.of(MELEE), false);
    }

    /**
     * 从饰品声明的武器类型限制构造门禁；{@code null} 或空表即无限制。
     * <p>这里刻意接受 {@code null}：{@code BaseCurioItem.getWeaponTypeRestriction(ItemStack)}
     * 的默认实现就返回 {@code null}，调用侧不必自己判空。</p>
     */
    public static WeaponGate of(@Nullable List<String> gunTypes) {
        if (gunTypes == null || gunTypes.isEmpty()) {
            return new WeaponGate(List.of(), false);
        }
        return new WeaponGate(gunTypes, false);
    }

    /** 判定佩戴者当前是否通过门禁；实体为 {@code null} 时一律不通过。 */
    public boolean test(@Nullable LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        if (gunTypes.isEmpty()) {
            return true;
        }
        if (gunTypes.size() == 1 && MELEE.equals(gunTypes.get(0))) {
            return eitherHand
                ? GunTypeChecker.isHoldingMeleeWeaponEitherHand(entity)
                : GunTypeChecker.isHoldingMeleeWeapon(entity);
        }
        if (gunTypes.equals(GunTypeChecker.ALL_GUN_TYPES_LIST)) {
            return eitherHand
                ? GunTypeChecker.isHoldingValidGunTypeEitherHand(entity, GunTypeChecker.ALL_GUN_TYPES)
                : GunTypeChecker.isHoldingAnyGun(entity);
        }
        return eitherHand
            ? GunTypeChecker.isHoldingConfiguredGunTypesEitherHand(entity, gunTypes)
            : GunTypeChecker.isHoldingConfiguredGunTypes(entity, gunTypes);
    }

    /** 门禁登记的武器类型（不可变）；空表表示无限制。 */
    public List<String> gunTypes() {
        return gunTypes;
    }

    /** 是否为主手或副手任一满足。 */
    public boolean isEitherHand() {
        return eitherHand;
    }
}
