package com.yq.travel.dao.travel;

import com.yq.travel.entity.domain.travel.TravelFaqDO;
import com.yq.travel.entity.domain.travel.TravelFaqVariantDO;
import com.yq.travel.entity.query.travel.TravelIndexQuery;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface TravelFaqDAO {

    List<TravelFaqDO> queryForPage(TravelIndexQuery query);

    int queryCount(TravelIndexQuery query);

    TravelFaqDO queryById(@Param("id") Long id);

    TravelFaqDO lockById(@Param("id") Long id);

    int updateAnswer(TravelFaqDO faq);

    int insert(TravelFaqDO faq);

    List<TravelFaqVariantDO> queryVariants(@Param("ids") List<Long> ids);

    int insertVariants(@Param("id") Long id, @Param("variants") List<String> variants, @Param("operator") long operator);

    int deleteVariants(@Param("id") Long id);

    int updateById(TravelFaqDO faq);

    int changeStatus(@Param("id") Long id, @Param("status") int status, @Param("operator") long operator);

    int reindex(@Param("id") Long id, @Param("operator") long operator);

    int deleteByIds(@Param("ids") List<Long> ids, @Param("operator") long operator);
}
