package com.yq.travel.dao.system;

import java.util.List;
import java.util.Set;

import com.yq.travel.entity.domain.system.MenuDO;
import com.yq.travel.entity.query.system.MenuQuery;
import org.apache.ibatis.annotations.Param;

public interface MenuDAO {

    List<MenuDO> queryList(MenuQuery menuQuery);

    int queryCount(MenuQuery menuQuery);

    List<MenuDO> queryForPage(MenuQuery menuQuery);
    
    int insert(MenuDO menuDO);

    int updateById(MenuDO menuDO);

    int updateByCondition(MenuQuery menuQuery);

    List<Long> lockSubtreeIds(@Param("id") Long id);

    int deleteByIds(@Param("menuIds") List<Long> menuIds);

    List<MenuDO> getMenusByRoleCodes(@Param("roleCodes") Set<String> roleCodes);

}
