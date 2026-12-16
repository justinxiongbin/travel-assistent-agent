package com.yq.travel.backend.entity.vo.system;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.Set;

/**
 * @author 31598
 */
@Schema(description ="当前登录用户对象")
@Data
public class CurrentUserVO implements Serializable {

    @Schema(description="用户ID")
    private Long userId;

    @Schema(description="用户名")
    private String username;

    @Schema(description="用户昵称")
    private String nickname;

    @Schema(description="头像地址")
    private String avatar;

    @Schema(description="用户角色编码集合")
    private Set<String> roles;

    @Schema(description="用户权限标识集合")
    private Set<String> perms;

    @Schema(description = "是否超级管理员")
    private Boolean isRoot;

}
