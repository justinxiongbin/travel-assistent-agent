package com.yq.travel.service.system;

import java.util.List;
import java.util.Set;

import com.yq.travel.entity.vo.system.MenuVO;
import com.yq.travel.entity.vo.system.RouteVO;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.entity.query.system.MenuQuery;
import com.yq.travel.entity.domain.system.MenuDO;
import com.yq.travel.entity.dto.system.MenuDTO;
import com.yq.travel.framework.biz.model.Option;

public interface MenuService {

	MenuDO queryById(Long id);

	List<MenuDO> queryList(MenuQuery menuQuery);

	PagedResponse<MenuDO> queryForPage(MenuQuery menuQuery);

	Response<?> insert(MenuDTO menuDTO);

	Response<?> updateById(MenuDTO menuDTO);

	Response<?> deleteById(Long id);

    List<MenuVO> listMenus(MenuQuery menuQuery);

	List<Option<Long>> listMenuOptions(boolean onlyParent);

	List<RouteVO> listCurrentUserRoutes(Set<String> roleCodes, boolean isRoot);

	MenuVO getMenuForm(Long id);

	boolean saveMenu(MenuDTO menuForm);

	boolean updateMenuVisible(Long menuId, Integer visible,Long userId);
}
