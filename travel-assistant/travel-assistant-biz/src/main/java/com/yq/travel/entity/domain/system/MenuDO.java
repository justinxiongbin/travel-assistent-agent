package com.yq.travel.entity.domain.system;

import java.time.LocalDateTime;
import com.yq.travel.framework.arch.contract.BaseDO;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("MenuDO")
public class MenuDO extends BaseDO {

	private Long parentId;

	private String name;

	private String type;

	private String routeName;

	private String routePath;

	private String component;

	private String perm;

	private Integer visible;

	private Integer sort;

	private String icon;

	private String redirect;
	/**
	 * 父节点路径，以英文逗号(,)分割
	 */
	private String treePath;

	private Integer keepAlive;

	private Integer alwaysShow;

	private String params;

}