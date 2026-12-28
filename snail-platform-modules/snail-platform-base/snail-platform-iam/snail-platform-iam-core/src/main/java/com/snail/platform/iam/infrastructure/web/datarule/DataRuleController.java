package com.snail.platform.iam.infrastructure.web.datarule;

import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.iam.api.dto.datarule.DataRuleSaveRequest;
import com.snail.platform.iam.api.dto.datarule.DataRuleView;
import com.snail.platform.iam.application.datapermission.DataPermissionRuleApplicationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据权限规则管理接口；规则维护为高权端点，变更触发 data-rule.changed 事件（详细设计 §7.4）。
 */
@RestController
@RequestMapping("/api/v1/iam/data-rules")
public class DataRuleController {

    /** 规则应用服务。 */
    private final DataPermissionRuleApplicationService rules;

    /**
     * 创建数据规则控制器。
     *
     * @param rules 规则应用服务
     */
    public DataRuleController(DataPermissionRuleApplicationService rules) {
        this.rules = rules;
    }

    /**
     * 分页查询规则。
     *
     * <p>GET /api/v1/iam/data-rules，权限 iam:data-rule:view。</p>
     *
     * @param page 页码
     * @param size 每页条数
     * @param domain 业务域过滤，可空
     * @return 规则分页
     */
    @GetMapping
    @RequiresPermission("iam:data-rule:view")
    public ApiResponse<PageResult<DataRuleView>> list(@RequestParam(defaultValue = "1") int page,
                                                      @RequestParam(defaultValue = "20") int size,
                                                      @RequestParam(required = false) String domain) {
        page = Math.max(1, page);
        size = Math.max(1, Math.min(size, 200));
        return ApiResponse.success(rules.list(page, size, domain));
    }

    /**
     * 创建规则。
     *
     * <p>POST /api/v1/iam/data-rules，权限 iam:data-rule:manage。</p>
     *
     * @param request 保存请求
     * @return 规则视图
     */
    @PostMapping
    @RequiresPermission("iam:data-rule:manage")
    public ApiResponse<DataRuleView> create(@Valid @RequestBody DataRuleSaveRequest request) {
        return ApiResponse.success(rules.create(request));
    }

    /**
     * 更新规则。
     *
     * <p>PATCH /api/v1/iam/data-rules/{id}，权限 iam:data-rule:manage。</p>
     *
     * @param id 规则 ID
     * @param request 保存请求
     * @return 规则视图
     */
    @PatchMapping("/{id}")
    @RequiresPermission("iam:data-rule:manage")
    public ApiResponse<DataRuleView> update(@PathVariable long id, @Valid @RequestBody DataRuleSaveRequest request) {
        return ApiResponse.success(rules.update(id, request));
    }
}
