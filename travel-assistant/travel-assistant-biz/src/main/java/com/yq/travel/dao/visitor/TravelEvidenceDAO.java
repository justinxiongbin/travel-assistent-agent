package com.yq.travel.dao.visitor;

import org.apache.ibatis.annotations.Param;

/** 仅返回游客可见且当前有效的资料。向量命中只提供主键和批次，不能直接作为答案。 */
public interface TravelEvidenceDAO {

    record Hit(String title, String content, String locator, String source) {}

    Hit findExactFaq(@Param("question") String question);

    Hit findIndexedFaq(@Param("id") long id, @Param("revision") long revision,
                       @Param("variantId") long variantId);

    Hit findChunk(@Param("city") String city, @Param("chunkId") long chunkId,
                  @Param("documentId") long documentId, @Param("revision") long revision);
}
