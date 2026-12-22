package com.snail.platform.framework.web.i18n;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Accept-Language 请求头解析器。
 *
 * <p>按设计规则解析语言标签与 q 权重：</p>
 * <ul>
 * <li>按逗号拆项并解析语言标签与 q 权重，缺省 q=1；</li>
 * <li>按 q 从高到低稳定排序，同 q 保持原顺序；</li>
 * <li>q=0 表示明确不接受，不作为候选；</li>
 * <li>非法项（畸形标签、非法 q 值）忽略，不得当成显式不支持的语言；</li>
 * <li>通配符 {@code *} 表示接受默认语言，不产生候选。</li>
 * </ul>
 *
 * <p>候选标签统一规范化为 canonical BCP 47 Locale（如 zh-cn → zh-CN），
 * 交由 framework-i18n 的 {@code SupportedLocaleMatcher} 做最终匹配。</p>
 */
public class AcceptLanguageParser {

    /** 语言标签形状：1-8 字符的 language 与若干 1-8 字符字母数字子标签。 */
    private static final String LANGUAGE_TAG_REGEX = "[A-Za-z]{1,8}(?:-[A-Za-z0-9]{1,8})*";

    /** q 权重形状：0、0.xxx（至多三位小数）或 1、1.000，符合 RFC 9110 qvalue 定义。 */
    private static final String QVALUE_REGEX = "(?:0(?:\\.\\d{1,3})?|1(?:\\.0{1,3})?)";

    /** 通配符标签。 */
    private static final String WILDCARD = "*";

    /**
     * 解析 Accept-Language 请求头。
     *
     * @param acceptLanguageHeader 原始请求头，可为 null 或空白
     * @return 解析结果：按权重降序排列的显式候选与是否出现通配符
     */
    public ParsedAcceptLanguage parse(String acceptLanguageHeader) {
        // 缺失或空白请求头按空候选处理，由过滤器决定使用 default-locale
        if (acceptLanguageHeader == null || acceptLanguageHeader.isBlank()) {
            return new ParsedAcceptLanguage(List.of(), false);
        }
        List<WeightedCandidate> items = new ArrayList<>();
        boolean acceptsWildcard = false;
        for (String rawItem : acceptLanguageHeader.split(",")) {
            String item = rawItem.trim();
            if (item.isEmpty()) {
                continue;
            }
            String[] segments = item.split(";", -1);
            String tag = segments[0].trim();
            // 通配符只记录标记，不产生候选
            if (WILDCARD.equals(tag)) {
                acceptsWildcard = true;
                continue;
            }
            // 畸形标签整项忽略
            if (!tag.matches(LANGUAGE_TAG_REGEX)) {
                continue;
            }
            double weight = 1.0d;
            boolean invalid = false;
            boolean weightSeen = false;
            for (int i = 1; i < segments.length; i++) {
                String param = segments[i].trim();
                if (param.isEmpty()) {
                    continue;
                }
                int eq = param.indexOf('=');
                String name = eq > 0 ? param.substring(0, eq).trim() : param;
                if (!"q".equalsIgnoreCase(name)) {
                    // 未知参数按 RFC 语义忽略
                    continue;
                }
                String value = eq > 0 ? param.substring(eq + 1).trim() : "";
                // q 参数重复或取值非法时整项忽略
                if (weightSeen || invalid || !value.matches(QVALUE_REGEX)) {
                    invalid = true;
                    break;
                }
                weightSeen = true;
                weight = Double.parseDouble(value);
            }
            if (invalid) {
                continue;
            }
            // q=0 表示明确不接受该语言，不作为候选
            if (weight <= 0.0d) {
                continue;
            }
            Locale candidate = canonicalize(tag);
            if (candidate == null) {
                continue;
            }
            items.add(new WeightedCandidate(candidate, weight));
        }
        // List.sort 为稳定排序，同权重保持原顺序
        items.sort(Comparator.comparingDouble(WeightedCandidate::weight).reversed());
        List<Locale> candidates = items.stream().map(WeightedCandidate::locale).toList();
        return new ParsedAcceptLanguage(List.copyOf(candidates), acceptsWildcard);
    }

    /**
     * 解析结果。
     *
     * @param candidates 规范化后的显式候选 Locale，按 q 权重降序、同权重保持原顺序
     * @param acceptsWildcard 是否出现通配符（表示接受默认语言）
     */
    public record ParsedAcceptLanguage(List<Locale> candidates, boolean acceptsWildcard) {
        public ParsedAcceptLanguage {
            candidates = candidates == null ? List.of() : List.copyOf(candidates);
        }
    }

    private record WeightedCandidate(Locale locale, double weight) {
    }

    /**
     * 将原始标签规范化为 canonical BCP 47 Locale；无有效 language 时视为非法返回 null。
     */
    private Locale canonicalize(String tag) {
        Locale parsed = Locale.forLanguageTag(tag);
        String language = parsed.getLanguage();
        if (language.isEmpty() || "und".equalsIgnoreCase(language) || "root".equalsIgnoreCase(language)) {
            return null;
        }
        // toLanguageTag 统一大小写（如 zh-cn → zh-CN），再回读保证 Locale 形状规范
        return Locale.forLanguageTag(parsed.toLanguageTag());
    }
}
