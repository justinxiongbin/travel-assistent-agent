package com.yq.travel.service.visitor;

import com.yq.travel.entity.dto.visitor.Principal;
import com.yq.travel.entity.dto.visitor.Workspace;

public interface VisitorWorkspaceService {
    Workspace read(Principal principal);

    /** 只接受服务端生成的工作区快照，外层业务事务负责身份行锁和命令执行。 */
    void persist(Principal principal, Workspace old, Workspace next, Boolean faq, String action);
}
