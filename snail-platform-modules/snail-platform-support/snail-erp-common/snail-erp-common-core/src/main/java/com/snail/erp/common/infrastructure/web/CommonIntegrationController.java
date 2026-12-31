package com.snail.erp.common.infrastructure.web;

import com.snail.erp.common.api.file.DownloadDisposition;
import com.snail.erp.common.api.file.FileBindCommand;
import com.snail.erp.common.api.file.FileBindingDto;
import com.snail.erp.common.api.file.FileUnbindCommand;
import com.snail.erp.common.api.file.PresignedDownload;
import com.snail.erp.common.api.id.IssuedNumber;
import com.snail.erp.common.api.notify.SendNotificationCommand;
import com.snail.erp.common.api.notify.SendNotificationResult;
import com.snail.erp.common.application.file.FileApplicationService;
import com.snail.erp.common.application.id.IdService;
import com.snail.erp.common.application.notify.NotificationApplicationService;
import com.snail.platform.framework.core.response.ApiResponse;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * common 模块内部业务 API（OpenFeign URL / 服务名模式入口）。
 *
 * <p>身份与租户由平台鉴权链解析或由调用方透传；本地嵌入模式由本地业务客户端适配器
 * 直接调用同一应用服务，不经过本控制器。</p>
 */
@RestController
@RequestMapping("/api/common/integration")
public class CommonIntegrationController {

    /** 文件应用服务。 */
    private final FileApplicationService fileApplicationService;
    /** 编号应用服务。 */
    private final IdService idService;
    /** 通知发送应用服务。 */
    private final NotificationApplicationService notificationApplicationService;

    /**
     * 构造内部集成控制器。
     *
     * @param fileApplicationService 文件应用服务
     * @param idService 编号应用服务
     * @param notificationApplicationService 通知发送应用服务
     */
    public CommonIntegrationController(FileApplicationService fileApplicationService, IdService idService,
                                       NotificationApplicationService notificationApplicationService) {
        this.fileApplicationService = fileApplicationService;
        this.idService = idService;
        this.notificationApplicationService = notificationApplicationService;
    }

    /** 查询业务对象已绑定的文件。 */
    @GetMapping("/files/by-biz")
    public ApiResponse<List<FileBindingDto>> listByBiz(@RequestParam("bizType") String bizType,
                                                        @RequestParam("bizId") String bizId) {
        return ApiResponse.success(fileApplicationService.listByBiz(bizType, bizId));
    }

    /** 绑定文件到业务对象。 */
    @PostMapping("/files/bind")
    public ApiResponse<Void> bind(@RequestBody FileBindCommand command) {
        fileApplicationService.bind(command);
        return ApiResponse.success();
    }

    /** 精确解除一条文件绑定。 */
    @PostMapping("/files/unbind")
    public ApiResponse<Void> unbind(@RequestBody FileUnbindCommand command) {
        fileApplicationService.unbind(command);
        return ApiResponse.success();
    }

    /** 解除业务对象下的全部文件绑定。 */
    @PostMapping("/files/unbind-by-biz")
    public ApiResponse<Void> unbindByBiz(@RequestParam("bizType") String bizType,
                                          @RequestParam("bizId") String bizId) {
        fileApplicationService.unbindByBiz(bizType, bizId);
        return ApiResponse.success();
    }

    /** 为可用文件生成短时预签名下载地址。 */
    @PostMapping("/files/presigned-download")
    public ApiResponse<PresignedDownload> presignedDownload(@RequestParam("fileId") Long fileId,
                                                            @RequestParam("disposition") DownloadDisposition disposition) {
        return ApiResponse.success(fileApplicationService.presignedDownload(fileId, disposition));
    }

    /** 按规则取下一个编号。 */
    @PostMapping("/id/next")
    public ApiResponse<IssuedNumber> next(@RequestParam("ruleCode") String ruleCode) {
        return ApiResponse.success(idService.next(ruleCode));
    }

    /** 按规则原子预取一批连续编号。 */
    @PostMapping("/id/batch-next")
    public ApiResponse<List<IssuedNumber>> batchNext(@RequestParam("ruleCode") String ruleCode,
                                                     @RequestParam("count") int count) {
        return ApiResponse.success(idService.batchNext(ruleCode, count));
    }

    /** 按模板创建站内通知。 */
    @PostMapping("/notifications/send")
    public ApiResponse<SendNotificationResult> send(@RequestBody SendNotificationCommand command) {
        return ApiResponse.success(notificationApplicationService.send(command));
    }
}
