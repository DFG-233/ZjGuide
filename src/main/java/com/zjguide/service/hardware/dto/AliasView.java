package com.zjguide.service.hardware.dto;

/**
 * 别名视图（H03）：后台维护用，原样带出归一化后的检索键。
 */
public record AliasView(Long id, Long hardwareId, String alias, String aliasNorm) {
}
