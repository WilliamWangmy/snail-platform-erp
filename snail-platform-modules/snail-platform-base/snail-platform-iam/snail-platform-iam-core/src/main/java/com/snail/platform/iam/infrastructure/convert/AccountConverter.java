package com.snail.platform.iam.infrastructure.convert;

import com.snail.platform.iam.api.dto.account.AccountView;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

/**
 * 账号 PO → 视图映射器；String 状态/类型列由 MapStruct 经 valueOf 转枚举。
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface AccountConverter {

    /**
     * 账号主档转视图。
     *
     * @param po 账号 PO
     * @return 账号视图
     */
    @Mapping(target = "credentialVersion", ignore = true)
    AccountView toView(AccountPo po);
}
