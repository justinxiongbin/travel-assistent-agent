package com.yq.travel.service.system;

import java.util.List;

import com.yq.travel.entity.vo.system.DeptVO;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.entity.query.system.DeptQuery;
import com.yq.travel.entity.domain.system.DeptDO;
import com.yq.travel.entity.dto.system.DeptDTO;
import com.yq.travel.framework.biz.model.Option;
import jakarta.validation.Valid;

public interface DeptService {

	DeptDO queryById(Long id);

	List<DeptDO> queryList(DeptQuery deptQuery);

	PagedResponse<DeptDO> queryForPage(DeptQuery deptQuery);

	Response<?> insert(DeptDTO deptDTO);

	Response<?> updateById(DeptDTO deptDTO);

	Response<?> deleteById(DeptDTO deptDTO);

	List<DeptVO> getDeptList(DeptQuery deptQuery);

	List<Option<Long>> listDeptOptions();

	/**
	 * 按条件查询部门树形下拉（支持按机构过滤，用于租户数据隔离）
	 */
	List<Option<Long>> listDeptOptions(DeptQuery deptQuery);

	Long saveDept(@Valid DeptDTO formData);

	Long updateDept(@Valid DeptDTO deptDTO);

	boolean deleteByIds(String ids, Long updateBy);
}
