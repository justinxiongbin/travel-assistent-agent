package com.yq.travel.dao.system;

import java.util.List;

import com.yq.travel.entity.domain.system.MyUserNoticePageDO;
import com.yq.travel.entity.domain.system.UserNoticeDO;
import com.yq.travel.entity.query.system.MyUserNoticePageQuery;
import com.yq.travel.entity.query.system.UserNoticeQuery;

public interface UserNoticeDAO {

    List<UserNoticeDO> queryList(UserNoticeQuery userNoticeQuery);

    int queryCount(UserNoticeQuery userNoticeQuery);

    List<UserNoticeDO> queryForPage(UserNoticeQuery userNoticeQuery);

    /** 我的通知分页列表 */
    List<MyUserNoticePageDO> getMyNoticePage(MyUserNoticePageQuery query);

    /** 我的通知分页总数 */
    int getMyNoticePageCount(MyUserNoticePageQuery query);
    
    int insert(UserNoticeDO userNoticeDO);

    int insertBatch(List<UserNoticeDO> list);

    int updateById(UserNoticeDO userNoticeDO);

    int updateByRead(UserNoticeQuery userNoticeQuery);

    int deleteById(Long id);

    int deleteByCondition(UserNoticeQuery userNoticeQuery);
	
}
