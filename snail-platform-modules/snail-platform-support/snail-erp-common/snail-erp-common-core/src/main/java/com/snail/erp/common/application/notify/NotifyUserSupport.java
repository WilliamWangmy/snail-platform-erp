package com.snail.erp.common.application.notify;

import com.snail.erp.common.config.CommonContext;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.error.CommonErrorCode;
import com.snail.platform.framework.security.principal.PlatformPrincipal;

/**
 * 通知「我的」接口的用户身份解析：只从安全上下文取当前登录用户，绝不接受请求参数传入的用户 ID。
 */
public final class NotifyUserSupport {

    private NotifyUserSupport() {
    }

    /**
     * 从安全上下文解析当前登录用户 ID，未认证时抛出框架 UNAUTHORIZED。
     *
     * @param context 可信上下文
     * @return 当前用户 ID
     */
    public static long requireUserId(CommonContext context) {
        PlatformPrincipal principal = context.currentPrincipal().orElse(null);
        if (principal == null || principal.userId() == null || principal.userId() <= 0) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED);
        }
        return principal.userId();
    }
}
