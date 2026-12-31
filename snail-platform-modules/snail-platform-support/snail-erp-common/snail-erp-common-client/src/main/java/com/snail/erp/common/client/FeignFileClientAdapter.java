package com.snail.erp.common.client;

import com.snail.erp.common.api.client.FileClient;
import com.snail.erp.common.api.file.DownloadDisposition;
import com.snail.erp.common.api.file.FileBindCommand;
import com.snail.erp.common.api.file.FileBindingDto;
import com.snail.erp.common.api.file.FileUnbindCommand;
import com.snail.erp.common.api.file.PresignedDownload;
import java.util.List;

/**
 * 远程文件业务客户端：通过 OpenFeign 网关调用 common 服务并转换响应。
 */
public class FeignFileClientAdapter extends FeignCommonClientAdapter implements FileClient {

    /**
     * 构造远程文件客户端。
     *
     * @param gateway 远程网关
     */
    public FeignFileClientAdapter(CommonRemoteGateway gateway) {
        super(gateway);
    }

    @Override
    public List<FileBindingDto> listByBiz(String bizType, String bizId) {
        return unwrap(gateway().listByBiz(bizType, bizId));
    }

    @Override
    public void bind(FileBindCommand command) {
        unwrap(gateway().bind(command));
    }

    @Override
    public void unbind(FileUnbindCommand command) {
        unwrap(gateway().unbind(command));
    }

    @Override
    public void unbindByBiz(String bizType, String bizId) {
        unwrap(gateway().unbindByBiz(bizType, bizId));
    }

    @Override
    public PresignedDownload presignedDownload(Long fileId, DownloadDisposition disposition) {
        return unwrap(gateway().presignedDownload(fileId, disposition));
    }
}
