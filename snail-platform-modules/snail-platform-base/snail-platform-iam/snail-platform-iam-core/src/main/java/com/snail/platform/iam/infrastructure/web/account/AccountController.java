package com.snail.platform.iam.infrastructure.web.account;

import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.web.operationlog.OperationLog;
import com.snail.platform.iam.api.dto.account.AccountCreateRequest;
import com.snail.platform.iam.api.dto.account.AccountQuery;
import com.snail.platform.iam.api.dto.account.AccountUpdateRequest;
import com.snail.platform.iam.api.dto.account.AccountView;
import com.snail.platform.iam.application.account.AccountApplicationService;
import com.snail.platform.iam.application.account.CredentialApplicationService;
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
 * 账号管理接口：授权类端点均声明权限码（详细设计 §7.2/§7.4）。
 */
@RestController
@RequestMapping("/api/v1/iam/accounts")
public class AccountController {

    /** 账号应用服务。 */
    private final AccountApplicationService accounts;
    /** 凭据应用服务（解锁联动）。 */
    private final CredentialApplicationService credentials;

    /**
     * 创建账号控制器。
     *
     * @param accounts 账号应用服务
     * @param credentials 凭据应用服务
     */
    public AccountController(AccountApplicationService accounts, CredentialApplicationService credentials) {
        this.accounts = accounts;
        this.credentials = credentials;
    }

    /**
     * 分页查询账号。
     *
     * <p>GET /api/v1/iam/accounts，权限 iam:account:view。</p>
     *
     * @param status 状态过滤
     * @param accountType 类型过滤
     * @param keyword 关键字
     * @param pageNum 页码
     * @param pageSize 每页条数
     * @return 账号分页
     */
    @GetMapping
    @RequiresPermission("iam:account:view")
    public ApiResponse<PageResult<AccountView>> list(@RequestParam(required = false) String status,
                                                     @RequestParam(required = false) String accountType,
                                                     @RequestParam(required = false) String keyword,
                                                     @RequestParam(required = false) Integer pageNum,
                                                     @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.success(accounts.list(new AccountQuery(status, accountType, keyword, pageNum, pageSize)));
    }

    /**
     * 手工开户。
     *
     * <p>POST /api/v1/iam/accounts，权限 iam:account:create。</p>
     *
     * @param request 创建请求
     * @return 账号视图
     */
    @PostMapping
    @RequiresPermission("iam:account:create")
    @OperationLog(module = "iam", action = "account:create", targetType = "Account")
    public ApiResponse<AccountView> create(@Valid @RequestBody AccountCreateRequest request) {
        return ApiResponse.success(accounts.create(request));
    }

    /**
     * 查询账号详情。
     *
     * <p>GET /api/v1/iam/accounts/{id}，权限 iam:account:view。</p>
     *
     * @param id 账号 ID
     * @return 账号视图
     */
    @GetMapping("/{id}")
    @RequiresPermission("iam:account:view")
    public ApiResponse<AccountView> get(@PathVariable long id) {
        return ApiResponse.success(accounts.get(id));
    }

    /**
     * 更新账号基础信息。
     *
     * <p>PATCH /api/v1/iam/accounts/{id}，权限 iam:account:update。</p>
     *
     * @param id 账号 ID
     * @param request 更新请求
     * @return 账号视图
     */
    @PatchMapping("/{id}")
    @RequiresPermission("iam:account:update")
    @OperationLog(module = "iam", action = "account:update", targetType = "Account", targetSpEL = "#a0")
    public ApiResponse<AccountView> update(@PathVariable long id, @Valid @RequestBody AccountUpdateRequest request) {
        return ApiResponse.success(accounts.update(id, request));
    }

    /**
     * 启用账号。
     *
     * <p>POST /api/v1/iam/accounts/{id}/enable，权限 iam:account:update。</p>
     *
     * @param id 账号 ID
     * @param version 版本请求体
     * @return 账号视图
     */
    @PostMapping("/{id}/enable")
    @RequiresPermission("iam:account:update")
    @OperationLog(module = "iam", action = "account:enable", targetType = "Account", targetSpEL = "#a0")
    public ApiResponse<AccountView> enable(@PathVariable long id, @Valid @RequestBody com.snail.platform.iam.api.dto.common.VersionRequest version) {
        return ApiResponse.success(accounts.enable(id, version.version()));
    }

    /**
     * 停用账号。
     *
     * <p>POST /api/v1/iam/accounts/{id}/disable，权限 iam:account:update。</p>
     *
     * @param id 账号 ID
     * @param version 版本请求体
     * @return 账号视图
     */
    @PostMapping("/{id}/disable")
    @RequiresPermission("iam:account:update")
    @OperationLog(module = "iam", action = "account:disable", targetType = "Account", targetSpEL = "#a0")
    public ApiResponse<AccountView> disable(@PathVariable long id, @Valid @RequestBody com.snail.platform.iam.api.dto.common.VersionRequest version) {
        return ApiResponse.success(accounts.disable(id, version.version()));
    }

    /**
     * 解锁账号（联动清零凭据失败计数）。
     *
     * <p>POST /api/v1/iam/accounts/{id}/unlock，权限 iam:account:update。</p>
     *
     * @param id 账号 ID
     * @param version 版本请求体
     * @return 账号视图
     */
    @PostMapping("/{id}/unlock")
    @RequiresPermission("iam:account:update")
    @OperationLog(module = "iam", action = "account:unlock", targetType = "Account", targetSpEL = "#a0")
    public ApiResponse<AccountView> unlock(@PathVariable long id, @Valid @RequestBody com.snail.platform.iam.api.dto.common.VersionRequest version) {
        return ApiResponse.success(accounts.unlock(id, version.version(), credentials));
    }
}
