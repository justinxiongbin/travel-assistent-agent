package com.yq.travel.service.system.impl;

import java.util.List;
import java.util.Objects;

import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.yq.travel.assembler.dovsdto.system.DistrictDTODOConverterAssembler;
import com.yq.travel.dao.system.DistrictDAO;
import com.yq.travel.entity.domain.system.DistrictDO;
import com.yq.travel.entity.dto.system.DistrictDTO;
import com.yq.travel.entity.query.system.DistrictQuery;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.exception.BusinessException;
import com.yq.travel.service.system.DistrictService;

import lombok.RequiredArgsConstructor;

/**
 * 行政区域表 Service 实现
 */
@Service
@RequiredArgsConstructor
public class DistrictServiceImpl implements DistrictService {

    private final DistrictDAO districtDAO;
    private final DistrictDTODOConverterAssembler districtDTODOConverterAssembler;

    @Override
    public DistrictDO queryById(Long id) {
        DistrictQuery query = new DistrictQuery();
        query.setId(id);
        List<DistrictDO> list = queryList(query);
        if (CollectionUtils.isNotEmpty(list)) {
            return list.get(0);
        }
        return null;
    }

    @Override
    public List<DistrictDO> queryList(DistrictQuery query) {
        return districtDAO.queryList(query);
    }

    @Override
    public PagedResponse<DistrictDO> queryForPage(DistrictQuery query) {
        int total = districtDAO.queryCount(query);
        List<DistrictDO> doList = districtDAO.queryForPage(query);
        return PagedResponse.writeSuccess(doList, new Pagination(total, query));
    }

    @Override
    public Response<Long> insert(DistrictDTO dto) {
        DistrictDO districtDO = districtDTODOConverterAssembler.dtoToDO(dto);
        if (districtDAO.insert(districtDO) > 0) {
            return Response.writeSuccess("新增成功", districtDO.getId());
        }
        return Response.writeError("新增失败");
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Response<Long> updateById(DistrictDTO dto) {
        DistrictDO districtDO = districtDTODOConverterAssembler.dtoToDO(dto);
        if (dto.getParentId() != null || dto.getLevel() != null) {
            var ids = List.of(dto.getId());
            var current = lockDistricts(ids).get(0);
            if ((dto.getParentId() != null && !dto.getParentId().equals(current.getParentId()))
                    || (dto.getLevel() != null && !dto.getLevel().equals(current.getLevel()))) {
                requireUnreferenced(ids);
            }
        }
        if (districtDAO.updateById(districtDO) > 0) {
            return Response.writeSuccess("修改成功", districtDO.getId());
        }
        return Response.writeError("修改失败");
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Response deleteByIds(List<Long> ids) {
        if (CollectionUtils.isEmpty(ids) || ids.stream().anyMatch(Objects::isNull)) {
            throw new BusinessException("请选择有效的行政区划");
        }
        var unique = ids.stream().distinct().toList();
        lockDistricts(unique);
        requireUnreferenced(unique);
        if (districtDAO.deleteByIds(unique) != unique.size()) {
            throw new BusinessException("部分行政区划删除失败，请刷新后重试");
        }
        return Response.writeSuccess("删除成功");
    }

    // 与知识库写入共用省、市区划行锁，避免检查后并发挂入新知识库。
    private List<DistrictDO> lockDistricts(List<Long> ids) {
        var rows = districtDAO.lockByIds(ids);
        if (rows.size() != ids.size()) throw new BusinessException("行政区划不存在，请刷新后重试");
        return rows;
    }

    private void requireUnreferenced(List<Long> ids) {
        if (districtDAO.referencedByKnowledgeBase(ids)) {
            throw new BusinessException("该区划或下属城市仍有关联知识库，不能删除或更改层级、归属");
        }
    }

}
