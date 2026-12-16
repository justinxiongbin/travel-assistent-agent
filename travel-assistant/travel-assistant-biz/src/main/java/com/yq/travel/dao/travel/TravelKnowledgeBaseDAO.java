package com.yq.travel.dao.travel;

import java.util.List;

import com.yq.travel.entity.domain.travel.TravelKnowledgeBaseDO;
import com.yq.travel.entity.query.travel.TravelKnowledgeBaseQuery;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface TravelKnowledgeBaseDAO {

    List<TravelKnowledgeBaseDO> queryList(TravelKnowledgeBaseQuery travelKnowledgeBaseQuery);

    int queryCount(TravelKnowledgeBaseQuery travelKnowledgeBaseQuery);

    List<TravelKnowledgeBaseDO> queryForPage(TravelKnowledgeBaseQuery travelKnowledgeBaseQuery);

    TravelKnowledgeBaseDO queryById(@Param("id") Long id);

    int insert(TravelKnowledgeBaseDO travelKnowledgeBaseDO);

    int updateById(TravelKnowledgeBaseDO travelKnowledgeBaseDO);

    int deleteByIds(TravelKnowledgeBaseQuery travelKnowledgeBaseQuery);

}
