package com.yq.travel.entity.vo.system;

import java.io.Serial;
import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.yq.travel.framework.arch.contract.BaseVO;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class NoticeVO extends BaseVO {

	@Serial
	private static final long serialVersionUID = 1L;

	private String title;

	private String content;

	private Integer type;

	private String level;

	private Integer targetType;

	private List<String> targetUserIds;

	private Long publisherId;

	private String publisherName;

	private Integer publishStatus;

	private Integer isRead;

	@JsonFormat(pattern = "yyy-MM-dd HH:mm:ss", locale = "zh", timezone = "GMT+8")
	private LocalDateTime publishTime;

	@JsonFormat(pattern = "yyy-MM-dd HH:mm:ss", locale = "zh", timezone = "GMT+8")
	private LocalDateTime revokeTime;

}