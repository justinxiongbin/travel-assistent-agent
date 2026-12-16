package com.yq.travel.backend.service.travel.impl;

import com.yq.travel.backend.service.travel.TravelDemandType;
import com.yq.travel.backend.service.travel.TravelDocumentService;
import com.yq.travel.dao.travel.TravelDocumentDAO;
import com.yq.travel.entity.domain.travel.TravelDocumentDO;
import com.yq.travel.entity.dto.travel.TravelDocumentMoveDTO;
import com.yq.travel.entity.vo.travel.TravelDocumentChunkVO;
import com.yq.travel.entity.query.travel.TravelIndexQuery;
import com.yq.travel.entity.vo.travel.TravelDocumentVO;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.framework.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TravelDocumentServiceImpl implements TravelDocumentService {

    private final TravelDocumentDAO documentDAO;

    private final TravelDocumentStorage storage;

    @Override
    public Original download(Long id) {
        TravelDocumentDO document = requireDocument(id);
        return new Original(document.getFileName(), storage.read(document.getObjectKey()));
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<TravelDocumentVO> queryForPage(TravelIndexQuery query) {
        TravelIndexSupport.checkPage(query, 5);
        int total = documentDAO.queryCount(query);
        List<TravelDocumentVO> items = total == 0 ? List.of()
                : documentDAO.queryForPage(query).stream().map(TravelDocumentVO::from).toList();
        return PagedResponse.writeSuccess(items, new Pagination(total, query));
    }

    @Override
    @Transactional(readOnly = true)
    public TravelDocumentVO queryById(Long id) {
        return TravelDocumentVO.from(requireDocument(id));
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<TravelDocumentChunkVO> queryChunks(Long id, TravelIndexQuery page) {
        TravelIndexSupport.checkPage(page, 5);
        requireDocument(id);
        int count = documentDAO.countChunks(id);
        List<TravelDocumentChunkVO> chunks = count == 0 ? List.of()
                : documentDAO.queryChunks(id, page).stream().map(TravelDocumentChunkVO::from).toList();
        return PagedResponse.writeSuccess(chunks, new Pagination(count, page));
    }

    private TravelDocumentDO requireDocument(Long id) {
        TravelDocumentDO document = documentDAO.queryById(TravelIndexSupport.requireId(id));
        if (document == null) {
            throw new BusinessException(ResultCode.USER_ERROR, "攻略文档不存在或已删除");
        }
        return document;
    }

    @Override
    @Transactional
    public Response<Long> upload(Long knowledgeBaseId, String source, MultipartFile file) {
        long operator = TravelIndexSupport.operatorId();
        TravelIndexSupport.requireId(knowledgeBaseId);
        if (source != null && source.length() > 512) {
            throw TravelIndexSupport.invalid("文档出处不能超过 512 个字符");
        }
        // 不在外部上传期间持有知识库行锁；登记前锁定并检查归属，回滚时清理刚上传的文件。
        TravelDocumentDO document = storage.upload(file);
        var library = documentDAO.lockKnowledgeBase(knowledgeBaseId);
        if (library == null || !Integer.valueOf(0).equals(library.getStatus())) {
            throw TravelIndexSupport.invalid("请选择有效且已启用的知识库");
        }
        if (!TravelDemandType.supports(library.getName())) {
            throw TravelIndexSupport.invalid("请将文档上传到六种旅游需求类型之一");
        }
        requireUnusedFileName(knowledgeBaseId, document.getFileName());
        document.setKnowledgeBaseId(knowledgeBaseId);
        document.setSource(source == null || source.isBlank() ? null : source.strip());
        document.setCreateBy(operator);
        document.setUpdateBy(operator);
        if (documentDAO.insert(document) != 1 || document.getId() == null) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "攻略文档登记失败");
        }
        return Response.writeSuccess(document.getId());
    }

    @Override
    @Transactional
    public Response<Void> changeKnowledgeBase(Long id, TravelDocumentMoveDTO form) {
        long operator = TravelIndexSupport.operatorId();
        TravelIndexSupport.requireId(id);
        long originalId = TravelIndexSupport.requireId(form.originalKnowledgeBaseId());
        long targetId = TravelIndexSupport.requireId(form.knowledgeBaseId());
        if (originalId == targetId) {
            throw TravelIndexSupport.invalid("请选择不同的目标知识库");
        }
        // 与知识库删除一致，先按 ID 升序锁库，再锁文档，防止相向移动时交叉等锁。
        var first = documentDAO.lockKnowledgeBase(Math.min(originalId, targetId));
        var second = documentDAO.lockKnowledgeBase(Math.max(originalId, targetId));
        var original = originalId < targetId ? first : second;
        var target = originalId < targetId ? second : first;
        if (original == null) {
            throw TravelIndexSupport.invalid("原知识库不存在或已删除，请刷新后重试");
        }
        if (target == null || !Integer.valueOf(0).equals(target.getStatus())) {
            throw TravelIndexSupport.invalid("请选择有效且已启用的目标知识库");
        }
        if (original.getDistrictId() == null || !original.getDistrictId().equals(target.getDistrictId())) {
            throw TravelIndexSupport.invalid("只能调整到同一城市的知识库");
        }
        if (!TravelDemandType.supports(target.getName())) {
            throw TravelIndexSupport.invalid("请选择属于固定需求类型的目标知识库");
        }
        var document = documentDAO.lockDocument(id);
        if (document == null) {
            throw TravelIndexSupport.invalid("攻略文档不存在或已删除");
        }
        if (!form.originalKnowledgeBaseId().equals(document.getKnowledgeBaseId())) {
            throw TravelIndexSupport.invalid("攻略归属已变更，请刷新后重试");
        }
        if (document.getIndexState() != 4 && document.getIndexState() != 5) {
            throw TravelIndexSupport.invalid("攻略正在等待或处理索引，请处理结束后再调整归属");
        }
        requireUnusedFileName(targetId, document.getFileName());
        // 归属和批次原子切换；旧片段即刻失效，异步任务从原件重建，事务内不调用外部服务。
        TravelIndexSupport.requireRows(documentDAO.changeKnowledgeBase(id, originalId, targetId, operator), 1);
        return Response.writeSuccess();
    }

    private void requireUnusedFileName(long knowledgeBaseId, String fileName) {
        // 上传和移动都持有目标库行锁，使用当前读防止并发同名文件通过检查。
        if (documentDAO.lockFileByName(knowledgeBaseId, fileName) != null) {
            throw TravelIndexSupport.invalid("该知识库已有同名文档，请核对文件名");
        }
    }

    @Override
    @Transactional
    public Response<Void> changeStatus(Long id, int status) {
        long operator = TravelIndexSupport.operatorId();
        TravelIndexSupport.checkStatus(status);
        TravelIndexSupport.requireRows(documentDAO.changeStatus(TravelIndexSupport.requireId(id), status, operator), 1);
        return Response.writeSuccess();
    }

    @Override
    @Transactional
    public Response<Void> reindex(Long id) {
        long operator = TravelIndexSupport.operatorId();
        TravelIndexSupport.requireRows(documentDAO.reindex(TravelIndexSupport.requireId(id), operator), 1);
        return Response.writeSuccess();
    }

    @Override
    @Transactional
    public Response<Void> deleteByIds(List<Long> ids) {
        long operator = TravelIndexSupport.operatorId();
        List<Long> checkedIds = TravelIndexSupport.requireIds(ids);
        TravelIndexSupport.requireRows(documentDAO.deleteByIds(checkedIds, operator), checkedIds.size());
        return Response.writeSuccess();
    }
}
