package com.yq.travel.dao.travel;

import com.yq.travel.entity.domain.travel.TravelDocumentDO;
import com.yq.travel.entity.domain.travel.TravelDocumentChunkDO;
import com.yq.travel.entity.domain.travel.TravelKnowledgeBaseDO;
import com.yq.travel.entity.query.travel.TravelIndexQuery;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface TravelDocumentDAO {

    List<TravelDocumentDO> queryForPage(TravelIndexQuery query);

    int queryCount(TravelIndexQuery query);

    TravelDocumentDO queryById(@Param("id") Long id);

    int insert(TravelDocumentDO document);

    Long lockActiveKnowledgeBase(@Param("id") Long id);

    TravelKnowledgeBaseDO lockKnowledgeBase(@Param("id") long id);

    TravelDocumentDO lockDocument(@Param("id") long id);

    Long lockFileByName(@Param("knowledgeBaseId") long knowledgeBaseId, @Param("fileName") String fileName);

    int changeKnowledgeBase(@Param("id") long id, @Param("originalId") long originalId,
                            @Param("targetId") long targetId, @Param("operator") long operator);

    int countChunks(@Param("id") Long id);

    List<TravelDocumentChunkDO> queryChunks(@Param("id") Long id, @Param("page") TravelIndexQuery page);

    int changeStatus(@Param("id") Long id, @Param("status") int status, @Param("operator") long operator);

    int reindex(@Param("id") Long id, @Param("operator") long operator);

    int deleteByIds(@Param("ids") List<Long> ids, @Param("operator") long operator);
}
