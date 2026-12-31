package com.snail.erp.common.api.client;

import com.snail.erp.common.api.file.DownloadDisposition;
import com.snail.erp.common.api.file.FileBindCommand;
import com.snail.erp.common.api.file.FileBindingDto;
import com.snail.erp.common.api.file.FileUnbindCommand;
import com.snail.erp.common.api.file.PresignedDownload;
import java.util.List;

/**
 * 跨模块文件业务客户端契约：支持本地调用、URL 直连与服务名发现三种模式。
 *
 * <p>业务模块只依赖本接口，不访问 common 表或对象存储 SDK。</p>
 */
public interface FileClient {

    /**
     * 查询某业务对象已绑定的文件。
     *
     * @param bizType 业务类型稳定编码
     * @param bizId 业务对象 ID 字符串
     * @return 绑定文件列表
     */
    List<FileBindingDto> listByBiz(String bizType, String bizId);

    /**
     * 将 AVAILABLE 文件绑定到业务对象；重复绑定幂等。
     *
     * @param command 绑定命令
     */
    void bind(FileBindCommand command);

    /**
     * 精确解除一条绑定；不存在时幂等返回。
     *
     * @param command 解绑命令
     */
    void unbind(FileUnbindCommand command);

    /**
     * 解除某业务对象下的全部绑定，供业务删除时调用。
     *
     * @param bizType 业务类型稳定编码
     * @param bizId 业务对象 ID 字符串
     */
    void unbindByBiz(String bizType, String bizId);

    /**
     * 为 AVAILABLE 文件生成短时下载地址；业务访问授权由调用方负责。
     *
     * @param fileId 文件对象 ID
     * @param disposition 响应头策略
     * @return 预签名下载结果
     */
    PresignedDownload presignedDownload(Long fileId, DownloadDisposition disposition);
}
