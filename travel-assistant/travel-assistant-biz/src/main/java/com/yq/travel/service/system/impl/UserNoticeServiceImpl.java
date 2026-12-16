package com.yq.travel.service.system.impl;

import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.assembler.dovsdto.system.UserNoticeDTODOConverterAssembler;
import com.yq.travel.dao.system.UserNoticeDAO;
import com.yq.travel.entity.domain.system.MyUserNoticePageDO;
import com.yq.travel.entity.dto.system.UserNoticeDTO;
import com.yq.travel.entity.domain.system.UserNoticeDO;
import com.yq.travel.entity.query.system.MyUserNoticePageQuery;
import com.yq.travel.entity.query.system.UserNoticeQuery;
import org.apache.commons.collections4.CollectionUtils;

import com.yq.travel.service.system.UserNoticeService;

@Service
@RequiredArgsConstructor
public class UserNoticeServiceImpl implements UserNoticeService {

    private final UserNoticeDAO userNoticeDAO;

    private final UserNoticeDTODOConverterAssembler userNoticeDTODOConverterAssembler;

    @Override
    public UserNoticeDO queryById(Long id) {
        UserNoticeQuery userNoticeQuery = new UserNoticeQuery();
        userNoticeQuery.setId(id);
        List<UserNoticeDO> userNoticeDOS = queryList(userNoticeQuery);
        if (CollectionUtils.isNotEmpty(userNoticeDOS)) {
            return userNoticeDOS.get(0);
        }
        return null;
    }

    @Override
    public List<UserNoticeDO> queryList(UserNoticeQuery userNoticeQuery) {
        return userNoticeDAO.queryList(userNoticeQuery);
    }

    @Override
    public PagedResponse<UserNoticeDO> queryForPage(UserNoticeQuery userNoticeQuery) {
        int total = userNoticeDAO.queryCount(userNoticeQuery);
        List<UserNoticeDO> doList = userNoticeDAO.queryForPage(userNoticeQuery);
        return PagedResponse.writeSuccess(doList, new Pagination(total, userNoticeQuery));
    }

    @Override
    public PagedResponse<MyUserNoticePageDO> getMyNoticePage(MyUserNoticePageQuery query) {
        int total = userNoticeDAO.getMyNoticePageCount(query);
        List<MyUserNoticePageDO> list = userNoticeDAO.getMyNoticePage(query);
        return PagedResponse.writeSuccess(list, new Pagination(total, query));
    }

    @Override
    public Response<?> insert(UserNoticeDTO userNoticeDTO) {
        UserNoticeDO userNoticeDO = userNoticeDTODOConverterAssembler.dtoToDO(userNoticeDTO);
        if (userNoticeDAO.insert(userNoticeDO) > 0) {
            return Response.writeSuccess("新增成功");
        }
        return Response.writeError("新增失败");
    }

    @Override
    public Response<?> insertBatch(List<UserNoticeDTO> list) {
        if (list == null || list.isEmpty()) {
            return Response.writeSuccess("批量新增成功");
        }
        List<UserNoticeDO> doList = list.stream()
                .map(userNoticeDTODOConverterAssembler::dtoToDO)
                .toList();
        int rows = userNoticeDAO.insertBatch(doList);
        if (rows > 0) {
            return Response.writeSuccess("批量新增成功，共 " + rows + " 条");
        }
        return Response.writeError("批量新增失败");
    }

    @Override
    public Response<?> updateById(UserNoticeDTO userNoticeDTO) {
        UserNoticeDO userNoticeDO = userNoticeDTODOConverterAssembler.dtoToDO(userNoticeDTO);
        if (userNoticeDAO.updateById(userNoticeDO) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Override
    public Response<?> updateByRead(UserNoticeQuery userNoticeQuery) {
        if (userNoticeDAO.updateByRead(userNoticeQuery) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Override
    public Response<?> deleteById(Long id) {
        if (userNoticeDAO.deleteById(id) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }

    @Override
    public Response<?> deleteByCondition(UserNoticeQuery userNoticeQuery) {
        if (userNoticeDAO.deleteByCondition(userNoticeQuery) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }

}