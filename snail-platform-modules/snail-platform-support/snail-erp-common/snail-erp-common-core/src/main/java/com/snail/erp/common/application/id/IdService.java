package com.snail.erp.common.application.id;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.api.id.CreateNumberRuleRequest;
import com.snail.erp.common.api.id.IdFacade;
import com.snail.erp.common.api.id.IssuedNumber;
import com.snail.erp.common.api.id.NumberRuleDto;
import com.snail.erp.common.api.id.NumberSample;
import com.snail.erp.common.api.id.PreviewNumberResponse;
import com.snail.erp.common.api.id.SegmentUsageDto;
import com.snail.erp.common.api.id.UpdateNumberRuleRequest;
import com.snail.erp.common.config.CommonContext;
import com.snail.erp.common.config.CommonPersistence;
import com.snail.erp.common.config.CommonProperties;
import com.snail.erp.common.config.CommonTransactions;
import com.snail.erp.common.infrastructure.persistence.mapper.id.IdRuleMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.id.IdSegmentMapper;
import com.snail.erp.common.infrastructure.persistence.po.id.IdRulePo;
import com.snail.erp.common.infrastructure.persistence.po.id.IdSegmentPo;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.PageResult;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 编号子域应用服务：规则管理、号段分配、预览与 Facade 取号。
 *
 * <p>同一实例内按规则与周期缓存已分配号段余量以连续发号；跨实例通过规则行锁串行分配不重叠号段，
 * 不保证编号连续、不回收失败调用已预留的号码。</p>
 */
@Service
public class IdService implements IdFacade {

    /** 规则编码格式。 */
    private static final Pattern RULE_CODE = Pattern.compile("^[A-Z][A-Z0-9_]{1,63}$");
    /** 前后缀允许字符。 */
    private static final Pattern AFFIX = Pattern.compile("^[A-Za-z0-9_-]*$");
    /** 状态启用。 */
    private static final String ENABLED = "ENABLED";
    /** 状态停用。 */
    private static final String DISABLED = "DISABLED";
    /** 重置周期 NONE。 */
    private static final String NONE = "NONE";
    /** 本实例号段余量缓存，key 为 tenant:ruleId:cycleKey。 */
    private final Map<String, SegmentBuffer> buffers = new ConcurrentHashMap<>();

    /** 持久化入口。 */
    private final CommonPersistence persistence;
    /** common 模块事务模板。 */
    private final CommonTransactions transactions;
    /** 可信上下文。 */
    private final CommonContext context;
    /** 配置属性。 */
    private final CommonProperties properties;

    /**
     * 创建编号服务。
     *
     * @param persistence 持久化入口
     * @param transactions 事务模板
     * @param context 可信上下文
     * @param properties 配置属性
     */
    public IdService(CommonPersistence persistence, CommonTransactions transactions,
                     CommonContext context, CommonProperties properties) {
        this.persistence = persistence;
        this.transactions = transactions;
        this.context = context;
        this.properties = properties;
    }

    /**
     * 创建编号规则，初始为 ENABLED。
     *
     * @param request 创建请求
     * @return 规则视图
     */
    public NumberRuleDto create(CreateNumberRuleRequest request) {
        long tenantId = context.requireTenantId();
        IdRulePo po = new IdRulePo();
        po.tenantId = tenantId;
        po.ruleCode = request.ruleCode();
        po.name = request.name().trim();
        po.bizType = request.bizType().trim();
        po.prefix = request.prefix() == null ? "" : request.prefix();
        po.suffix = request.suffix() == null ? "" : request.suffix();
        po.datePattern = request.datePattern() == null ? "" : request.datePattern();
        po.seqLength = request.seqLength();
        po.resetCycle = request.resetCycle() == null || request.resetCycle().isBlank()
                ? NONE : request.resetCycle();
        po.stepSize = request.stepSize() == null ? properties.getId().getDefaultStepSize() : request.stepSize();
        validateRule(po);
        po.status = ENABLED;
        Instant now = context.now();
        stampCreate(po, now);
        po.updaterId = po.creatorId;
        po.updaterName = po.creatorName;
        po.updateTime = now;
        po.version = 0;
        try {
            transactions.execute(() -> ruleMapper().insert(po));
        } catch (DuplicateKeyException ex) {
            // 唯一索引兜底：校验与插入之间并发创建同编码规则
            throw new BizException(CommonErrorCode.COMMON_ID_RULE_CODE_CONFLICT);
        }
        return toDto(po);
    }

