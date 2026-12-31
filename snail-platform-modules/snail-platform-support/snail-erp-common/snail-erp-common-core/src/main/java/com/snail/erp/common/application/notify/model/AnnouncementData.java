package com.snail.erp.common.application.notify.model;

import java.time.Instant;

/**
 * 公告主档应用层数据模型，由持久层仓库转换返回，不暴露持久化 PO。
 */
public class AnnouncementData {

    /** 主键。 */
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 公告编码，租户内唯一。 */
    public String announcementCode;
    /** 公告分类。 */
    public String category;
    /** 优先级。 */
    public String priority;
    /** 是否置顶：1 是 0 否。 */
    public Integer pinned;
    /** 公告状态。 */
    public String status;
    /** 受众类型 ALL/USER。 */
    public String audienceType;
    /** 计划/实际生效时间。 */
    public Instant publishAt;
    /** 过期时间。 */
    public Instant expireAt;
    /** 实际发布时刻。 */
    public Instant publishedAt;
    /** 撤回时刻。 */
    public Instant withdrawnAt;
    /** 发布人 ID。 */
    public Long publisherId;
    /** 发布人姓名快照。 */
    public String publisherName;
    /** 撤回人 ID。 */
    public Long withdrawerId;
    /** 撤回人姓名快照。 */
    public String withdrawerName;
    /** 创建人 ID。 */
    public Long creatorId;
    /** 创建人姓名快照。 */
    public String creatorName;
    /** 创建时间 UTC。 */
    public Instant createTime;
    /** 最后更新人 ID。 */
    public Long updaterId;
    /** 最后更新人姓名快照。 */
    public String updaterName;
    /** 最后更新时间 UTC。 */
    public Instant updateTime;
    /** 乐观锁版本。 */
    public Integer version;
}
