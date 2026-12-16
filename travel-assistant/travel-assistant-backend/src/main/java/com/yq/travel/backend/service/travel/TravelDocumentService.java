package com.yq.travel.backend.service.travel;

import com.yq.travel.entity.dto.travel.TravelDocumentMoveDTO;
import com.yq.travel.entity.query.travel.TravelIndexQuery;
import com.yq.travel.entity.vo.travel.TravelDocumentChunkVO;
import com.yq.travel.entity.vo.travel.TravelDocumentVO;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface TravelDocumentService {

    record Original(String fileName, byte[] bytes) {}

    Original download(Long id);

    PagedResponse<TravelDocumentVO> queryForPage(TravelIndexQuery query);

    TravelDocumentVO queryById(Long id);

    Response<Long> upload(Long knowledgeBaseId, String source, MultipartFile file);

    PagedResponse<TravelDocumentChunkVO> queryChunks(Long id, TravelIndexQuery page);

    Response<Void> changeKnowledgeBase(Long id, TravelDocumentMoveDTO form);

    Response<Void> changeStatus(Long id, int status);

    Response<Void> reindex(Long id);

    Response<Void> deleteByIds(List<Long> ids);
}
