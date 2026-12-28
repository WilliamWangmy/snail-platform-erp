package com.snail.platform.iam.domain;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.error.IamErrorCode;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 权限码策略：格式、长度与禁配规则的全域唯一入口（详细设计 §4.6）。
 *
 * <p>权限码为三段式 &lt;domain&gt;:&lt;resource&gt;:&lt;action&gt;；禁止通配符、
 * 禁止空白段、禁止以角色名代替权限码。</p>
 */
@Component
public class PermissionCodePolicy {

    /** 三段式格式：段以小写字母开头，允许小写字母、数字及段内连字符；段间以冒号分隔。 */
    private static final Pattern FORMAT =
            Pattern.compile("[a-z][a-z0-9]*(?:-[a-z0-9]+)*(?::[a-z][a-z0-9]*(?:-[a-z0-9]+)*){2}");
    /** 权限码最大长度，与 iam_permission.permission_code 列宽一致。 */
    private static final int MAX_LENGTH = 128;

    /**
     * 校验权限码格式；仅做语法校验，全域唯一性由服务层查库保证。
     *
     * @param permissionCode 待校验权限码
     * @throws BizException 格式非法时抛出 IAM_PERMISSION_CODE_INVALID
     */
    public void validate(String permissionCode) {
        if (permissionCode == null || permissionCode.isBlank()) {
            throw new BizException(IamErrorCode.PERMISSION_CODE_INVALID);
        }
        String trimmed = permissionCode.trim();
        if (trimmed.length() > MAX_LENGTH || !FORMAT.matcher(trimmed).matches()) {
            throw new BizException(IamErrorCode.PERMISSION_CODE_INVALID);
        }
        // 显式拒绝任何通配语义，防止通配授权借格式校验漏网
        if (trimmed.contains("*") || trimmed.contains("?")) {
            throw new BizException(IamErrorCode.PERMISSION_CODE_INVALID);
        }
    }

    /**
     * 校验令牌权限码集合：去重、排序、上限校验，超限拒绝签发（不静默截断）。
     *
     * @param codes 原始权限码集合
     * @param maxPerToken 令牌权限码上限
     * @return 去重升序后的权限码列表
     * @throws BizException 含非法码或超限时抛出对应错误码
     */
    public java.util.List<String> assembleTokenPermissions(java.util.Collection<String> codes, int maxPerToken) {
        // 先做单码格式校验并收集，再统一判重排序
        java.util.TreeSet<String> distinct = new java.util.TreeSet<>();
        for (String code : codes) {
            validate(code);
            distinct.add(code.trim());
        }
        if (distinct.size() > maxPerToken) {
            // 超限属签发侧系统错误：拒绝签发并依赖调用方告警，不静默截断
            throw new BizException(IamErrorCode.PERMISSION_BUDGET_EXCEEDED);
        }
        return java.util.List.copyOf(distinct);
    }

    /**
     * 返回权限码最大长度。
     *
     * @return 最大长度
     */
    public int maxLength() {
        return MAX_LENGTH;
    }
}
