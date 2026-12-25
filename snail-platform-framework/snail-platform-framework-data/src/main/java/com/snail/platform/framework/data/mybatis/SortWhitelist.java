package com.snail.platform.framework.data.mybatis;

import com.baomidou.mybatisplus.core.metadata.OrderItem;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 单个分页查询的排序白名单。列名由服务端声明并作为受信任值生成 OrderItem，不接受输入中的 SQL 片段。
 */
public final class SortWhitelist {

    /** 受信任列名格式：单个标识符，或“表/别名.列”形式的限定列。 */
    private static final Pattern COLUMN = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?");

    /** 逻辑字段名到白名单字段定义的映射，已冻结。 */
    private final Map<String, Field> fields;
    /** 未传入排序请求时使用的默认排序字段。 */
    private final List<Field> defaults;
    /** 终态稳定排序使用的唯一键列，保证分页结果顺序确定。 */
    private final String uniqueKeyColumn;

    /**
     * 拷贝并冻结白名单，同时校验唯一键列格式及默认排序字段均已登记。
     *
     * @param fields 已登记的逻辑字段映射
     * @param defaults 默认排序字段
     * @param uniqueKeyColumn 唯一键列
     * @throws IllegalArgumentException 唯一键列格式非法或默认排序字段未登记
     */
    private SortWhitelist(Map<String, Field> fields, List<Field> defaults, String uniqueKeyColumn) {
        this.fields = Map.copyOf(fields);
        this.defaults = List.copyOf(defaults);
        this.uniqueKeyColumn = requireColumn(uniqueKeyColumn, "uniqueKeyColumn");
        for (Field field : this.defaults) {
            // 默认排序也必须来自白名单，避免构建出无法解析的白名单
            if (!this.fields.containsKey(field.logicalName())) {
                throw new IllegalArgumentException("unknown default sort field: " + field.logicalName());
            }
        }
    }

    /** 创建排序白名单构建器，唯一键列必须由查询显式声明。 */
    public static Builder builder(String uniqueKeyColumn) {
        return new Builder(uniqueKeyColumn);
    }

    /**
     * 解析请求排序；未提供排序时使用默认排序，最后始终以唯一键作为终态排序。
     *
     * @param requests 请求逻辑字段与方向，可为空
     * @return 由受信任固定列构造的排序项
     * @throws IllegalArgumentException 排序字段为空、未登记或方向非法
     */
    public List<OrderItem> resolve(List<SortRequest> requests) {
        // 未提供排序时回退默认排序，否则完全按请求解析
        List<SortRequest> selected = requests == null || requests.isEmpty()
                ? defaults.stream().map(field -> new SortRequest(field.logicalName(), field.direction())).toList()
                : requests;
        java.util.ArrayList<OrderItem> orders = new java.util.ArrayList<>();
        boolean hasUnique = false;
        for (SortRequest request : selected) {
            if (request == null || request.field() == null) {
                throw new IllegalArgumentException("sort field must not be null");
            }
            // 只按请求的逻辑名查表，OrderItem 的列名永远取自白名单而非请求
            Field field = fields.get(request.field());
            if (field == null) {
                throw new IllegalArgumentException("unsupported sort field: " + request.field());
            }
            // 请求未指定方向时采用字段声明的默认方向
            String direction = request.direction() == null || request.direction().isBlank()
                    ? field.direction()
                    : request.direction();
            boolean asc = parseDirection(direction);
            orders.add(asc ? OrderItem.asc(field.column()) : OrderItem.desc(field.column()));
            // 记录排序中是否已包含唯一键，已包含时不再重复追加
            // 限定名与未限定名指向同一列，忽略表限定和 ASCII 大小写后再判重。
            hasUnique |= unqualified(field.column()).equals(unqualified(uniqueKeyColumn));
        }
        if (!hasUnique) {
            // 缺省时追加唯一键升序，作为稳定分页的终态排序键
            orders.add(OrderItem.asc(uniqueKeyColumn));
        }
        return List.copyOf(orders);
    }

    /**
     * 取列名的未限定形式并统一大小写，用于稳定排序键的判重。
     *
     * @param column 已校验的列名
     * @return 小写的未限定列名
     */
    private static String unqualified(String column) {
        int separator = column.lastIndexOf('.');
        return (separator < 0 ? column : column.substring(separator + 1)).toLowerCase(Locale.ROOT);
    }

