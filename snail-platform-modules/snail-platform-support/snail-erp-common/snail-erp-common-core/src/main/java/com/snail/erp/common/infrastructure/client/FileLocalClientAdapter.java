package com.snail.erp.common.infrastructure.client;

import com.snail.erp.common.api.client.FileClient;
import com.snail.erp.common.api.file.DownloadDisposition;
import com.snail.erp.common.api.file.FileBindCommand;
import com.snail.erp.common.api.file.FileBindingDto;
import com.snail.erp.common.api.file.FileUnbindCommand;
import com.snail.erp.common.api.file.PresignedDownload;
import com.snail.erp.common.application.file.FileApplicationService;
import java.util.List;

/**
 * 本地调用模式的文件业务客户端适配器：直接委托同进程文件应用服务，不经过 HTTP。
 */
public class FileLocalClientAdapter implements FileClient {

    /** 文件应用服务。 */
    private final FileApplicationService fileApplicationService;

    /**
     * 构造本地文件客户端。
     *
     * @param fileApplicationService 文件应用服务
     */
    public FileLocalClientAdapter(FileApplicationService fileApplicationService) {
        this.fileApplicationService = fileApplicationService;
    }

    /** 查询业务对象已绑定的文件（当前租户）。 */
    @Override
    public List<FileBindingDto> listByBiz(String bizType, String bizId) {
        return fileApplicationService.listByBiz(bizType, bizId);
    }

    /** 绑定 AVAILABLE 文件到业务对象，重复绑定幂等。 */
    @Override
    public void bind(FileBindCommand command) {
        fileApplicationService.bind(command);
    }

    /** 精确解除一条绑定，不存在时幂等返回。 */
    @Override
    public void unbind(FileUnbindCommand command) {
        fileApplicationService.unbind(command);
    }

    /** 解除业务对象下的全部绑定。 */
    @Override
    public void unbindByBiz(String bizType, String bizId) {
        fileApplicationService.unbindByBiz(bizType, bizId);
    }

    /** 为 AVAILABLE 文件生成短时下载地址。 */
    @Override
    public PresignedDownload presignedDownload(Long fileId, DownloadDisposition disposition) {
        return fileApplicationService.presignedDownload(fileId, disposition);
    }
}
