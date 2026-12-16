package com.yq.travel.entity.vo.system;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.yq.travel.framework.arch.contract.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 我的通知分页列表 VO
 *
 * @author system
 */
@Data
@Schema(description = "我的通知分页VO")
public class MyUserNoticePageVO extends BaseVO {

//    @Schema(description = "通知ID")
//    private Long id;

    @Schema(description = "通知标题")
    private String title;

    @Schema(description = "通知类型")
    private Integer type;

    @Schema(description = "发布人姓名")
    private String publisherName;

    @Schema(description = "发布时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
    private LocalDateTime publishTime;

    @Schema(description = "是否已读")
    private Integer isRead;

    @Schema(description = "通知等级")
    private String level;
}
