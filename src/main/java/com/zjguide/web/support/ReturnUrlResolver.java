package com.zjguide.web.support;

/**
 * 登录回跳地址的安全校验。
 *
 * <p>用于防御「开放重定向」漏洞：如果直接把用户传入的 returnUrl 交给 redirect，
 * 攻击者可构造 /login?returnUrl=https://evil.com 把用户引导到钓鱼站点。</p>
 *
 * <p>规则：只接受以单个 "/" 开头的站内路径，拒绝 "//evil.com"（协议相对地址）
 * 和任何带协议前缀的绝对地址。</p>
 */
public final class ReturnUrlResolver {

    /** 无法安全使用时的默认落地页。 */
    public static final String DEFAULT_TARGET = "/";

    private ReturnUrlResolver() {
    }

    /**
     * 校验并返回安全的站内路径。
     *
     * @param candidate 用户提供的回跳地址，可为 null
     * @return 安全的站内路径；不合法时返回 {@link #DEFAULT_TARGET}
     */
    public static String resolve(String candidate) {
        if (candidate == null) {
            return DEFAULT_TARGET;
        }
        String trimmed = candidate.trim();
        if (trimmed.isEmpty()) {
            return DEFAULT_TARGET;
        }
        // 必须是站内绝对路径：以 / 开头
        if (!trimmed.startsWith("/")) {
            return DEFAULT_TARGET;
        }
        // "//host" 会被浏览器当作协议相对地址，跳到外站
        if (trimmed.startsWith("//")) {
            return DEFAULT_TARGET;
        }
        // 反斜杠在部分浏览器中会被规范化为 /，同样可能构造外链
        if (trimmed.indexOf('\\') >= 0) {
            return DEFAULT_TARGET;
        }
        // 防止 /evil.com 这类变体
        if (trimmed.length() > 1 && (trimmed.charAt(1) == '/' || trimmed.charAt(1) == '\\')) {
            return DEFAULT_TARGET;
        }
        return trimmed;
    }
}
