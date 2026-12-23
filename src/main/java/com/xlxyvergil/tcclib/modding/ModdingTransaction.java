package com.xlxyvergil.tcclib.modding;

/**
 * 卡槽事务的写入/退款保障（纯 Java，无 Minecraft 依赖，便于回归测试）。
 *
 * <p>服务端事务在调用本类之前已经扣除了 1 份材料（{@link ModdingMaterials#consumeOne}）。随后写 NBT 时：
 * 返回 {@code false}（写失败/只读/损坏态拒绝）或抛出任何异常（包括旧版空标签 NPE 这类 {@link RuntimeException}）
 * 都必须调用且只调用一次 {@code refund}，把材料还回玩家，绝不出现「已扣料但状态未写」。</p>
 */
public final class ModdingTransaction {

    /** NBT 写入动作：返回是否成功。 */
    @FunctionalInterface
    public interface Writer {
        boolean write();
    }

    /** 材料退回动作（无返回值）。 */
    @FunctionalInterface
    public interface Action {
        void run();
    }

    private ModdingTransaction() {
    }

    /**
     * 执行写入；仅在写入返回 true 时不退款。写入返回 false、抛出 {@link RuntimeException} 或 {@link Error}
     * 时都先执行一次退款（Error 在退款后原样重抛，RuntimeException 被吸收并返回 false）。
     *
     * @return 写入是否成功（true 表示不退款）
     */
    public static boolean writeOrRefund(Writer writer, Action refund) {
        if (writer == null) {
            throw new IllegalArgumentException("writer cannot be null");
        }
        boolean written;
        try {
            written = writer.write();
        } catch (Throwable failure) {
            if (refund != null) {
                try {
                    refund.run();
                } catch (Throwable refundFailure) {
                    failure.addSuppressed(refundFailure);
                }
            }
            if (failure instanceof Error error) {
                throw error;
            }
            return false;
        }
        if (!written) {
            if (refund != null) {
                refund.run();
            }
            return false;
        }
        return true;
    }
}
