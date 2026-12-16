package com.yq.travel.api.service.visitor.impl;

import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.yq.travel.agent.planning.TravelAgent;
import com.yq.travel.agent.planning.TravelEvents;
import com.yq.travel.api.model.PreviewRequest;
import com.yq.travel.api.model.PreviewResult;
import com.yq.travel.api.model.WorkspaceCommand;
import com.yq.travel.api.model.WorkspaceContext;
import com.yq.travel.api.model.WorkspaceSnapshot;
import com.yq.travel.api.security.SignInLimiter;
import com.yq.travel.api.service.visitor.VisitorApplicationService;
import com.yq.travel.entity.dto.visitor.Answer;
import com.yq.travel.entity.dto.visitor.Principal;
import com.yq.travel.entity.dto.visitor.Workspace;
import com.yq.travel.framework.exception.VisitorException;
import com.yq.travel.service.visitor.VisitorAccountService;
import com.yq.travel.service.visitor.VisitorWorkspaceService;
import com.yq.travel.service.visitor.WorkspaceEditor;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 处理用户的会话、偏好和行程。preview 负责生成并暂存回答，command 收到 commit 后才写入聊天记录。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VisitorApplicationServiceImpl implements VisitorApplicationService {

    private final VisitorAccountService visitorAccountService;

    private final VisitorWorkspaceService visitorWorkspaceService;

    private final WorkspaceReader workspaceReader;

    private final TravelAgent travelAgent;

    private final PreviewStore previewStore;

    private final SignInLimiter signInLimiter;

    /**
     * 读取当前用户的资料、聊天记录、偏好和行程，一起返回给客户端。
     *
     * @param authorization 请求携带的游客身份令牌
     * @return 游客公开资料、工作区版本和对应内容
     */
    @Override
    public WorkspaceSnapshot load(String authorization) {
        long started = System.nanoTime();
        WorkspaceContext workspaceContext = workspaceReader.read(authorization);
        Principal principal = workspaceContext.principal();
        log.info("登录校验通过，工作区读取完成，版本={}，耗时{}ms",
                principal.version(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        // 只返回客户端所需的游客资料，不直接序列化服务端身份对象。
        return new WorkspaceSnapshot(principal.profile(), principal.version(), workspaceContext.workspace());
    }

    /**
     * 普通问答也走下面的 preview 方法。传 null 表示不发进度和正文片段，只返回完整回答。
     *
     * @param authorization 请求携带的游客身份令牌
     * @param previewRequest 当前版本、问题和本轮联网授权
     * @return 等待客户端确认的回答预览
     */
    @Override
    public PreviewResult preview(String authorization, PreviewRequest previewRequest) {
        return preview(authorization, previewRequest, null);
    }

    /**
     * 普通问答和流式问答共用这个方法。先读完用户数据并结束只读事务，再调用 Agent 生成回答。
     *
     * @param authorization 请求携带的游客身份令牌
     * @param previewRequest 版本、问题、重新生成标记及本轮授权
     * @param events 流式请求用它向客户端发送进度和正文；普通请求传 null
     * @return 完整回答和 previewId，此时还没有写入聊天记录
     */
    @Override
    public PreviewResult preview(String authorization, PreviewRequest previewRequest, TravelEvents events) {
        // 1. 确认用户身份，读取会话、偏好和行程。核对客户端的数据版本，再检查该账号的提问次数是否超限。
        long started = System.nanoTime();
        WorkspaceContext snapshot = workspaceReader.read(authorization);
        Principal principal = snapshot.principal();
        checkVersion(principal, previewRequest.version());
        signInLimiter.check("chat:" + principal.id());
        log.info("问答鉴权、版本和限流校验通过，版本={}，耗时{}ms",
                principal.version(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));

        // 2. 通过检查后，给流式客户端发送第一条进度提示。普通请求跳过这一步。
        if (events != null) {
            events.status("正在查找旅行资料");
        }

        // 3. 把用户数据、本轮问题和联网授权交给 Agent 生成回答，不把登录令牌传给模型。
        long generating = System.nanoTime();
        log.info("开始生成问答预览，返回方式={}，重新生成={}",
                events == null ? "普通响应" : "SSE 流式响应", previewRequest.regenerate() ? "是" : "否");
        Answer answer = travelAgent.ask(snapshot.workspace(), previewRequest.question().strip(),
                previewRequest.regenerate(), previewRequest.aiConsent(), events);
        log.info("行程助手调用完成，卡片={}，耗时{}ms",
                answer.turn().reply().card(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - generating));

        // 4. 再次确认用户仍已登录，数据也没有变化，避免把根据旧行程生成的回答当成最新结果。
        Principal current = visitorAccountService.identity(authorization, false);
        if (current.id() != principal.id()) {
            throw new VisitorException(401, "请重新登录");
        }
        checkVersion(current, principal.version());

        // 5. 把回答暂存在内存中，生成 previewId，连同完整回答返回给控制器。此时还没写入聊天记录。
        String previewId = previewStore.add(current, answer);
        log.info("问答身份和版本复核通过，预览已暂存，尚未写入会话，版本={}", current.version());
        return new PreviewResult(previewId, answer.turn().reply());
    }

    /**
     * 按客户端指定的操作修改会话、偏好或行程。检查版本和保存修改在同一个事务内完成，失败就回滚。
     *
     * @param authorization 请求携带的游客身份令牌
     * @param workspaceCommand 待执行的工作区命令及业务参数
     * @return 保存后的工作区快照及递增后的版本
     */
    @Transactional(rollbackFor = Exception.class)
    @Override
    public WorkspaceSnapshot command(String authorization, WorkspaceCommand workspaceCommand) {
        // 锁定当前用户的记录并核对版本，防止两台设备同时修改时互相覆盖。
        Principal principal = visitorAccountService.identity(authorization, true);
        checkVersion(principal, workspaceCommand.getVersion());
        log.info("工作区鉴权和版本校验通过，版本={}", principal.version());
        Workspace previousWorkspace = visitorWorkspaceService.read(principal);
        WorkspaceEditor workspaceEditor = new WorkspaceEditor(previousWorkspace);
        Boolean faqHit = null;
        String action = required(workspaceCommand.getAction());
        switch (action) {
            case "start" -> workspaceEditor.start(workspaceCommand.getTripId());
            case "selectChat" -> workspaceEditor.selectChat(required(workspaceCommand.getId()));
            case "deleteChat" -> workspaceEditor.deleteChat(required(workspaceCommand.getId()));
            case "saveDraft" -> workspaceEditor.saveDraft(workspaceCommand.getName(),
                    workspaceCommand.getStartDate(), workspaceCommand.isDateProvided());
            case "rename" -> workspaceEditor.rename(required(workspaceCommand.getId()), workspaceCommand.getName());
            case "reschedule" -> {
                // 显式传入 null 表示日期待定；完全省略日期字段不是改期请求。
                if (!workspaceCommand.isDateProvided()) {
                    throw new VisitorException(400, "请指定日期或选择待定");
                }
                workspaceEditor.reschedule(required(workspaceCommand.getId()), workspaceCommand.getStartDate());
            }
            case "updateRoute" -> {
                if (!workspaceCommand.completeRoute()) {
                    throw new VisitorException(400, "请检查起终点和住宿区域");
                }
                workspaceEditor.updateRoute(required(workspaceCommand.getId()), workspaceCommand.getOrigin(),
                        workspaceCommand.getReturnPoint(), workspaceCommand.getStay());
            }
            case "deleteTrip" -> workspaceEditor.deleteTrip(required(workspaceCommand.getId()));
            case "decide" -> workspaceEditor.decide(required(workspaceCommand.getAccept()));
            case "preferences" -> workspaceEditor.setPreferences(workspaceCommand.getPreferences());
            case "memory" -> workspaceEditor.setMemory(required(workspaceCommand.getEnabled()));
            case "commit" -> {
                // 用 previewId 取回暂存的原始回答，追加到当前会话。不接受客户端改写的行程或费用。
                Answer answer = previewStore.find(principal, required(workspaceCommand.getPreviewId()));
                workspaceEditor.append(answer.turn());
                faqHit = answer.faqHit();
            }
            default -> throw new VisitorException(400, "不支持此操作");
        }
        // 只记录上面已识别的操作名，再将修改保存到数据库，把新版本和最新数据返回给客户端。
        log.info("工作区命令执行完成，开始持久化，操作={}", action);
        Workspace nextWorkspace = workspaceEditor.snapshot();
        visitorWorkspaceService.persist(principal, previousWorkspace, nextWorkspace, faqHit, action);
        return new WorkspaceSnapshot(principal.profile(), principal.version() + 1, nextWorkspace);
    }

    /**
     * 检查客户端或生成回答前读取的版本是否仍然有效。数据有变化时，提示用户刷新。
     *
     * @param principal 本次读取或锁定的游客身份
     * @param version 请求或生成前快照中的预期版本
     * @throws VisitorException 未提供版本时拒绝请求，版本不一致时提示刷新
     */
    private static void checkVersion(Principal principal, Long version) {
        if (principal.version() != required(version)) {
            log.warn("工作区操作被拒绝，阶段=校验版本，原因=记录已更新，错误类型=版本冲突，当前版本={}，预期版本={}",
                    principal.version(), version);
            throw new VisitorException(409, "记录已更新，请刷新后再试");
        }
    }

    /**
     * 检查命令所需的参数是否存在，保留 false 和零等有效值。
     *
     * @param value 待检查的参数
     * @param <T> 参数类型
     * @return 已确认非空的原始参数
     * @throws VisitorException 参数为 null 时抛出，HTTP 状态为 400
     */
    private static <T> T required(T value) {
        if (value == null) {
            throw new VisitorException(400, "请检查输入内容");
        }
        return value;
    }

}
