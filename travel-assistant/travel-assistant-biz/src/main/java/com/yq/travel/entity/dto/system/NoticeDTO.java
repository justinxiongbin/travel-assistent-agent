package com.yq.travel.entity.dto.system;

import java.io.Serial;
import java.time.LocalDateTime;
import java.util.List;

import com.yq.travel.framework.arch.contract.BaseDTO;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class NoticeDTO extends BaseDTO {

	@Serial
	private static final long serialVersionUID = 1L;

	private String title;

	private String content;

	private Integer type;

	private String level;

	private Integer targetType;

	@Schema(description = "接收人ID集合")
	private List<String> targetUserIds;

	private Long publisherId;

	private Integer publishStatus;

	private LocalDateTime publishTime;

	private LocalDateTime revokeTime;

	private String publisherName;

}