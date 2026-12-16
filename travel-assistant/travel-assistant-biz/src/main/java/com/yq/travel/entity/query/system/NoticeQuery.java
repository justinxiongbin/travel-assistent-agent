package com.yq.travel.entity.query.system;

import java.time.LocalDateTime;
import com.yq.travel.framework.arch.contract.BaseQuery;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("NoticeQuery")
public class NoticeQuery extends BaseQuery {

	private String title;

	private String content;

	private Integer type;

	private String level;

	private Integer targetType;

//	private String targetUserIds;

	private Long publisherId;

	private Integer publishStatus;

	private LocalDateTime publishTime;

	private LocalDateTime revokeTime;

}