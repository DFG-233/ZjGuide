package com.zjguide.engine;

/**
 * 兼容校验结论级别。
 */
public enum CompatLevel {
    /** 物理上装不起来，方案无效 */
    BLOCK,
    /** 能装，但存在性能或体验损失 */
    WARN,
    /** 通过 */
    OK
}
