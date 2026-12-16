package com.yq.travel.entity.domain.system;

import lombok.Data;
import org.apache.ibatis.type.Alias;

import java.util.Set;

@Data
@Alias("UserAuthInfoDO")
public class UserAuthInfoDO {

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 用户名
     */
    private String username;

    /**
     * 昵称
     */
    private String nickname;

    /**
     * 部门ID
     */
    private Long deptId;

    /**
     * 密码（加密后）
     */
    private String password;

    /**
     * 状态（0:启用 其它:禁用）
     */
    private Integer status;

    /**
     * 角色集合
     */
    private Set<String> roles;

    /**
     * 数据权限范围
     */
    private Integer dataScope;


}
