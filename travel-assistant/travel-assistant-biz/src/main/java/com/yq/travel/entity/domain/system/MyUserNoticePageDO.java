package com.yq.travel.entity.domain.system;

import java.time.LocalDateTime;

import com.yq.travel.framework.arch.contract.BaseDO;
import org.apache.ibatis.type.Alias;
import lombok.Data;

/**
 * 我的通知分页列表 DO（联表查询结果）
 *
 * @author system
 */
@Data
@Alias("MyUserNoticePageDO")
public class MyUserNoticePageDO extends BaseDO {

    /** 通知ID */
//    private Long id;
    /** 通知标题 */
    private String title;
    /** 通知类型 */
    private Integer type;
    /** 发布人姓名 */
    private String publisherName;
    /** 发布时间 */
    private LocalDateTime publishTime;
    /** 是否已读 */
    private Integer isRead;
    /** 通知等级 */
    private String level;
}
