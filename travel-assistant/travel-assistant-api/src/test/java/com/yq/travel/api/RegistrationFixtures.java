package com.yq.travel.api;

import com.yq.travel.entity.dto.visitor.AuthSession;
import com.yq.travel.service.visitor.VisitorAccountService;

import java.util.UUID;

/** 仅供测试和联调工具生成临时注册资料，不依赖本机文件或真实账号。 */
final class RegistrationFixtures {

    /** 工具类不允许实例化。 */
    private RegistrationFixtures() {
    }

    /**
     * 在调用方已隔离的内存库或临时表中注册唯一的测试账号。
     *
     * @param accounts 隔离数据源对应的账号服务
     * @return 注册后签发的登录会话
     */
    static AuthSession register(VisitorAccountService accounts) {
        return accounts.register(UUID.randomUUID().toString(), UUID.randomUUID().toString(), "联调旅人");
    }

}
