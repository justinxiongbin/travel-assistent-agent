package com.yq.travel.api.service.visitor;

import com.yq.travel.agent.planning.TravelEvents;
import com.yq.travel.api.model.PreviewRequest;
import com.yq.travel.api.model.PreviewResult;
import com.yq.travel.api.model.WorkspaceCommand;
import com.yq.travel.api.model.WorkspaceSnapshot;

/** 游客工作区的读取、问答预览和命令提交入口。 */
public interface VisitorApplicationService {

    /**
     * 读取当前游客的工作区，不接受客户端指定的游客编号。
     *
     * @param authorization 请求携带的游客身份令牌
     * @return 同一版本的游客资料和工作区快照
     */
    WorkspaceSnapshot load(String authorization);

    /**
     * 生成并暂存回答，一次性返回结果，不发送中间进度。
     *
     * @param authorization 请求携带的游客身份令牌
     * @param previewRequest 当前工作区版本、问题及本轮授权信息
     * @return 完整回答和提交这轮对话时要用的 previewId
     */
    PreviewResult preview(String authorization, PreviewRequest previewRequest);

    /**
     * 检查用户身份和数据版本，调用 Agent 生成回答，再暂存回答。传入 events 时还会发送进度和正文。
     *
     * @param authorization 请求携带的游客身份令牌
     * @param previewRequest 当前工作区版本、问题及本轮授权信息
     * @param events 用来发送进度和正文的回调；普通请求传 null
     * @return 完整回答和 previewId，客户端可用这个 ID 提交本轮对话
     */
    PreviewResult preview(String authorization, PreviewRequest previewRequest, TravelEvents events);

    /**
     * 保存用户对会话、偏好或行程所做的操作。提交回答时，按 previewId 取回服务端暂存的回答。
     *
     * @param authorization 请求携带的游客身份令牌
     * @param workspaceCommand 命令名称、预期版本及该命令所需的业务参数
     * @return 命令执行成功后的工作区及新版本
     */
    WorkspaceSnapshot command(String authorization, WorkspaceCommand workspaceCommand);

}
