package com.yq.travel.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 已注册用户登录时提交的账号凭据。
 *
 * @param username 用户名
 * @param password 本次提交的密码，仅用于登录校验
 */
public record Credentials(
        @NotBlank @Size(max = 128) String username,
        @NotBlank @Size(max = 128) String password) {

    /**
     * 覆盖记录类型默认的字符串表示，避免调试输出包含账号或密码。
     *
     * @return 不含任何凭据的固定占位文本
     */
    @Override
    public String toString() {
        return "Credentials[redacted]";
    }

}
