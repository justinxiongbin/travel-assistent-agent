package com.yq.travel.dao.travel;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/** 启停与常规编辑分开，禁止将请求中的表名或审计字段传入 SQL。 */
@Mapper
public interface TravelCatalogStatusDAO {
    @Update("UPDATE travel_knowledge_base SET status=#{status}, update_by=#{actorId} WHERE id=#{id} AND is_delete=0")
    int knowledgeBase(@Param("id") long id, @Param("status") int status, @Param("actorId") long actorId);

    @Update("UPDATE travel_sensitive_word SET status=#{status}, update_by=#{actorId} WHERE id=#{id} AND is_delete=0")
    int sensitiveWord(@Param("id") long id, @Param("status") int status, @Param("actorId") long actorId);
}
