package com.yq.travel.entity.domain.system;

import java.time.LocalDateTime;
import com.yq.travel.framework.arch.contract.BaseDO;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("NoticeDO")
public class NoticeDO extends BaseDO {

	private String title;

	private String content;

	private Integer type;

	private String level;

	private Integer targetType;

	private String targetUserIds;

	private Long publisherId;

	private Integer publishStatus;

	private LocalDateTime publishTime;

	private LocalDateTime revokeTime;

}