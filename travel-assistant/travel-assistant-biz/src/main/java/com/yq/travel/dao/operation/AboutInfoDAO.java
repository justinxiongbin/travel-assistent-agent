package com.yq.travel.dao.operation;

import com.yq.travel.entity.domain.operation.AboutInfoDO;
import com.yq.travel.entity.query.operation.AboutInfoQuery;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 关于我们 DAO
 */
public interface AboutInfoDAO {

    List<AboutInfoDO> queryList(AboutInfoQuery query);

    int insert(AboutInfoDO entityDO);

    int updateById(AboutInfoDO entityDO);

}
