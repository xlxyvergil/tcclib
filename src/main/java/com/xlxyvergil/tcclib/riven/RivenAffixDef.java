package com.xlxyvergil.tcclib.riven;

import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import javax.annotation.Nullable;
import java.util.Locale;

/** 数据包中的词条定义：属性名、compute、sign、两段幅度区间与抽取权重。 */
public final class RivenAffixDef {

    /** 加法，tooltip 显示原始数字。 */
    public static final String COMPUTE_ADD = "add";
    /** 基于基础值乘算，tooltip 显示百分比。 */
    public static final String COMPUTE_MULTIPLY_BASE = "multiply_base";
    /** 累加乘算，tooltip 显示百分比。 */
    public static final String COMPUTE_MULTIPLY = "multiply";

    public static final String DEFAULT_COMPUTE = COMPUTE_MULTIPLY_BASE;

    /** 输出 +幅度。 */
    public static final String SIGN_POSITIVE = "positive";
    /** 输出 -幅度。 */
    public static final String SIGN_NEGATIVE = "negative";

    public static final String DEFAULT_SIGN = SIGN_POSITIVE;

    private final String id;
    private final String attr;
    private final double buffMin;
    private final double buffMax;
    private final double debuffMin;
    private final double debuffMax;
    private final double chance;
    private final String compute;
    private final String sign;

    public RivenAffixDef(String id, String attr,
                         double buffMin, double buffMax,
                         double debuffMin, double debuffMax,
                         double chance,
                         String compute, String sign) {
        this.id = id;
        this.attr = attr;
        this.buffMin = buffMin;
        this.buffMax = buffMax;
        this.debuffMin = debuffMin;
        this.debuffMax = debuffMax;
        this.chance = chance;
        this.compute = normalizeCompute(compute);
        this.sign = normalizeSign(sign);
    }

    public static boolean isValidCompute(@Nullable String compute) {
        return COMPUTE_ADD.equals(compute)
                || COMPUTE_MULTIPLY_BASE.equals(compute)
                || COMPUTE_MULTIPLY.equals(compute);
    }

    /** 非法或缺省回退 multiply_base。 */
    public static String normalizeCompute(@Nullable String compute) {
        if (compute == null) {
            return DEFAULT_COMPUTE;
        }
        String key = compute.trim().toLowerCase(Locale.ROOT);
        return isValidCompute(key) ? key : DEFAULT_COMPUTE;
    }

    /** 由 compute 映射属性操作。 */
    public static AttributeModifier.Operation operationFor(@Nullable String compute) {
        return switch (normalizeCompute(compute)) {
            case COMPUTE_MULTIPLY -> AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
            case COMPUTE_MULTIPLY_BASE -> AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
            default -> AttributeModifier.Operation.ADD_VALUE;
        };
    }

    public static boolean isValidSign(@Nullable String sign) {
        return SIGN_POSITIVE.equals(sign) || SIGN_NEGATIVE.equals(sign);
    }

    /** 非法或缺省回退 positive。 */
    public static String normalizeSign(@Nullable String sign) {
        if (sign == null) {
            return DEFAULT_SIGN;
        }
        String key = sign.trim().toLowerCase(Locale.ROOT);
        return isValidSign(key) ? key : DEFAULT_SIGN;
    }

    /**
     * 把 buff 的两个端点排成 弱端 → 强端，两端都必须落在有益一侧。
     *
     * @return 排好序的端点，非法时返回 null
     */
    @Nullable
    public static double[] orderBuff(double x, double y, @Nullable String sign) {
        return orderBand(x, y, sign, true);
    }

    /**
     * 把 debuff 的两个端点排成 轻端 → 重端，两端都必须落在有害一侧。
     *
     * @return 排好序的端点，非法时返回 null
     */
    @Nullable
    public static double[] orderDebuff(double x, double y, @Nullable String sign) {
        return orderBand(x, y, sign, false);
    }

    @Nullable
    private static double[] orderBand(double x, double y, @Nullable String sign, boolean beneficial) {
        double dir = isNegativeSign(sign) ? -1.0D : 1.0D;
        double bx = dir * x;
        double by = dir * y;
        if (bx == 0.0D || by == 0.0D || bx == by) {
            return null;
        }
        if (beneficial ? (bx < 0.0D || by < 0.0D) : (bx > 0.0D || by > 0.0D)) {
            return null;
        }
        boolean xFirst = beneficial ? bx < by : bx > by;
        return xFirst ? new double[]{x, y} : new double[]{y, x};
    }

    /** sign 是否表示数值越小越好。 */
    public static boolean isNegativeSign(@Nullable String sign) {
        return SIGN_NEGATIVE.equals(normalizeSign(sign));
    }

    public String id() {
        return this.id;
    }

    @Nullable
    public String attr() {
        return this.attr;
    }

    /** 有益段弱端。 */
    public double buffMin() {
        return this.buffMin;
    }

    /** 有益段强端。 */
    public double buffMax() {
        return this.buffMax;
    }

    /** 有害段轻端。 */
    public double debuffMin() {
        return this.debuffMin;
    }

    /** 有害段重端。 */
    public double debuffMax() {
        return this.debuffMax;
    }

    public double buffSpan() {
        return this.buffMax - this.buffMin;
    }

    public double debuffSpan() {
        return this.debuffMax - this.debuffMin;
    }

    /** 抽取权重，解析期已保证大于 0。 */
    public double chance() {
        return this.chance;
    }

    public String compute() {
        return this.compute;
    }

    public String sign() {
        return this.sign;
    }

    /** 数值是否取负。 */
    public boolean isNegativeSign() {
        return SIGN_NEGATIVE.equals(this.sign);
    }

    public AttributeModifier.Operation operation() {
        return operationFor(this.compute);
    }

    public boolean supports(RivenType type) {
        return this.attr != null && !this.attr.isEmpty();
    }

    @Nullable
    public String attrFor(RivenType type) {
        return this.attr;
    }
}
