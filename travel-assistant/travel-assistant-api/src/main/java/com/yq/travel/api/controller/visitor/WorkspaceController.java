package com.yq.travel.api.controller.visitor;

import com.yq.travel.api.model.WorkspaceCommand;
import com.yq.travel.api.model.WorkspaceSnapshot;
import com.yq.travel.api.service.visitor.VisitorApplicationService;
import com.yq.travel.framework.arch.contract.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.TimeUnit;

/** 按游客身份读取工作区，并接收带版本号的变更命令。 */
@Slf4j
@Tag(name = "游客工作区")
@RestController
@RequestMapping("/api/v1/workspace")
@RequiredArgsConstructor
public class WorkspaceController {

    private final VisitorApplicationService visitorApplicationService;

    /**
     * 读取令牌所属游客的最新工作区，供客户端展示和后续提交操作。
     *
     * @param authorization 游客的 Bearer 认证头
     * @return 用户资料、当前版本及完整工作区快照
     */
    @Operation(summary = "读取本人的会话、偏好与行程")
    @GetMapping
    public Result<WorkspaceSnapshot> load(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        return Result.success(visitorApplicationService.load(authorization));
    }

    /**
     * 接收会话、偏好和行程的修改请求。客户端确认本轮回答时，发送 commit 和 previewId 到这里。
     *
     * @param authorization 游客的 Bearer 认证头
     * @param workspaceCommand 基于已读取版本发起的操作及相应参数
     * @return 操作成功后的新版本和工作区快照
     */
    @Operation(summary = "按当前版本提交工作区操作")
    @PostMapping("/command")
    public Result<WorkspaceSnapshot> command(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody WorkspaceCommand workspaceCommand) {
        // 把操作交给服务端处理。提交回答只需要提供 previewId，不需要把回答正文再传回来。
        long started = System.nanoTime();
        WorkspaceSnapshot snapshot = visitorApplicationService.command(authorization, workspaceCommand);
        // 服务返回时修改已经保存，记录耗时，并把新版本和最新数据返回给客户端。
        log.info("工作区事务提交完成，版本={}，耗时{}ms",
                snapshot.version(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        return Result.success(snapshot);
    }

}
