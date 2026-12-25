package com.snail.platform.framework.data;

import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.snail.platform.framework.data.mybatis.SortWhitelist;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * 排序白名单列名判重的单元测试。
 */
class SortWhitelistTest {

    @Test
    void uniqueKeyMatchesQualifiedFieldIgnoringQualifierAndAsciiCase() {
        SortWhitelist whitelist = SortWhitelist.builder("t.ID")
                .allow("code", "t.code")
                .allow("id", "t.id")
                .build();

        List<OrderItem> orders = whitelist.resolve(List.of(
                new SortWhitelist.SortRequest("code", "asc"),
                new SortWhitelist.SortRequest("id", "desc")));

        assertThat(orders).extracting(OrderItem::getColumn, OrderItem::isAsc)
                .containsExactly(tuple("t.code", true), tuple("t.id", false));
    }

    @Test
    void missingUniqueKeyIsStillAppended() {
        SortWhitelist whitelist = SortWhitelist.builder("t.id")
                .allow("code", "t.code")
                .build();

        assertThat(whitelist.resolve(List.of(new SortWhitelist.SortRequest("code", "asc"))))
                .extracting(OrderItem::getColumn, OrderItem::isAsc)
                .containsExactly(tuple("t.code", true), tuple("t.id", true));
    }
}
