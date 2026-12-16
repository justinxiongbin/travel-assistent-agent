package com.yq.travel.dao.system;

import java.util.List;

import com.yq.travel.entity.domain.system.LogDO;
import com.yq.travel.entity.domain.system.VisitCountDO;
import com.yq.travel.entity.domain.system.VisitStatsDO;
import com.yq.travel.entity.query.system.LogQuery;
import org.apache.ibatis.annotations.Param;

public interface LogDAO {

    List<LogDO> queryList(LogQuery logQuery);

    int queryCount(LogQuery logQuery);

    List<LogDO> queryForPage(LogQuery logQuery);

    int insert(LogDO logDO);

    int updateById(LogDO logDO);

    int deleteById(Long id);

    /**
     * 统计浏览数(PV)
     *
     * @param startDate 开始日期 yyyy-MM-dd
     * @param endDate   结束日期 yyyy-MM-dd
     */
    List<VisitCountDO> getPvCounts(@Param("startDate") String startDate, @Param("endDate") String endDate);

    /**
     * 统计IP数
     *
     * @param startDate 开始日期 yyyy-MM-dd
     * @param endDate   结束日期 yyyy-MM-dd
     */
    List<VisitCountDO> getIpCounts(@Param("startDate") String startDate, @Param("endDate") String endDate);

    /**
     * 获取浏览量(PV)统计
     */
    VisitStatsDO getPvStats();

    /**
     * 获取访问IP统计
     */
    VisitStatsDO getUvStats();
}
