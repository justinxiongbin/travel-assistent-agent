package com.yq.travel.agent.planning;

/** Agent 通过这里把进度和正文传给 API。普通问答使用 NONE，不发送中间消息。 */
public interface TravelEvents {

    TravelEvents NONE = new TravelEvents() {
    };

    /**
     * 告诉客户端现在正在做什么，例如“正在查询长沙天气”。
     *
     * @param message 可展示的进度说明
     */
    default void status(String message) {
    }

    /**
     * 发送一段最终正文，客户端将它追加到已显示的文字后面。完整回答和 previewId 由 API 另行发送。
     *
     * @param text 本次新增的正文
     */
    default void delta(String text) {
    }

}
