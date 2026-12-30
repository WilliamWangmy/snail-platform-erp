package com.snail.erp.common.application.notify;

import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.config.CommonProperties;
import com.snail.platform.framework.core.error.BizException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * 站内信跳转链接校验：仅允许站内相对路径或受信任协议的绝对地址。
 *
 * <p>相对路径必须以单个 {@code /} 开头且不含反斜杠/协议相对形式；绝对地址的 scheme 必须命中
 * {@code allowedLinkSchemes}，http/https 绝对地址还必须在非空的 {@code allowedLinkHosts} 中命中主机
 * （支持 {@code *.domain} 后缀通配）。</p>
 */
@Component
public class NotifyLinkValidator {

    /** 配置属性。 */
    private final CommonProperties properties;

    /**
     * 创建链接校验器。
     *
     * @param properties 配置属性
     */
    public NotifyLinkValidator(CommonProperties properties) {
        this.properties = properties;
    }

    /**
     * 校验链接；为空视为合法（无跳转链接）。
     *
     * @param linkUrl 原始链接
     * @throws BizException 链接超长或不被允许时抛出 COMMON_NOTIFY_LINK_NOT_ALLOWED
     */
    public void validate(String linkUrl) {
        if (linkUrl == null || linkUrl.isBlank()) {
            return;
        }
        CommonProperties.Notify cfg = properties.getNotify();
        String link = linkUrl.trim();
        if (link.length() > cfg.getMaxLinkLength()) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_LINK_NOT_ALLOWED);
        }
        if (link.startsWith("/")) {
            // 站内相对路径：禁止 //host 与 /\host 这类协议相对跳转
            if (link.startsWith("//") || link.startsWith("/\\") || link.contains("\\")) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_LINK_NOT_ALLOWED);
            }
            return;
        }
        URI uri;
        try {
            uri = new URI(link);
        } catch (URISyntaxException ex) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_LINK_NOT_ALLOWED);
        }
        String scheme = uri.getScheme();
        if (scheme == null || !uri.isAbsolute()) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_LINK_NOT_ALLOWED);
        }
        String lowerScheme = scheme.toLowerCase(Locale.ROOT);
        List<String> allowedSchemes = cfg.getAllowedLinkSchemes();
        boolean schemeAllowed = allowedSchemes != null
                && allowedSchemes.stream().anyMatch(s -> s != null && s.equalsIgnoreCase(lowerScheme));
        if (!schemeAllowed) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_LINK_NOT_ALLOWED);
        }
        if ("http".equals(lowerScheme) || "https".equals(lowerScheme)) {
            String host = uri.getHost();
            if (host == null || host.isBlank() || uri.getRawUserInfo() != null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_LINK_NOT_ALLOWED);
            }
            List<String> allowedHosts = cfg.getAllowedLinkHosts();
            // 未显式配置外部主机白名单时拒绝所有外部 http/https 跳转，避免任意链接跳转与钓鱼风险
            boolean hostMatch = allowedHosts != null
                    && allowedHosts.stream().anyMatch(pattern -> matchesHost(pattern, host));
            if (!hostMatch) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_LINK_NOT_ALLOWED);
            }
        }
    }

    /**
     * 判断主机是否命中白名单项：{@code *.example.com} 匹配子域，其余按不区分大小写精确匹配。
     *
     * @param pattern 白名单项
     * @param host 实际主机
     * @return 是否命中
     */
    private boolean matchesHost(String pattern, String host) {
        if (pattern == null || pattern.isBlank()) {
            return false;
        }
        String p = pattern.trim().toLowerCase(Locale.ROOT);
        String h = host.toLowerCase(Locale.ROOT);
        if (p.startsWith("*.")) {
            String suffix = p.substring(1);
            return h.endsWith(suffix) && h.length() > suffix.length();
        }
        return p.equals(h);
    }
}
