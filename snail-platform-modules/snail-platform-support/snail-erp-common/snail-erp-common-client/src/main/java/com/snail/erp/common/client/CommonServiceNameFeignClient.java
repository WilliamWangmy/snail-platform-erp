package com.snail.erp.common.client;

import com.snail.erp.common.api.file.DownloadDisposition;
import com.snail.erp.common.api.file.FileBindCommand;
import com.snail.erp.common.api.file.FileBindingDto;
import com.snail.erp.common.api.file.FileUnbindCommand;
import com.snail.erp.common.api.file.PresignedDownload;
import com.snail.erp.common.api.id.IssuedNumber;
import com.snail.erp.common.api.notify.SendNotificationCommand;
import com.snail.erp.common.api.notify.SendNotificationResult;
import com.snail.platform.framework.core.response.ApiResponse;
import java.util.List;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 服务名模式的 OpenFeign common 业务客户端。
 */
@FeignClient(
        name = "${snail.common.integration.service-name:snail-erp-common}",
        contextId = "commonServiceNameFeignClient",
        configuration = CommonFeignConfiguration.class)
public interface CommonServiceNameFeignClient extends CommonRemoteGateway {

    @Override
    @GetMapping("/api/common/integration/files/by-biz")
    ApiResponse<List<FileBindingDto>> listByBiz(@RequestParam("bizType") String bizType,
                                                @RequestParam("bizId") String bizId);

    @Override
    @PostMapping("/api/common/integration/files/bind")
    ApiResponse<Void> bind(@RequestBody FileBindCommand command);

    @Override
    @PostMapping("/api/common/integration/files/unbind")
    ApiResponse<Void> unbind(@RequestBody FileUnbindCommand command);

    @Override
    @PostMapping("/api/common/integration/files/unbind-by-biz")
    ApiResponse<Void> unbindByBiz(@RequestParam("bizType") String bizType, @RequestParam("bizId") String bizId);

    @Override
    @PostMapping("/api/common/integration/files/presigned-download")
    ApiResponse<PresignedDownload> presignedDownload(@RequestParam("fileId") Long fileId,
                                                     @RequestParam("disposition") DownloadDisposition disposition);

    @Override
    @PostMapping("/api/common/integration/id/next")
    ApiResponse<IssuedNumber> next(@RequestParam("ruleCode") String ruleCode);

    @Override
    @PostMapping("/api/common/integration/id/batch-next")
    ApiResponse<List<IssuedNumber>> batchNext(@RequestParam("ruleCode") String ruleCode,
                                              @RequestParam("count") int count);

    @Override
    @PostMapping("/api/common/integration/notifications/send")
    ApiResponse<SendNotificationResult> send(@RequestBody SendNotificationCommand command);
}
