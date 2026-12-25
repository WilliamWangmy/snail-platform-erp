package com.snail.platform.framework.cache;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 逻辑 key 的值语义与编码边界：不修改调用方输入、避免分隔符碰撞并按真实编码字节限长。
 */
class CacheKeyTest {

    /** 工厂只复制并规范化段，不得把去空白结果写回调用方数组。 */
    @Test
    void ofDoesNotMutateCallerSegments() {
        String[] input = {" order ", " 42\t"};

        CacheKey key = CacheKey.of(input);

        assertThat(input).containsExactly(" order ", " 42\t");
        assertThat(key.segments()).containsExactly("order", "42");
        assertThatThrownBy(() -> key.segments().add("other")).isInstanceOf(UnsupportedOperationException.class);
    }

    /** 冒号属于业务字符，不能作为未转义的结构分隔符使两种分段得到相同身份。 */
    @Test
    void colonContainingSegmentationsHaveDistinctIdentity() {
        CacheKey first = CacheKey.of("a:b", "c");
        CacheKey second = CacheKey.of("a", "b:c");

        assertThat(first).isNotEqualTo(second);
        assertThat(first.hashCode()).isNotEqualTo(second.hashCode());
        assertThat(CacheKey.of(" a:b ", "c")).isEqualTo(first);
    }

    /** 按百分号编码后的真实字节数限长：少量中文规范化后很短，但编码可能远超原始字符数。 */
    @Test
    void encodedByteLengthIsValidatedInsteadOfRawIdentityLength() {
        String accepted = "中".repeat(113);
        assertThat(CacheKey.of(accepted).segments()).containsExactly(accepted);

        String overLimit = "中".repeat(114);
        assertThat(overLimit).hasSizeLessThan(CacheKey.MAX_ENCODED_BYTES);
        assertThatThrownBy(() -> CacheKey.of(overLimit))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("too long");
    }

    /** 多段编码之间的分隔符同样占用物理字节预算，防止逐段通过但总长越界。 */
    @Test
    void separatorsAreIncludedInEncodedByteBudget() {
        String segment = "中".repeat(28);
        assertThat(CacheKey.of(segment, segment, segment, segment).segments()).hasSize(4);
        assertThatThrownBy(() -> CacheKey.of("中".repeat(29), "中".repeat(29), "中".repeat(29), "中".repeat(29)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("too long");
    }
}
