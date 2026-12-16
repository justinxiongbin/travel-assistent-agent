package com.yq.travel.entity.dto.operation;

import java.io.Serial;
import java.time.LocalDateTime;

import com.yq.travel.framework.arch.contract.BaseDTO;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class HealthTipDTO extends BaseDTO {

	@Serial
	private static final long serialVersionUID = 1L;

	private String summary;

	private String content;

	@Schema(description = "发布状态：0-草稿，1-已发布，2-下架")
	private Integer publishStatus;

	private LocalDateTime publishTime;

}
