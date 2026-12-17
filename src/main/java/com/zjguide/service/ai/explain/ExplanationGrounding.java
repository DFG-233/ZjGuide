package com.zjguide.service.ai.explain;

import com.zjguide.engine.CandidateHardware;
import com.zjguide.engine.RecommendedBuild;
import com.zjguide.engine.Slot;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 选型解释 grounding 校验（FR-AI-07）。
 *
 * <p>事实清单来自当前方案的 picks 与总价：品牌、型号、价格、性能分。
 * 校验不通过时调用方必须整段回退模板文案。</p>
 */
public final class ExplanationGrounding {

    private static final int MAX_REASON_LENGTH = 80;
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._+\\-]*");
    private static final Pattern SENTENCE_BREAK = Pattern.compile("[。！？!?；;]");
    private static final String PROMISE_WORDS = "保证|绝对|必买|闭眼入|百分百|100%|稳赚|必赚|无条件|一定会|必须买";
    private static final String UNIT_CHARS = "元块万千百￥¥瓦Ww度年月天gGtT兆寸%％核";

    private ExplanationGrounding() {
    }

    /**
     * 校验整套方案的解释文案。
     *
     * @return null 表示通过；否则返回回退原因（安全文案，不含敏感数据）
     */
    public static String validate(RecommendedBuild build, Map<Slot, String> explanations) {
        if (build == null || explanations == null) {
            return "缺少解释";
        }
        Map<Slot, CandidateHardware> picks = build.picks();
        if (picks == null || picks.isEmpty()) {
            return "方案没有配件";
        }
        if (!explanations.keySet().equals(picks.keySet())) {
            return "解释槽位与方案不一致";
        }

        Facts facts = Facts.of(build);
        for (Map.Entry<Slot, CandidateHardware> entry : picks.entrySet()) {
            String reason = explanations.get(entry.getKey());
            if (reason == null || reason.isBlank()) {
                return "槽位 " + entry.getKey().name() + " 解释为空";
            }
            String error = validateReason(reason.trim(), facts);
            if (error != null) {
                return "槽位 " + entry.getKey().name() + " " + error;
            }
        }
        return null;
    }

    static String validateReason(String reason, Facts facts) {
        if (reason.contains("\n") || reason.contains("\r")) {
            return "解释不是单句";
        }
        if (reason.length() > MAX_REASON_LENGTH) {
            return "解释超过 " + MAX_REASON_LENGTH + " 字";
        }
        if (countSentences(reason) > 1) {
            return "解释包含多条句子";
        }
        if (reason.matches(".*(" + PROMISE_WORDS + ").*")) {
            return "解释包含购买承诺";
        }

        Matcher matcher = TOKEN.matcher(reason);
        while (matcher.find()) {
            String token = stripTrailingPunctuation(matcher.group());
            if (token.isEmpty()) {
                continue;
            }
            String lower = token.toLowerCase(Locale.ROOT);
            boolean hasLetter = lower.chars().anyMatch(Character::isLetter);
            boolean hasDigit = lower.chars().anyMatch(Character::isDigit);
            if (hasLetter && hasDigit) {
                if (!facts.tokens.contains(lower)) {
                    return "解释含清单外型号 " + token;
                }
            } else if (hasDigit && token.length() >= 3 && token.length() <= 5) {
                if (!facts.numbers.contains(lower) && !followedByUnit(reason, matcher.end())) {
                    return "解释含清单外数字 " + token;
                }
            }
        }
        return null;
    }

    private static int countSentences(String reason) {
        String[] parts = SENTENCE_BREAK.split(reason);
        int count = 0;
        for (String part : parts) {
            if (!part.isBlank()) {
                count++;
            }
        }
        return Math.max(count, 1);
    }

    private static String stripTrailingPunctuation(String token) {
        int end = token.length();
        while (end > 0 && "._+-.".indexOf(token.charAt(end - 1)) >= 0) {
            end--;
        }
        return token.substring(0, end);
    }

    private static boolean followedByUnit(String reason, int end) {
        int index = end;
        while (index < reason.length() && Character.isWhitespace(reason.charAt(index))) {
            index++;
        }
        return index < reason.length() && UNIT_CHARS.indexOf(reason.charAt(index)) >= 0;
    }

    /** 当前方案的事实清单：型号 token 与数字集合。 */
    static final class Facts {
        final Set<String> tokens = new HashSet<>();
        final Set<String> numbers = new HashSet<>();

        static Facts of(RecommendedBuild build) {
            Facts facts = new Facts();
            for (CandidateHardware pick : build.picks().values()) {
                facts.addText(pick.brand());
                facts.addText(pick.model());
                facts.addDecimal(pick.price());
                if (pick.perfScore() != null) {
                    facts.numbers.add(String.valueOf(pick.perfScore()));
                }
            }
            facts.addDecimal(build.totalPrice());
            return facts;
        }

        private void addText(String text) {
            if (text == null) {
                return;
            }
            String lower = text.toLowerCase(Locale.ROOT).trim();
            if (!lower.isEmpty()) {
                tokens.add(lower);
            }
            Matcher matcher = TOKEN.matcher(text);
            while (matcher.find()) {
                String token = stripTrailingPunctuation(matcher.group()).toLowerCase(Locale.ROOT);
                if (!token.isEmpty()) {
                    tokens.add(token);
                    for (String part : token.split("[^0-9]+")) {
                        if (!part.isEmpty()) {
                            numbers.add(part);
                        }
                    }
                }
            }
        }

        private void addDecimal(BigDecimal value) {
            if (value == null) {
                return;
            }
            String plain = value.stripTrailingZeros().toPlainString();
            if (plain.contains(".")) {
                numbers.add(plain.substring(0, plain.indexOf('.')));
                numbers.add(plain.replace(".", ""));
            }
            numbers.add(plain);
        }
    }

    static List<String> tokenize(String text) {
        List<String> result = new ArrayList<>();
        if (text == null) {
            return result;
        }
        Matcher matcher = TOKEN.matcher(text);
        while (matcher.find()) {
            result.add(matcher.group());
        }
        return result;
    }
}
