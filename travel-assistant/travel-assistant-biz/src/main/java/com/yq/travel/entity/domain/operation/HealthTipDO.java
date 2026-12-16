package com.yq.travel.entity.domain.operation;

import java.time.LocalDateTime;

import com.yq.travel.framework.arch.contract.BaseDO;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("HealthTipDO")
public class HealthTipDO extends BaseDO {

	private String summary;

	private String content;

	private Integer publishStatus;

	private LocalDateTime publishTime;

}
