package com.zjguide.service.hardware;

import java.text.Normalizer;
import java.util.Locale;

/**
 * 硬件搜索归一化（H03，FR-HW-02 / FR-HW-06）。
 *
 * <p>与 {@code hardware_alias.alias_norm} 的种子口径保持一致：全半角统一、统一小写、去空格、去连字符。
 * 搜索时对查询词与型号、品牌用同一规则，别名直接用库里存好的 {@code alias_norm}，
 * 保证「存」与「查」只有一套规则。</p>
 */
public final class HardwareSearchNormalizer {

    private HardwareSearchNormalizer() {
    }

    /** 归一化：NFKC → 小写 → 去空白 → 去连字符。null 按空串处理。 */
    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String text = Normalizer.normalize(raw, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        StringBuilder normalized = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.isWhitespace(ch) || isDash(ch)) {
                continue;
            }
            normalized.append(ch);
        }
        return normalized.toString();
    }

    /** 各类连字符 / 破折号，NFKC 之外再兜底一次。 */
    private static boolean isDash(char ch) {
        return ch == '-' || ch == '\u2010' || ch == '\u2011' || ch == '\u2012'
                || ch == '\u2013' || ch == '\u2014' || ch == '\u2015'
                || ch == '\u2212' || ch == '\uFE63' || ch == '\uFF0D';
    }
}
