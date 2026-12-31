package com.snail.erp.common.infrastructure.web.id;

import com.snail.erp.common.api.id.CreateNumberRuleRequest;
import com.snail.erp.common.api.id.NumberRuleDto;
import com.snail.erp.common.api.id.PreviewNumberRequest;
import com.snail.erp.common.api.id.PreviewNumberResponse;
import com.snail.erp.common.api.id.SegmentUsageDto;
import com.snail.erp.common.api.id.UpdateNumberRuleRequest;
import com.snail.erp.common.application.id.IdService;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.web.operationlog.OperationLog;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 编号规则管理接口（详细设计 §7.3）；REST 不提供对外发号，业务只能通过 IdClient 取号。
 */
@RestController
@RequestMapping("/api/v1/common/id/rules")
public class IdRuleController {

    /** 编号应用服务。 */
    private final IdService idService;

    /**
     * 创建编号规则控制器。
     *
     * @param idService 编号应用服务
     */
    public IdRuleController(IdService idService) {
        this.idService = idService;
    }

    /**
     * 创建规则。
     *
     * @param request 创建请求
     * @return 规则视图
     */
    @PostMapping
    @RequiresPermission("common:id-rule:write")
    @OperationLog(module = "common", action = "id-rule:create", targetType = "NumberRule", targetSpEL = "#a0.ruleCode")
    public ApiResponse<NumberRuleDto> create(@Valid @RequestBody CreateNumberRuleRequest request) {
        return ApiResponse.success(idService.create(request));
    }

    /**
     * 分页查询规则。
     *
     * @param ruleCode 规则编码精确过滤
     * @param status 状态
     * @param bizType 业务类型
     * @param page 页码
     * @param size 每页数量
     * @return 分页规则
     */
    @GetMapping
    @RequiresPermission("common:id-rule:read")
    public ApiResponse<PageResult<NumberRuleDto>> list(@RequestParam(required = false) String ruleCode,
                                                       @RequestParam(required = false) String status,
                                                       @RequestParam(required = false) String bizType,
                                                       @RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(idService.list(ruleCode, status, bizType, page, size));
    }

    /**
     * 查询规则详情。
     *
     * @param id 规则主键
     * @return 规则视图
     */
    @GetMapping("/{id}")
    @RequiresPermission("common:id-rule:read")
    public ApiResponse<NumberRuleDto> get(@PathVariable long id) {
        return ApiResponse.success(idService.get(id));
    }

    /**
     * 更新规则名称与步长。
     *
     * @param id 规则主键
     * @param request 更新请求
     * @return 更新后规则
     */
    @PutMapping("/{id}")
    @RequiresPermission("common:id-rule:write")
    @OperationLog(module = "common", action = "id-rule:update", targetType = "NumberRule", targetSpEL = "#a0")
    public ApiResponse<NumberRuleDto> update(@PathVariable long id,
                                             @Valid @RequestBody UpdateNumberRuleRequest request) {
        return ApiResponse.success(idService.update(id, request));
    }

    /**
     * 启用规则。
     *
     * @param id 规则主键
     * @return 规则视图
     */
    @PostMapping("/{id}/enable")
    @RequiresPermission("common:id-rule:write")
    @OperationLog(module = "common", action = "id-rule:enable", targetType = "NumberRule", targetSpEL = "#a0")
    public ApiResponse<NumberRuleDto> enable(@PathVariable long id) {
        return ApiResponse.success(idService.enable(id));
    }

    /**
     * 停用规则。
     *
     * @param id 规则主键
     * @return 规则视图
     */
    @PostMapping("/{id}/disable")
    @RequiresPermission("common:id-rule:write")
    @OperationLog(module = "common", action = "id-rule:disable", targetType = "NumberRule", targetSpEL = "#a0")
    public ApiResponse<NumberRuleDto> disable(@PathVariable long id) {
        return ApiResponse.success(idService.disable(id));
    }

    /**
     * 预览编号。
     *
     * @param id 规则主键
     * @param request 预览请求，可为空
     * @return 预览样例
     */
    @PostMapping("/{id}/preview")
    @RequiresPermission("common:id-rule:read")
    public ApiResponse<PreviewNumberResponse> preview(@PathVariable long id,
                                                      @Valid @RequestBody(required = false) PreviewNumberRequest request) {
        int count = request == null || request.count() == null ? 1 : request.count();
        return ApiResponse.success(idService.preview(id, count));
    }

    /**
     * 查询号段水位。
     *
     * @param id 规则主键
     * @param cycleKey 周期键，可选
     * @return 水位视图
     */
    @GetMapping("/{id}/segments")
    @RequiresPermission("common:id-rule:read")
    public ApiResponse<SegmentUsageDto> segments(@PathVariable long id,
                                                 @RequestParam(required = false) String cycleKey) {
        return ApiResponse.success(idService.segmentUsage(id, cycleKey));
    }
}
