package com.yq.travel.entity.domain.system;

import com.yq.travel.framework.arch.contract.BaseDO;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("ConfigDO")
public class ConfigDO extends BaseDO {

	private String configName;

	private String configKey;

	private String configValue;

	private String remark;

}