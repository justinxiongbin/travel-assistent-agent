package com.yq.travel.entity.query.operation;

import java.time.LocalDateTime;

import com.yq.travel.framework.arch.contract.BaseQuery;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("HealthTipQuery")
public class HealthTipQuery extends BaseQuery {

	private String summary;

	private String content;

	private Integer publishStatus;

	private LocalDateTime publishTime;

}
