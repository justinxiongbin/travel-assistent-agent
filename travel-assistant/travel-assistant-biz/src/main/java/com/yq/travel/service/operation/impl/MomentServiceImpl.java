package com.yq.travel.service.operation.impl;

import cn.hutool.core.lang.Assert;
import com.yq.travel.assembler.dovsdto.operation.MomentDTODOConverterAssembler;
import com.yq.travel.dao.operation.MomentDAO;
import com.yq.travel.entity.domain.operation.MomentDO;
import com.yq.travel.entity.dto.operation.MomentDTO;
import com.yq.travel.entity.query.operation.MomentQuery;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.service.operation.MomentService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 与心同行动态 服务实现
 *
 * @author xb
 * @since 2026-04-29
 */
@Service
@RequiredArgsConstructor
public class MomentServiceImpl implements MomentService {

    private final MomentDAO momentDAO;

    private final MomentDTODOConverterAssembler momentDTODOConverterAssembler;

    @Override
    public List<MomentDO> queryList(MomentQuery momentQuery) {
        return momentDAO.queryList(momentQuery);
    }

    @Override
    public PagedResponse<MomentDO> queryForPage(MomentQuery momentQuery) {
        int total = momentDAO.queryCount(momentQuery);
        List<MomentDO> doList = momentDAO.queryForPage(momentQuery);
        return PagedResponse.writeSuccess(doList, new Pagination(total, momentQuery));
    }

    @Override
    public Response<MomentDO> insert(MomentDTO momentDTO) {
        MomentDO momentDO = momentDTODOConverterAssembler.dtoToDO(momentDTO);
        if (momentDAO.insert(momentDO) > 0) {
            return Response.writeSuccess("新增成功");
        }
        return Response.writeError("新增失败");
    }

    @Override
    public Response<MomentDO> updateById(MomentDTO momentDTO) {
        MomentDO momentDO = momentDTODOConverterAssembler.dtoToDO(momentDTO);
        if (momentDAO.updateById(momentDO) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Override
    public Response<MomentDO> deleteById(MomentDTO momentDTO) {
        MomentDO momentDO = momentDTODOConverterAssembler.dtoToDO(momentDTO);
        if (momentDAO.deleteById(momentDO) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }

    @Override
    public Response<MomentDO> publish(Long id, Integer publishStatus) {
        MomentQuery query = new MomentQuery();
        query.setId(id);
        List<MomentDO> moments = momentDAO.queryList(query);
        Assert.isTrue(CollectionUtils.isNotEmpty(moments), "动态不存在");

        MomentDO momentDO = new MomentDO();
        momentDO.setId(id);
        momentDO.setPublishStatus(publishStatus);
        if (publishStatus == 1) {
            momentDO.setPublishTime(LocalDateTime.now());
        }
        if (momentDAO.updateById(momentDO) > 0) {
            String msg = publishStatus == 1 ? "发布成功" : "下架成功";
            return Response.writeSuccess(msg);
        }
        return Response.writeError("操作失败");
    }

    @Override
    public Response<MomentDO> toggleTop(Long id, Integer isTop) {
        MomentQuery query = new MomentQuery();
        query.setId(id);
        List<MomentDO> moments = momentDAO.queryList(query);
        Assert.isTrue(CollectionUtils.isNotEmpty(moments), "动态不存在");

        MomentDO momentDO = new MomentDO();
        momentDO.setId(id);
        momentDO.setIsTop(isTop);
        if (momentDAO.updateById(momentDO) > 0) {
            String msg = isTop == 1 ? "置顶成功" : "取消置顶成功";
            return Response.writeSuccess(msg);
        }
        return Response.writeError("操作失败");
    }

}
