package com.yq.travel.service.system.impl;

import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.assembler.dovsdto.system.NoticeDTODOConverterAssembler;
import com.yq.travel.dao.system.NoticeDAO;
import com.yq.travel.entity.dto.system.NoticeDTO;
import com.yq.travel.entity.domain.system.NoticeDO;
import com.yq.travel.entity.query.system.NoticeQuery;
import org.apache.commons.collections4.CollectionUtils;

import com.yq.travel.service.system.NoticeService;

@Service
@RequiredArgsConstructor
public class NoticeServiceImpl implements NoticeService {

    private final NoticeDAO noticeDAO;

    private final NoticeDTODOConverterAssembler noticeDTODOConverterAssembler;

    @Override
    public NoticeDO queryById(Long id) {
        NoticeQuery noticeQuery = new NoticeQuery();
        noticeQuery.setId(id);
        List<NoticeDO> noticeDOS = queryList(noticeQuery);
        if (CollectionUtils.isNotEmpty(noticeDOS)) {
            return noticeDOS.get(0);
        }
        return null;
    }

    @Override
    public List<NoticeDO> queryList(NoticeQuery noticeQuery) {
        return noticeDAO.queryList(noticeQuery);
    }

    @Override
    public PagedResponse<NoticeDO> queryForPage(NoticeQuery noticeQuery) {
        int total = noticeDAO.queryCount(noticeQuery);
        List<NoticeDO> doList = noticeDAO.queryForPage(noticeQuery);
        return PagedResponse.writeSuccess(doList, new Pagination(total, noticeQuery));
    }

    @Override
    public Response<?> insert(NoticeDTO noticeDTO) {
        NoticeDO noticeDO = noticeDTODOConverterAssembler.dtoToDO(noticeDTO);
        if (noticeDAO.insert(noticeDO) > 0) {
            return Response.writeSuccess("新增成功");
        }
        return Response.writeError("新增失败");
    }

    @Override
    public Response<?> updateById(NoticeDTO noticeDTO) {
        NoticeDO noticeDO = noticeDTODOConverterAssembler.dtoToDO(noticeDTO);
        if (noticeDAO.updateById(noticeDO) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Override
    public Response<?> deleteById(Long id) {
        if (noticeDAO.deleteById(id) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }

    @Override
    public Response<?> deleteByCondition(NoticeQuery noticeQuery) {
        if (noticeDAO.deleteByCondition(noticeQuery) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }
}