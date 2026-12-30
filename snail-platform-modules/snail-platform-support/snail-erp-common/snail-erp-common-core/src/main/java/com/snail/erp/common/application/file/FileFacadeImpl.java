package com.snail.erp.common.application.file;

import com.snail.erp.common.api.file.DownloadDisposition;
import com.snail.erp.common.api.file.FileBindCommand;
import com.snail.erp.common.api.file.FileBindingDto;
import com.snail.erp.common.api.file.FileFacade;
import com.snail.erp.common.api.file.FileUnbindCommand;
import com.snail.erp.common.api.file.PresignedDownload;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 跨模块文件契约实现：仅做参数透传，业务规则统一在 {@link FileApplicationService}。
 */
@Service
public class FileFacadeImpl implements FileFacade {

    /** 文件应用服务。 */
    private final FileApplicationService fileApplicationService;

    /**
     * 构造文件契约实现。
     *
     * @param fileApplicationService 文件应用服务
     */
    public FileFacadeImpl(FileApplicationService fileApplicationService) {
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