    /**
     * 解析排序方向，忽略大小写。
     *
     * @param direction 方向文本
     * @return true 为升序，false 为降序
     * @throws IllegalArgumentException 不是 asc 或 desc
     */
    private static boolean parseDirection(String direction) {
        if ("asc".equalsIgnoreCase(direction)) {
            return true;
        }
        if ("desc".equalsIgnoreCase(direction)) {
            return false;
        }
        throw new IllegalArgumentException("unsupported sort direction: " + direction);
    }

    /**
     * 校验列名符合受信任的标识符或限定列格式。
     *
     * @param column 待校验列名
     * @param name 用于报错的参数名
     * @return 原列名
     * @throws IllegalArgumentException 列名为空或格式非法
     */
    private static String requireColumn(String column, String name) {
        if (column == null || !COLUMN.matcher(column).matches()) {
            throw new IllegalArgumentException("invalid " + name + ": " + column);
        }
        return column;
    }

    /**
     * 请求排序项。{@code field} 是逻辑名，{@code direction} 省略时采用该字段声明的默认方向。
     *
     * @param field 请求排序的逻辑字段名
     * @param direction 排序方向 asc/desc，忽略大小写；为空或空白时用字段默认方向
     */
    public record SortRequest(String field, String direction) {
    }

    /**
     * 白名单字段定义。
     *
     * @param logicalName 请求侧使用的逻辑字段名
     * @param column 服务端声明的固定列名或固定别名
     * @param direction 该字段的默认排序方向
     */
    private record Field(String logicalName, String column, String direction) {
    }

    /** 排序白名单构建器，链式登记字段与默认排序。 */
    public static final class Builder {
        /** 终态稳定排序使用的唯一键列。 */
        private final String uniqueKeyColumn;
        /** 已登记的逻辑字段，保留登记顺序。 */
        private final Map<String, Field> fields = new LinkedHashMap<>();
        /** 按声明顺序累积的默认排序字段。 */
        private final java.util.ArrayList<Field> defaults = new java.util.ArrayList<>();

        /**
         * 校验唯一键列并创建构建器。
         *
         * @param uniqueKeyColumn 唯一键列
         */
        private Builder(String uniqueKeyColumn) {
            this.uniqueKeyColumn = requireColumn(uniqueKeyColumn, "uniqueKeyColumn");
        }

        /** 登记逻辑字段到固定列或固定别名的映射，默认方向为 asc。 */
        public Builder allow(String logicalName, String column) {
            return allow(logicalName, column, "asc");
        }

        /**
         * 登记逻辑字段到固定列或固定别名的映射及默认方向。
         *
         * @param logicalName 逻辑字段名，不能为空白或重复
         * @param column 固定列名或固定别名
         * @param defaultDirection 默认方向，仅接受 asc/desc
         * @throws IllegalArgumentException 逻辑名非法或重复、列名格式非法、方向非法
         */
        public Builder allow(String logicalName, String column, String defaultDirection) {
            if (logicalName == null || logicalName.isBlank() || fields.containsKey(logicalName)) {
                throw new IllegalArgumentException("invalid or duplicate sort field: " + logicalName);
            }
            // 先校验方向并规范为小写，非法方向立即失败
            String safeDirection = parseDirection(defaultDirection) ? "asc" : "desc";
            // 列名同样校验格式，只允许标识符或限定列
            Field field = new Field(logicalName, requireColumn(column, "column"), safeDirection);
            fields.put(logicalName, field);
            return this;
        }

        /**
         * 声明默认排序，字段必须是已登记的白名单字段。
         *
         * @param logicalName 已登记的逻辑字段名
         * @param direction 默认方向，仅接受 asc/desc
         * @throws IllegalArgumentException 字段未登记或方向非法
         */
        public Builder defaultOrder(String logicalName, String direction) {
            Field field = fields.get(logicalName);
            if (field == null) {
                throw new IllegalArgumentException("unknown default sort field: " + logicalName);
            }
            // 固定列沿用登记值，仅覆盖默认方向，避免默认排序绕过白名单
            String safeDirection = parseDirection(direction) ? "asc" : "desc";
            defaults.add(new Field(field.logicalName(), field.column(), safeDirection));
            return this;
        }

        /** 构建不可变白名单。 */
        public SortWhitelist build() {
            return new SortWhitelist(fields, defaults, uniqueKeyColumn);
        }
    }
}
