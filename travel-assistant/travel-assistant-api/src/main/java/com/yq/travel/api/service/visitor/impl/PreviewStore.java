package com.yq.travel.api.service.visitor.impl;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.yq.travel.entity.dto.visitor.Answer;
import com.yq.travel.entity.dto.visitor.Principal;
import com.yq.travel.framework.exception.VisitorException;

import lombok.extern.slf4j.Slf4j;

/** 单实例短期预览。提交时复核身份、版本和有效期，回滚后允许重试。 */
@Slf4j
@Component
final class PreviewStore {

    private final Map<String, Preview> previews = new LinkedHashMap<>();

    /**
     * 暂存一份有效期为五分钟的回答预览，同时清理不可再提交的预览。
     *
     * @param principal 生成完成后重新核验的游客身份和工作区版本
     * @param answer 待确认的完整回答及问答命中信息
     * @return 供当前游客提交该回答的随机预览标识
     * @throws VisitorException 本实例的预览容量已满时抛出
     */
    synchronized String add(Principal principal, Answer answer) {
        Instant now = Instant.now();
        // 过期记录可全局清理，旧版本记录只清理本次已核验的游客。
        previews.values().removeIf(preview -> !now.isBefore(preview.expires())
                || (preview.owner() == principal.id() && preview.version() < principal.version()));
        List<String> previewIds = previews.entrySet().stream()
                .filter(entry -> entry.getValue().belongsTo(principal))
                .map(Map.Entry::getKey)
                .toList();
        // 同一游客、同一版本最多保存八份；先淘汰最早生成的，再检查全局容量。
        if (previewIds.size() >= 8) {
            previews.remove(previewIds.get(0));
        }
        if (previews.size() >= 2048) {
            log.warn("回答预览未签发，阶段=暂存预览，原因=预览容量已满，错误类型=容量限制，当前数量={}", previews.size());
            throw new VisitorException(503, "服务繁忙，请稍后重试");
        }
        String previewId = UUID.randomUUID().toString();
        previews.put(previewId, new Preview(principal.id(), principal.version(), answer, now.plusSeconds(300)));
        return previewId;
    }

    /**
     * 按预览标识查找当前游客可提交的回答，不在外层事务提交前移除预览。
     *
     * @param principal 执行命令时锁定并校验的游客身份和版本
     * @param previewId 客户端提交的预览标识
     * @return 服务器暂存的原始回答
     * @throws VisitorException 预览不存在、归属或版本不符、已过期时抛出
     */
    synchronized Answer find(Principal principal, String previewId) {
        Preview preview = previews.get(previewId);
        // 所有失效情形统一提示，不向调用方暴露其他游客的预览是否存在。
        if (preview == null || !preview.belongsTo(principal) || !Instant.now().isBefore(preview.expires())) {
            log.warn("回答提交被拒绝，阶段=复核预览，原因=预览不可用或已过期，错误类型=预览失效");
            throw new VisitorException(409, "本轮回答已失效，请重新提问");
        }
        return preview.answer();
    }

    /**
     * 绑定游客身份和工作区版本的一次回答预览。
     *
     * @param owner 所属游客编号
     * @param version 生成预览时的工作区版本
     * @param answer 等待提交的原始回答
     * @param expires 预览失效时刻
     */
    private record Preview(long owner, long version, Answer answer, Instant expires) {

        /**
         * 比较预览与当前游客的归属和版本，不在此处判断有效期。
         *
         * @param principal 待核对的游客身份和版本
         * @return 游客编号和工作区版本均一致时返回 true
         */
        boolean belongsTo(Principal principal) {
            return owner == principal.id() && version == principal.version();
        }

    }

}
