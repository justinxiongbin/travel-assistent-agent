package com.yq.travel.dao.travel;

import com.yq.travel.entity.domain.system.MenuDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/** 只负责串行化与历史关联校验。菜单写入必须走系统菜单服务。 */
@Mapper
public interface TravelMenuGuardDAO {
    /** 锁定用于校验的菜单快照，防止检查旧页面后其子树被并发改写。 */
    @Select("SELECT * FROM sys_menu ORDER BY id FOR UPDATE")
    List<MenuDO> lockMenus();

    @Select("SELECT role_id FROM sys_role_menu WHERE menu_id = #{menuId} FOR UPDATE")
    List<Long> lockRoleIds(@Param("menuId") long menuId);

    @Select("SELECT COUNT(*) FROM sys_role_menu WHERE menu_id = #{menuId}")
    int roleLinkCount(@Param("menuId") long menuId);
}
