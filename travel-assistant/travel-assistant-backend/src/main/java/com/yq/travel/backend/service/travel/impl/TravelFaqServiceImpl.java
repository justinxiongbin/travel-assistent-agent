package com.yq.travel.backend.service.travel.impl;

import com.yq.travel.backend.service.travel.TravelFaqService;
import com.yq.travel.dao.travel.TravelFaqDAO;
import com.yq.travel.entity.domain.travel.TravelFaqDO;
import com.yq.travel.entity.domain.travel.TravelFaqVariantDO;
import com.yq.travel.entity.dto.travel.TravelFaqDTO;
import com.yq.travel.entity.query.travel.TravelIndexQuery;
import com.yq.travel.entity.vo.travel.TravelFaqVO;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.framework.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TravelFaqServiceImpl implements TravelFaqService {

    private final TravelFaqDAO faqDAO;

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<TravelFaqVO> queryForPage(TravelIndexQuery query) {
        TravelIndexSupport.checkPage(query, 3);
        int total = faqDAO.queryCount(query);
        List<TravelFaqVO> items = total == 0 ? List.of() : withVariants(faqDAO.queryForPage(query));
        return PagedResponse.writeSuccess(items, new Pagination(total, query));
    }

    @Override
    @Transactional(readOnly = true)
    public TravelFaqVO queryById(Long id) {
        TravelFaqDO faq = faqDAO.queryById(TravelIndexSupport.requireId(id));
        if (faq == null) {
            throw new BusinessException(ResultCode.USER_ERROR, "标准问答不存在或已删除");
        }
        return withVariants(List.of(faq)).get(0);
    }

    private List<TravelFaqVO> withVariants(List<TravelFaqDO> items) {
        if (items.isEmpty()) {
            return List.of();
        }
        List<Long> ids = items.stream().map(TravelFaqDO::getId).toList();
        Map<Long, List<String>> groups = faqDAO.queryVariants(ids).stream()
                .collect(Collectors.groupingBy(TravelFaqVariantDO::faqId,
                        Collectors.mapping(TravelFaqVariantDO::question, Collectors.toList())));
        return items.stream()
                .map(faq -> TravelFaqVO.from(faq, groups.getOrDefault(faq.getId(), List.of())))
                .toList();
    }

    @Override
    @Transactional
    public Response<Long> insert(TravelFaqDTO form) {
        long operator = TravelIndexSupport.operatorId();
        TravelFaqDO faq = toFaq(form, operator);
        faq.setCreateBy(operator);
        if (faqDAO.insert(faq) != 1 || faq.getId() == null) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "标准问答保存失败");
        }
        saveVariants(faq, form.variants(), operator);
        return Response.writeSuccess(faq.getId());
    }

    @Override
    @Transactional
    public Response<Void> updateById(Long id, TravelFaqDTO form) {
        long operator = TravelIndexSupport.operatorId();
        TravelFaqDO faq = toFaq(form, operator);
        faq.setId(TravelIndexSupport.requireId(id));
        // 锁定后再比较问题，避免并发编辑误用先前查询的批次和问法。
        TravelFaqDO current = faqDAO.lockById(id);
        if (current == null) {
            throw TravelIndexSupport.invalid("标准问答不存在或已删除");
        }
        if (current.getQuestion().equals(faq.getQuestion()) && current.getCategory().equals(faq.getCategory())) {
            List<String> existing = faqDAO.queryVariants(List.of(id)).stream().map(TravelFaqVariantDO::question).toList();
            if (existing.equals(normalizeVariants(faq, form.variants()))) {
                if (!current.getAnswer().equals(faq.getAnswer())) {
                    TravelIndexSupport.requireRows(faqDAO.updateAnswer(faq), 1);
                }
                return Response.writeSuccess();
            }
        }
        TravelIndexSupport.requireRows(faqDAO.updateById(faq), 1);
        faqDAO.deleteVariants(id);
        saveVariants(faq, form.variants(), operator);
        return Response.writeSuccess();
    }

    private static TravelFaqDO toFaq(TravelFaqDTO form, long operator) {
        if (form.answer().getBytes(StandardCharsets.UTF_8).length > 65535) {
            throw TravelIndexSupport.invalid("标准答案超过数据库文本长度");
        }
        TravelFaqDO faq = new TravelFaqDO();
        faq.setCategory(form.category().strip());
        faq.setQuestion(form.question().strip());
        faq.setAnswer(form.answer().strip());
        faq.setUpdateBy(operator);
        return faq;
    }

    private static List<String> normalizeVariants(TravelFaqDO faq, List<String> questions) {
        if (questions == null || questions.isEmpty()) {
            return List.of();
        }
        return questions.stream().map(String::strip)
                .filter(question -> !question.equals(faq.getQuestion())).distinct().toList();
    }

    private void saveVariants(TravelFaqDO faq, List<String> questions, long operator) {
        List<String> variants = normalizeVariants(faq, questions);
        if (!variants.isEmpty() && faqDAO.insertVariants(faq.getId(), variants, operator) != variants.size()) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "相似问法保存失败");
        }
    }

    @Override
    @Transactional
    public Response<Void> changeStatus(Long id, int status) {
        long operator = TravelIndexSupport.operatorId();
        TravelIndexSupport.checkStatus(status);
        TravelIndexSupport.requireRows(faqDAO.changeStatus(TravelIndexSupport.requireId(id), status, operator), 1);
        return Response.writeSuccess();
    }

    @Override
    @Transactional
    public Response<Void> reindex(Long id) {
        long operator = TravelIndexSupport.operatorId();
        TravelIndexSupport.requireRows(faqDAO.reindex(TravelIndexSupport.requireId(id), operator), 1);
        return Response.writeSuccess();
    }

    @Override
    @Transactional
    public Response<Void> deleteByIds(List<Long> ids) {
        long operator = TravelIndexSupport.operatorId();
        List<Long> checkedIds = TravelIndexSupport.requireIds(ids);
        TravelIndexSupport.requireRows(faqDAO.deleteByIds(checkedIds, operator), checkedIds.size());
        return Response.writeSuccess();
    }
}
