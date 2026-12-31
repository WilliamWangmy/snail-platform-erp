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

/**
 * 远程客户端内部传输契约，统一包装 common 服务端响应信封。
 */
public interface CommonRemoteGateway {

    ApiResponse<List<FileBindingDto>> listByBiz(String bizType, String bizId);

    ApiResponse<Void> bind(FileBindCommand command);

    ApiResponse<Void> unbind(FileUnbindCommand command);

    ApiResponse<Void> unbindByBiz(String bizType, String bizId);

    ApiResponse<PresignedDownload> presignedDownload(Long fileId, DownloadDisposition disposition);

    ApiResponse<IssuedNumber> next(String ruleCode);

    ApiResponse<List<IssuedNumber>> batchNext(String ruleCode, int count);

    ApiResponse<SendNotificationResult> send(SendNotificationCommand command);
}
