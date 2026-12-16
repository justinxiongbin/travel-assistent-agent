package com.yq.travel.service.system;

import java.util.List;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.entity.query.system.NoticeQuery;
import com.yq.travel.entity.domain.system.NoticeDO;
import com.yq.travel.entity.dto.system.NoticeDTO;

public interface NoticeService {

	NoticeDO queryById(Long id);

	List<NoticeDO> queryList(NoticeQuery noticeQuery);

	PagedResponse<NoticeDO> queryForPage(NoticeQuery noticeQuery);

	Response<?> insert(NoticeDTO noticeDTO);

	Response<?> updateById(NoticeDTO noticeDTO);

	Response<?> deleteById(Long id);

	Response<?> deleteByCondition(NoticeQuery noticeQuery);
}
