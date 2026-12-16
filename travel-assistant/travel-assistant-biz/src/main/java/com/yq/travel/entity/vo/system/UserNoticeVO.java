package com.yq.travel.entity.vo.system;

import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.yq.travel.framework.arch.contract.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class UserNoticeVO extends BaseVO {

	private static final long serialVersionUID = 1L;

	private Long noticeId;

	private Long userId;

	@Schema(description = "通知标题")
	private String title;

	@Schema(description = "通知类型")
	private Integer type;

	@Schema(description = "通知等级")
	private String level;

	@Schema(description = "发布人姓名")
	private String publisherName;

	@Schema(description = "发布时间")
	@JsonFormat(pattern = "yyyy-MM-dd HH:mm")
	private LocalDateTime publishTime;

	private Long isRead;
}