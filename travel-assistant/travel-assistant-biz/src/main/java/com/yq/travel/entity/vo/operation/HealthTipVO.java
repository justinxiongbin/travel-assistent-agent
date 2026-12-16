package com.yq.travel.entity.vo.operation;

import java.io.Serial;
import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.yq.travel.framework.arch.contract.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 康养小贴士视图对象
 *
 * @author Theo
 * @since 2026-04-29
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "康养小贴士VO")
public class HealthTipVO extends BaseVO {

	@Serial
	private static final long serialVersionUID = 1L;

	@Schema(description = "简介")
	private String summary;

	@Schema(description = "富文本内容")
	private String content;

	@Schema(description = "发布状态：0-草稿，1-已发布，2-下架")
	private Integer publishStatus;

	@Schema(description = "发布时间")
	@JsonFormat(pattern = "yyy-MM-dd HH:mm:ss", locale = "zh", timezone = "GMT+8")
	private LocalDateTime publishTime;

}
