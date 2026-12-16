package com.yq.travel.entity.domain.system;

import com.yq.travel.framework.arch.contract.BaseDO;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;

import java.util.Set;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("RolePermsDO")
public class RolePermsDO extends BaseDO {


    /**
     * 角色编码
     */
    private String roleCode;

    /**
     * 权限集合
     */
    private Set<String> perms;


}
