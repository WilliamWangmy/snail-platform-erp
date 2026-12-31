package com.snail.erp.common.application.notify.model;

/**
 * 公告多语言内容应用层数据模型。
 */
public class AnnouncementContentData {

    /** 所属公告 ID。 */
    public Long announcementId;
    /** 语言标签。 */
    public String locale;
    /** 标题。 */
    public String title;
    /** 清洗后的正文 HTML。 */
    public String content;
}
