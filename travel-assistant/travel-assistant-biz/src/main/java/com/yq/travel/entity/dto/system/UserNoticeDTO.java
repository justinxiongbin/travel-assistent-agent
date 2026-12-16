package com.yq.travel.entity.dto.system;

import java.io.Serial;
import java.time.LocalDateTime;
import com.yq.travel.framework.arch.contract.BaseDTO;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class UserNoticeDTO extends BaseDTO {

	@Serial
	private static final long serialVersionUID = 1L;

	private Long noticeId;

	private Long userId;

	private Integer isRead;

	private LocalDateTime readTime;

	private String title;

}