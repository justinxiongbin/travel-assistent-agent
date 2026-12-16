package com.yq.travel.backend.service.travel.impl;

import com.yq.travel.backend.service.travel.TravelDemandType;
import com.yq.travel.entity.domain.travel.TravelKnowledgeBaseDO;
import com.yq.travel.framework.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 在资料写入事务里锁住父项，避免并发新增子项及删除/改挂父项留下失效引用。 */
@Component
@RequiredArgsConstructor
class TravelCatalogGuard {
    private final JdbcTemplate db;

    private record Library(long districtId, String name) {}

    void library(Long id, TravelKnowledgeBaseDO item) {
        Library current = id == null ? null : lockLibrary(id);
        Long district = item.getDistrictId();
        if (district == null) {
            if (current == null || item.getProvinceId() != null) {
                throw new BusinessException("请选择城市，不能只保存省份");
            }
            district = current.districtId();
        }
        String name = item.getName() == null && current != null ? current.name() : item.getName();
        if (!TravelDemandType.supports(name)) {
            throw new BusinessException("请选择六种旅游需求类型之一");
        }
        // 同城建库先锁定同一个行政区划，再用当前读判重；停用的库仍占用其类型。
        var parents = db.queryForList("""
                select p.id from sys_district c join sys_district p on p.id=c.parent_id
                where c.id=? and c.level=2 and p.level=1 for update
                """, Long.class, district);
        if (parents.isEmpty()) throw new BusinessException("请选择有有效上级省份的市级行政区划");
        if (item.getProvinceId() != null && !parents.get(0).equals(item.getProvinceId())) {
            throw new BusinessException("所选城市不属于该省份，请重新选择");
        }
        if (current != null && (district != current.districtId() || !name.equals(current.name()))) {
            ensureEmpty(id);
        }
        if (exists("""
                select id from travel_knowledge_base
                where district_id=? and name=? and is_delete=0 and id<>? limit 1 for update
                """, district, name, id == null ? 0L : id)) {
            throw new BusinessException("该城市已建有此类型的知识库，请使用已有知识库");
        }
    }

    void libraryUnused(long id) {
        lockLibrary(id);
        ensureEmpty(id);
    }

    private Library lockLibrary(long id) {
        var rows = db.query("select district_id, name from travel_knowledge_base where id=? and is_delete=0 for update",
                (rs, row) -> new Library(rs.getLong("district_id"), rs.getString("name")), id);
        if (rows.isEmpty()) {
            throw new BusinessException("知识库不存在或已删除");
        }
        return rows.get(0);
    }

    private void ensureEmpty(long id) {
        if (exists("select id from travel_document where knowledge_base_id=? and is_delete=0 limit 1 for update", id)) {
            throw new BusinessException("知识库仍有关联攻略，不能删除或更改城市、类型，请先调整文档归属");
        }
    }

    private boolean exists(String sql, Object... args) {
        return !db.queryForList(sql, Long.class, args).isEmpty();
    }
}
