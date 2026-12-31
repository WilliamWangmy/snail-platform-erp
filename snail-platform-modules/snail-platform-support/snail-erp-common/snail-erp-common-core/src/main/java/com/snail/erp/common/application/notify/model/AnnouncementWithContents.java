package com.snail.erp.common.application.notify.model;

import java.util.List;

/**
 * 管理端公告候选：主档与全部多语言内容。
 */
public class AnnouncementWithContents {

    /** 公告主档。 */
    public AnnouncementData announcement;
    /** 该公告的全部多语言内容（按 locale 升序）。 */
    public List<AnnouncementContentData> contents;
}
