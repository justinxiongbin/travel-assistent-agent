package com.yq.travel.dao.system;

import java.util.List;

import com.yq.travel.entity.domain.system.NoticeDO;
import com.yq.travel.entity.query.system.NoticeQuery;

public interface NoticeDAO {

    List<NoticeDO> queryList(NoticeQuery noticeQuery);

    int queryCount(NoticeQuery noticeQuery);

    List<NoticeDO> queryForPage(NoticeQuery noticeQuery);
    
    int insert(NoticeDO noticeDO);

    int updateById(NoticeDO noticeDO);
    
    int deleteById(Long id);

    int deleteByCondition(NoticeQuery noticeQuery);
}
