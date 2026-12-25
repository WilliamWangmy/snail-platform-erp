package com.snail.platform.framework.excel.i18n;

import com.snail.platform.framework.excel.ExcelTextResolver;
import com.snail.platform.framework.i18n.I18nMessageResolver;
import java.util.Objects;

/**
 * 可选的 framework-i18n 适配器，把消息 key 交给框架统一消息解析器。
 *
 * <p>只有业务显式构造本类时才需要 framework-i18n 在运行期存在，保持 excel 模块对 i18n 的可选依赖。</p>
 */
public final class I18nExcelTextResolver implements ExcelTextResolver {

    /** 框架统一消息解析器，负责按当前区域解析消息 key。 */
    private final I18nMessageResolver messageResolver;

    /**
     * 构造适配器。
     *
     * @param messageResolver 框架消息解析器，不能为空
     */
    public I18nExcelTextResolver(I18nMessageResolver messageResolver) {
        this.messageResolver = Objects.requireNonNull(messageResolver, "messageResolver must not be null");
    }

    @Override
    public String resolve(String key) {
        // 统一消息解析器在缺少资源时按其约定回退，不在本适配器内拼接业务文案
        return messageResolver.resolve(key);
    }
}
