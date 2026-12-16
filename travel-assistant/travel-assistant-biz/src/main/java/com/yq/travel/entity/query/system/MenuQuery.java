package com.yq.travel.entity.query.system;

import com.yq.travel.framework.arch.contract.BaseQuery;
import com.yq.travel.framework.biz.model.KeyValue;
import io.swagger.v3.oas.annotations.media.Schema;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.validator.constraints.Range;

import java.util.List;
import java.util.Set;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("MenuQuery")
public class MenuQuery extends BaseQuery {

	@Schema(description="状态(1->显示；0->隐藏)")
	private Integer status;

	/**
	 * 菜单类型(C-目录 M-菜单 B-按钮)
	 */
	private String type;

	/**
	 * 菜单类型(C-目录 M-菜单 B-按钮)
	 */
	private String notType;
	/**
	 * 菜单类型(C-目录 M-菜单 B-按钮)
	 */
	private Set<String> types;

	/**
	 * 路由路径（Vue Router 中定义的 URL 路径）
	 */
	private String routePath;

	private String routeName;

	private String treePath;

	@Schema(description = "父菜单ID")
	private Long parentId;

	@Schema(description = "菜单名称")
	private String name;

	@Schema(description = "组件路径(vue页面完整路径，省略.vue后缀)")
	private String component;

	@Schema(description = "权限标识")
	private String perm;

	@Schema(description = "显示状态(1:显示;0:隐藏)")
	@Range(max = 1, min = 0, message = "显示状态不正确")
	private Integer visible;

	@Schema(description = "排序(数字越小排名越靠前)")
	private Integer sort;

	@Schema(description = "菜单图标")
	private String icon;

	@Schema(description = "跳转路径")
	private String redirect;

	@Schema(description = "【菜单】是否开启页面缓存", example = "1")
	private Integer keepAlive;

	@Schema(description = "【目录】只有一个子路由是否始终显示", example = "1")
	private Integer alwaysShow;

	@Schema(description = "路由参数")
	private List<KeyValue> params;

}