    /**
     * 分页查询当前租户规则。
     *
     * @param ruleCode 规则编码精确过滤
     * @param status 状态过滤
     * @param bizType 业务类型过滤
     * @param page 页码从 1 开始
     * @param size 每页数量
     * @return 分页结果
     */
    public PageResult<NumberRuleDto> list(String ruleCode, String status, String bizType, int page, int size) {
        long tenantId = context.requireTenantId();
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 200);
        return transactions.read(() -> {
            QueryWrapper<IdRulePo> wrapper = new QueryWrapper<>();
            wrapper.eq("tenant_id", tenantId);
            if (ruleCode != null && !ruleCode.isBlank()) {
                wrapper.eq("rule_code", ruleCode);
            }
            if (status != null && !status.isBlank()) {
                wrapper.eq("status", status);
            }
            if (bizType != null && !bizType.isBlank()) {
                wrapper.eq("biz_type", bizType);
            }
            long total = ruleMapper().selectCount(wrapper);
            wrapper.orderByAsc("id").last("LIMIT " + safeSize + " OFFSET " + ((long) (safePage - 1) * safeSize));
            List<NumberRuleDto> items = ruleMapper().selectList(wrapper).stream().map(this::toDto).toList();
            return PageResult.of(items, total, safePage, safeSize);
        });
    }

    /**
     * 查询规则详情。
     *
     * @param id 规则主键
     * @return 规则视图
     */
    public NumberRuleDto get(long id) {
        long tenantId = context.requireTenantId();
        return toDto(requireRule(tenantId, id));
    }

    /**
     * 更新名称与号段步长，携带乐观锁版本。
     *
     * @param id 规则主键
     * @param request 更新请求
     * @return 更新后规则视图
     */
    public NumberRuleDto update(long id, UpdateNumberRuleRequest request) {
        long tenantId = context.requireTenantId();
        return transactions.execute(() -> {
            IdRulePo rule = ruleMapper().selectByIdAndTenantForUpdate(tenantId, id);
            if (rule == null) {
                throw new BizException(CommonErrorCode.COMMON_ID_RULE_NOT_FOUND);
            }
            if (!rule.version.equals(request.version())) {
                throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.CONFLICT);
            }
            rule.name = request.name().trim();
            rule.stepSize = request.stepSize();
            stampUpdate(rule, context.now());
            rule.version = rule.version + 1;
            ruleMapper().updateById(rule);
            return toDto(rule);
        });
    }

    /**
     * 启用规则，幂等。
     *
     * @param id 规则主键
     * @return 规则视图
     */
    public NumberRuleDto enable(long id) {
        return changeStatus(id, ENABLED);
    }

    /**
     * 停用规则，阻止新号段分配，幂等。
     *
     * @param id 规则主键
     * @return 规则视图
     */
    public NumberRuleDto disable(long id) {
        return changeStatus(id, DISABLED);
    }

    /**
     * 预览下一个及后续序列，不落库不占用序列值。
     *
     * @param id 规则主键
     * @param count 预览数量 1-10
     * @return 预览响应
     */
    public PreviewNumberResponse preview(long id, int count) {
        long tenantId = context.requireTenantId();
        if (count < 1 || count > 10) {
            throw new BizException(CommonErrorCode.COMMON_VALIDATION_ERROR);
        }
        IdRulePo rule = requireRule(tenantId, id);
        Instant now = context.now();
        String cycleKey = cycleKey(rule.resetCycle, now);
        IdSegmentPo segment = segmentMapper().selectByCycle(tenantId, rule.id, cycleKey);
        // 先取数据库水位作基准，再用本实例缓冲覆盖：缓冲可能领先数据库（号段已分配但未消费完）
        long base = segment == null ? 0L : segment.allocatedMax;
        LocalDate date = businessDate(now);
        SegmentBuffer buffer = buffers.get(bufferKey(tenantId, rule.id, cycleKey));
        if (buffer != null) {
            synchronized (buffer) {
                // 缓冲仍有余量时以缓冲为准，且日期取号段分配时的业务日期，保证与真实取号一致
                if (buffer.next <= buffer.max) {
                    base = buffer.next - 1;
                    date = buffer.businessDate;
                }
            }
        }
        List<NumberSample> samples = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            long sequence = base + i;
            validateOverflow(sequence, rule.seqLength);
            samples.add(new NumberSample(sequence, render(rule, sequence, date)));
        }
        return new PreviewNumberResponse(samples, "仅预览，不占用序列值");
    }

    /**
     * 查询指定周期的数据库水位。
     *
     * @param id 规则主键
     * @param requestedCycleKey 指定周期键，为空时使用当前周期
     * @return 号段水位视图
     */
    public SegmentUsageDto segmentUsage(long id, String requestedCycleKey) {
        long tenantId = context.requireTenantId();
        IdRulePo rule = requireRule(tenantId, id);
        Instant now = context.now();
        String cycleKey = requestedCycleKey == null || requestedCycleKey.isBlank()
                ? cycleKey(rule.resetCycle, now) : requestedCycleKey;
        IdSegmentPo segment = segmentMapper().selectByCycle(tenantId, rule.id, cycleKey);
        return new SegmentUsageDto(cycleKey,
                segment == null ? 0L : segment.allocatedMax,
                segment == null ? rule.stepSize : segment.stepSize,
                segment == null ? null : segment.updateTime);
    }

    /**
     * 取下一个编号。
     *
     * @param ruleCode 规则编码
     * @return 取号结果
     */
    @Override
    public IssuedNumber next(String ruleCode) {
        return batchNext(ruleCode, 1).get(0);
    }

    /**
     * 预取一批编号；优先消费本实例已分配号段余量，不足时分配新号段。
     *
     * @param ruleCode 规则编码
     * @param count 请求数量 1..max-batch-size
     * @return 按序列升序的编号
     */
    @Override
    public List<IssuedNumber> batchNext(String ruleCode, int count) {
        int maxBatch = properties.getId().getMaxBatchSize();
        if (count < 1 || count > maxBatch) {
            throw new BizException(CommonErrorCode.COMMON_ID_BATCH_LIMIT_EXCEEDED);
        }
        long tenantId = context.requireTenantId();
        Instant now = context.now();
        IdRulePo rule = ruleMapper().selectByCode(tenantId, ruleCode);
        if (rule == null) {
            throw new BizException(CommonErrorCode.COMMON_ID_RULE_NOT_FOUND);
        }
        if (!ENABLED.equals(rule.status)) {
            throw new BizException(CommonErrorCode.COMMON_ID_RULE_DISABLED);
        }
        String cycleKey = cycleKey(rule.resetCycle, now);
        SegmentBuffer buffer = buffers.computeIfAbsent(bufferKey(tenantId, rule.id, cycleKey),
                ignored -> new SegmentBuffer());
        // 以缓冲对象为监视器串行化同实例并发取号，避免同段重复分配
        synchronized (buffer) {
            // 余量不足本次请求才向数据库申请新号段，否则直接消费缓冲
            if (buffer.next > buffer.max || buffer.max - buffer.next + 1 < count) {
                AllocatedSegment allocated = allocateSegment(tenantId, ruleCode, count, now);
                buffer.next = allocated.start;
                buffer.max = allocated.end;
                buffer.rule = allocated.rule;
                buffer.cycleKey = allocated.cycleKey;
                buffer.businessDate = allocated.businessDate;
            }
            List<IssuedNumber> numbers = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                long sequence = buffer.next++;
                validateOverflow(sequence, buffer.rule.seqLength);
                numbers.add(new IssuedNumber(ruleCode, render(buffer.rule, sequence, buffer.businessDate),
                        buffer.cycleKey, sequence));
            }
            return numbers;
        }
    }

    /**
     * 在一个数据库事务内锁定规则行并分配新号段。
     *
     * @param tenantId 可信租户
     * @param ruleCode 规则编码
     * @param requestedCount 本次至少需要的数量
     * @param now 业务当前时刻
     * @return 新号段闭区间及规则快照
     */
    private AllocatedSegment allocateSegment(long tenantId, String ruleCode, int requestedCount, Instant now) {
        return transactions.execute(() -> {
            IdRulePo rule = ruleMapper().selectByCodeForUpdate(tenantId, ruleCode);
            if (rule == null) {
                throw new BizException(CommonErrorCode.COMMON_ID_RULE_NOT_FOUND);
            }
            if (!ENABLED.equals(rule.status)) {
                throw new BizException(CommonErrorCode.COMMON_ID_RULE_DISABLED);
            }
            String cycleKey = cycleKey(rule.resetCycle, now);
            // 步长与请求数取大者：请求数小于步长时按步长预取，减少行锁竞争
            int delta = Math.max(rule.stepSize, requestedCount);
            IdSegmentPo segment = segmentMapper().selectByCycle(tenantId, rule.id, cycleKey);
            long base = segment == null ? 0L : segment.allocatedMax;
            // 先防 LONG 溢出，再按位数上限校验，避免渲染阶段才发现溢出
            if (base > Long.MAX_VALUE - delta) {
                throw new BizException(CommonErrorCode.COMMON_ID_FORMAT_OVERFLOW);
            }
            long end = base + delta;
            validateOverflow(end, rule.seqLength);
            if (segment == null) {
                segment = new IdSegmentPo();
                segment.tenantId = tenantId;
                segment.ruleId = rule.id;
                segment.cycleKey = cycleKey;
                segment.allocatedMax = end;
                segment.stepSize = delta;
                segment.createTime = now;
                segment.updateTime = now;
                segment.version = 0;
                segmentMapper().insert(segment);
            } else {
                segment.allocatedMax = end;
                segment.stepSize = delta;
                segment.updateTime = now;
                segment.version = segment.version + 1;
                segmentMapper().updateById(segment);
            }
            return new AllocatedSegment(rule, cycleKey, base + 1, end, businessDate(now));
        });
    }

    /**
     * 切换规则状态；同状态直接返回，不重复写库。
     *
     * @param id 规则主键
     * @param targetStatus 目标状态
     * @return 规则视图
     */
    private NumberRuleDto changeStatus(long id, String targetStatus) {
        long tenantId = context.requireTenantId();
        return transactions.execute(() -> {
            IdRulePo rule = ruleMapper().selectByIdAndTenantForUpdate(tenantId, id);
            if (rule == null) {
                throw new BizException(CommonErrorCode.COMMON_ID_RULE_NOT_FOUND);
            }
            if (targetStatus.equals(rule.status)) {
                return toDto(rule);
            }
            rule.status = targetStatus;
            stampUpdate(rule, context.now());
            rule.version = rule.version + 1;
            ruleMapper().updateById(rule);
            return toDto(rule);
        });
    }

    /**
     * 按主键读取当前租户规则，不存在抛业务异常。
     */
    private IdRulePo requireRule(long tenantId, long id) {
        IdRulePo rule = ruleMapper().selectByIdAndTenant(tenantId, id);
        if (rule == null) {
            throw new BizException(CommonErrorCode.COMMON_ID_RULE_NOT_FOUND);
        }
        return rule;
    }

    /**
     * 校验创建参数：编码、前后缀、日期模板、周期、步长与位数。
     */
    private void validateRule(IdRulePo rule) {
        if (rule.ruleCode == null || !RULE_CODE.matcher(rule.ruleCode).matches()
                || rule.name == null || rule.name.isBlank() || rule.name.length() > 128
                || rule.bizType == null || rule.bizType.isBlank() || rule.bizType.length() > 64
                || rule.prefix == null || rule.prefix.length() > 32 || !AFFIX.matcher(rule.prefix).matches()
                || rule.suffix == null || rule.suffix.length() > 32 || !AFFIX.matcher(rule.suffix).matches()
                || rule.seqLength == null || rule.seqLength < 1 || rule.seqLength > 20
                || rule.stepSize == null || rule.stepSize < 1 || rule.stepSize > 10000
                || !(NONE.equals(rule.resetCycle) || "DAY".equals(rule.resetCycle)
                || "MONTH".equals(rule.resetCycle) || "YEAR".equals(rule.resetCycle))) {
            throw new BizException(CommonErrorCode.COMMON_ID_INVALID_FORMAT);
        }
        datePatternTokens(rule.datePattern);
    }

    /**
     * 将日期模板拆为受支持 token；非法字符或未知组合抛格式错误。
     */
    private List<String> datePatternTokens(String pattern) {
        List<String> tokens = new ArrayList<>();
        int i = 0;
        while (i < pattern.length()) {
            if (pattern.startsWith("yyyy", i)) {
                tokens.add("yyyy");
                i += 4;
            } else if (pattern.startsWith("yy", i)) {
                tokens.add("yy");
                i += 2;
            } else if (pattern.startsWith("MM", i)) {
                tokens.add("MM");
                i += 2;
            } else if (pattern.startsWith("dd", i)) {
                tokens.add("dd");
                i += 2;
            } else if (pattern.charAt(i) == '-' || pattern.charAt(i) == '_') {
                tokens.add(String.valueOf(pattern.charAt(i)));
                i++;
            } else {
                throw new BizException(CommonErrorCode.COMMON_ID_INVALID_FORMAT);
            }
        }
        return tokens;
    }

    /**
     * 按模板 token 与业务日期渲染编号。
     */
    private String render(IdRulePo rule, long sequence, LocalDate date) {
        String seq = Long.toString(sequence);
        if (seq.length() > rule.seqLength) {
            throw new BizException(CommonErrorCode.COMMON_ID_FORMAT_OVERFLOW);
        }
        StringBuilder out = new StringBuilder(rule.prefix);
        for (String token : datePatternTokens(rule.datePattern)) {
            switch (token) {
                case "yyyy" -> out.append(String.format(Locale.ROOT, "%04d", date.getYear()));
                case "yy" -> out.append(String.format(Locale.ROOT, "%02d", date.getYear() % 100));
                case "MM" -> out.append(String.format(Locale.ROOT, "%02d", date.getMonthValue()));
                case "dd" -> out.append(String.format(Locale.ROOT, "%02d", date.getDayOfMonth()));
                default -> out.append(token);
            }
        }
        out.append("0".repeat(rule.seqLength - seq.length())).append(seq).append(rule.suffix);
        return out.toString();
    }

    /**
     * 序列或号段上界超过位数上限或 LONG 上限时抛溢出异常。
     */
    private void validateOverflow(long value, int seqLength) {
        // 负值视为溢出（序列不会为负，出现即异常）
        if (value < 0) {
            throw new BizException(CommonErrorCode.COMMON_ID_FORMAT_OVERFLOW);
        }
        // 位数上限 = 10^seqLength - 1（如 seqLength=6 时上限 999999），用 BigInteger 防位数过大时 LONG 溢出
        BigInteger max = BigInteger.TEN.pow(seqLength).subtract(BigInteger.ONE);
        if (BigInteger.valueOf(value).compareTo(max) > 0) {
            throw new BizException(CommonErrorCode.COMMON_ID_FORMAT_OVERFLOW);
        }
    }

    /**
     * 按重置周期生成周期键。
     */
    private String cycleKey(String resetCycle, Instant now) {
        if (NONE.equals(resetCycle)) {
            return "";
        }
        ZonedDateTime zoned = now.atZone(properties.getId().getBusinessZone());
        return switch (resetCycle) {
            case "DAY" -> String.format(Locale.ROOT, "%04d%02d%02d",
                    zoned.getYear(), zoned.getMonthValue(), zoned.getDayOfMonth());
            case "MONTH" -> String.format(Locale.ROOT, "%04d%02d", zoned.getYear(), zoned.getMonthValue());
            case "YEAR" -> String.format(Locale.ROOT, "%04d", zoned.getYear());
            default -> throw new BizException(CommonErrorCode.COMMON_ID_INVALID_FORMAT);
        };
    }

    /**
     * 当前业务日期。
     */
    private LocalDate businessDate(Instant now) {
        return now.atZone(properties.getId().getBusinessZone()).toLocalDate();
    }

    /**
     * 号段缓存键：租户 + 规则 + 周期。
     */
    private String bufferKey(long tenantId, long ruleId, String cycleKey) {
        return tenantId + ":" + ruleId + ":" + cycleKey;
    }

    /**
     * 写入创建人快照。
     */
    private void stampCreate(IdRulePo po, Instant now) {
        long actor = context.actorId();
        String name = context.actorName();
        po.creatorId = actor;
        po.creatorName = name;
        po.updaterId = actor;
        po.updaterName = name;
        po.createTime = now;
        po.updateTime = now;
    }

    /**
     * 写入更新人与更新时间；不改创建信息。
     */
    private void stampUpdate(IdRulePo po, Instant now) {
        po.updaterId = context.actorId();
        po.updaterName = context.actorName();
        po.updateTime = now;
    }

    /**
     * 规则 PO 转视图。
     */
    private NumberRuleDto toDto(IdRulePo po) {
        return new NumberRuleDto(po.id, po.ruleCode, po.name, po.bizType, po.prefix, po.suffix,
                po.datePattern, po.seqLength, po.resetCycle, po.stepSize, po.status, po.version,
                po.createTime, po.updateTime);
    }

    /**
     * 取得规则 Mapper。
     */
    private IdRuleMapper ruleMapper() {
        return persistence.mapper(IdRuleMapper.class);
    }

    /**
     * 取得号段 Mapper。
     */
    private IdSegmentMapper segmentMapper() {
        return persistence.mapper(IdSegmentMapper.class);
    }

    /**
     * 已分配号段的本地余量缓冲；并发访问由调用方持有该对象监视器。
     */
    private static final class SegmentBuffer {
        /** 下一个可发序列。 */
        private long next = 1;
        /** 本段最大序列。 */
        private long max;
        /** 规则快照。 */
        private IdRulePo rule;
        /** 号段所属周期键。 */
        private String cycleKey;
        /** 号段所属业务日期，用于日期段渲染。 */
        private LocalDate businessDate;
    }

    /**
     * 数据库新分配号段的结果。
     */
    private record AllocatedSegment(IdRulePo rule, String cycleKey, long start, long end, LocalDate businessDate) {
    }
}
