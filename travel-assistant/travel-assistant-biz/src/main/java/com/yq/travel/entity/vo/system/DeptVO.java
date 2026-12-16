package com.yq.travel.entity.vo.system;

import com.yq.travel.framework.arch.contract.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Schema(description = "部门视图对象")
@Data
@EqualsAndHashCode(callSuper = true)
public class DeptVO extends BaseVO {

    @Schema(description = "父部门ID")
    private Long parentId;

    @Schema(description = "部门名称")
    private String name;

    @Schema(description = "部门编号")
    private String code;

    @Schema(description = "排序")
    private Integer sort;

    @Schema(description = "状态(0:启用；1:禁用)")
    private Integer status;

    @Schema(description = "子部门")
    private List<DeptVO> children;

}



