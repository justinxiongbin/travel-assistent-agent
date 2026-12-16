package com.yq.travel.service.system;

import java.util.List;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.entity.domain.system.MyUserNoticePageDO;
import com.yq.travel.entity.query.system.MyUserNoticePageQuery;
import com.yq.travel.entity.query.system.UserNoticeQuery;
import com.yq.travel.entity.domain.system.UserNoticeDO;
import com.yq.travel.entity.dto.system.UserNoticeDTO;

public interface UserNoticeService {

	UserNoticeDO queryById(Long id);

	List<UserNoticeDO> queryList(UserNoticeQuery userNoticeQuery);

	PagedResponse<UserNoticeDO> queryForPage(UserNoticeQuery userNoticeQuery);

	/** 我的通知分页列表 */
	PagedResponse<MyUserNoticePageDO> getMyNoticePage(MyUserNoticePageQuery query);

	Response<?> insert(UserNoticeDTO userNoticeDTO);

	Response<?> insertBatch(List<UserNoticeDTO> list);

	Response<?> updateById(UserNoticeDTO userNoticeDTO);

    Response<?> updateByRead(UserNoticeQuery userNoticeQuery);

    Response<?> deleteById(Long id);

    Response<?> deleteByCondition(UserNoticeQuery userNoticeQuery);
}
