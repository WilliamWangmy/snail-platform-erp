package com.snail.erp.common.api.notify;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/**
 * 创建/编辑公告请求；编辑时公告编码不可变，状态下发由发布/撤回接口控制。
 *
 * @param announcementCode 公告编码，创建后不可变，租户内唯一
 * @param category 公告分类，缺省 NOTICE
 * @param priority 优先级 LOW/NORMAL/HIGH/URGENT，缺省 NORMAL
 * @param pinned 是否置顶，缺省 false
 * @param audienceType 受众类型 ALL/USER，缺省 ALL
 * @param targetUserIds USER 受众的显式用户 ID 列表，ALL 时为空
 * @param publishAt 计划生效时间，可空（发布时为空表示立即）
 * @param expireAt 过期时间，可空；必须晚于 publishAt
 * @param contents 多语言内容，必须包含默认语言
 * @param fileIds 附件文件 ID 列表，按顺序保存
 * @param version 编辑时的乐观锁版本号，可空；提供时必须与服务端当前版本一致，否则 409。创建时忽略
 */
public record UpsertAnnouncementRequest(
        @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,63}$") String announcementCode,
        @Size(max = 32) @Pattern(regexp = "^[A-Z][A-Z0-9_]{0,31}$") String category,
        @Size(max = 16) String priority,
        Boolean pinned,
        @Size(max = 16) String audienceType,
        List<Long> targetUserIds,
        Instant publishAt,
        Instant expireAt,
        @NotEmpty @Valid List<AnnouncementContentRequest> contents,
        List<Long> fileIds,
        Long version) {
}
