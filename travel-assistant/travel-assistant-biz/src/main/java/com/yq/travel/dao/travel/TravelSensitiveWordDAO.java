package com.yq.travel.dao.travel;

import java.util.List;

import com.yq.travel.entity.domain.travel.TravelSensitiveWordDO;
import com.yq.travel.entity.query.travel.TravelSensitiveWordQuery;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface TravelSensitiveWordDAO {

    List<TravelSensitiveWordDO> queryList(TravelSensitiveWordQuery travelSensitiveWordQuery);

    int queryCount(TravelSensitiveWordQuery travelSensitiveWordQuery);

    List<TravelSensitiveWordDO> queryForPage(TravelSensitiveWordQuery travelSensitiveWordQuery);

    TravelSensitiveWordDO queryById(@Param("id") Long id);

    int insert(TravelSensitiveWordDO travelSensitiveWordDO);

    int updateById(TravelSensitiveWordDO travelSensitiveWordDO);

    int deleteByIds(TravelSensitiveWordQuery travelSensitiveWordQuery);

}
