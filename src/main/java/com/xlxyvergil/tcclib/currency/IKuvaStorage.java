package com.xlxyvergil.tcclib.currency;

/**
 * 赤毒存储接口：{@code long} 精度、可选容量上限、默认只能进不能出。
 *
 * <p>裂罅工作台把它当作内部对象持有（不注册任何能力），因此这里的契约只服务于
 * {@link KuvaStorage} 的实现与调用方，不需要序列化。</p>
 */
public interface IKuvaStorage {

    /** 当前存量。 */
    long getKuva();

    /** 直接设置存量（会夹到 [0, capacity] 并触发变更回调）。 */
    void setKuva(long amount);

    /** 容量上限。 */
    long getCapacity();

    /** 插入，返回实际接收量；{@code simulate} 为真时只计算不写入。 */
    long insert(long amount, boolean simulate);

    /** 抽取，返回实际取出量；{@code simulate} 为真时只计算不写入。 */
    long extract(long amount, boolean simulate);

    /** 是否允许抽取。 */
    boolean canExtract();

    /** 是否允许插入。 */
    boolean canInsert();
}
