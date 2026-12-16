package com.yq.travel.service.visitor;

import com.yq.travel.entity.dto.visitor.AuthSession;
import com.yq.travel.entity.dto.visitor.Principal;

/** 与系统管理员分离的客户端注册账号和登录态。 */
public interface VisitorAccountService {

    /**
     * 注册正式账号并签发本次登录令牌。
     *
     * @param username 用户名
     * @param password 待派生的密码
     * @param nickname 展示昵称
     * @return 登录令牌和用户资料
     */
    AuthSession register(String username, String password, String nickname);

    /**
     * 验证已有账号的密码，不自动注册。
     *
     * @param username 用户名
     * @param password 登录密码
     * @return 登录令牌和用户资料
     */
    AuthSession login(String username, String password);

    /**
     * 校验当前请求的登录身份。
     *
     * @param authorization 请求中的 Bearer 认证头
     * @param lock 写入工作区前是否在同一事务中锁定用户和会话
     * @return 已验证的账号与工作区信息
     */
    Principal identity(String authorization, boolean lock);

    /**
     * 撤销当前设备的登录令牌。
     *
     * @param authorization 请求中的 Bearer 认证头
     */
    void logout(String authorization);

}
