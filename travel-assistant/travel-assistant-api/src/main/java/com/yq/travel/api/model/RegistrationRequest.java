package com.yq.travel.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 客户端注册账号时提交的 JSON 资料。
 *
 * @param username 登录用户名
 * @param password 注册密码
 * @param nickname 个人资料昵称
 */
public record RegistrationRequest(
        @NotBlank @Size(max = 64) String username,
        @NotBlank @Size(min = 8, max = 128) String password,
        @NotBlank @Size(max = 64) String nickname) {

    /**
     * 避免调试输出携带密码、个人资料或文件信息。
     *
     * @return 不含注册内容的固定占位文本
     */
    @Override
    public String toString() {
        return "RegistrationRequest[redacted]";
    }

}
