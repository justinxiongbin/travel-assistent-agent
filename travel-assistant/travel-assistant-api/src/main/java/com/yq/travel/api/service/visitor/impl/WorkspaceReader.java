package com.yq.travel.api.service.visitor.impl;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.yq.travel.api.model.WorkspaceContext;
import com.yq.travel.entity.dto.visitor.Principal;
import com.yq.travel.service.visitor.VisitorAccountService;
import com.yq.travel.service.visitor.VisitorWorkspaceService;

import lombok.RequiredArgsConstructor;

/** 用独立 Bean 保证读取事务在远程模型、天气调用之前结束。 */
@Component
@RequiredArgsConstructor
class WorkspaceReader {

    private final VisitorAccountService visitorAccountService;

    private final VisitorWorkspaceService visitorWorkspaceService;

    /**
     * 在可重复读的只读事务中加载身份和工作区，确保版本与实际读取的内容一致。
     *
     * @param authorization 请求携带的游客身份令牌
     * @return 当前游客及工作区的同一事务快照
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public WorkspaceContext read(String authorization) {
        // 仅按已认证的游客身份读取数据，预览准备阶段不持有写锁。
        Principal principal = visitorAccountService.identity(authorization, false);
        return new WorkspaceContext(principal, visitorWorkspaceService.read(principal));
    }

}
