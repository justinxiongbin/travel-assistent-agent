package com.yq.travel.entity.query.system;

import java.time.LocalDateTime;
import com.yq.travel.framework.arch.contract.BaseQuery;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("ConfigQuery")
public class ConfigQuery extends BaseQuery {

	private String configName;

	private String configKey;

	private String configValue;

	private String remark;

}