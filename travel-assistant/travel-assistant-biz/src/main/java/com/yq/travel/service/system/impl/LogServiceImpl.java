package com.yq.travel.service.system.impl;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.yq.travel.entity.domain.system.VisitCountDO;
import com.yq.travel.entity.domain.system.VisitStatsDO;
import com.yq.travel.entity.vo.system.VisitStatsVO;
import com.yq.travel.entity.vo.system.VisitTrendVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.assembler.dovsdto.system.LogDTODOConverterAssembler;
import com.yq.travel.dao.system.LogDAO;
import com.yq.travel.entity.dto.system.LogDTO;
import com.yq.travel.entity.domain.system.LogDO;
import com.yq.travel.entity.query.system.LogQuery;
import org.apache.commons.collections4.CollectionUtils;

import com.yq.travel.service.system.LogService;

@Service
@RequiredArgsConstructor
public class LogServiceImpl implements LogService {

    private final LogDAO logDAO;

    private final LogDTODOConverterAssembler logDTODOConverterAssembler;

    /**
     * 获取访问趋势
     *
     * @param startDate 开始时间
     * @param endDate   结束时间
     * @return
     */
    @Override
    public VisitTrendVO getVisitTrend(LocalDate startDate, LocalDate endDate) {
        VisitTrendVO visitTrend = new VisitTrendVO();
        List<String> dates = new ArrayList<>();

        // 获取日期范围内的日期
        while (!startDate.isAfter(endDate)) {
            dates.add(startDate.toString());
            startDate = startDate.plusDays(1);
        }
        visitTrend.setDates(dates);

        // 获取访问量和访问 IP 数的统计数据
        List<VisitCountDO> pvCounts = logDAO.getPvCounts(dates.get(0) + " 00:00:00", dates.get(dates.size() - 1) + " 23:59:59");
        List<VisitCountDO> ipCounts = logDAO.getIpCounts(dates.get(0) + " 00:00:00", dates.get(dates.size() - 1) + " 23:59:59");

        // 将统计数据转换为 Map
        Map<String, Integer> pvMap = pvCounts.stream().collect(Collectors.toMap(VisitCountDO::getDate, VisitCountDO::getCount));
        Map<String, Integer> ipMap = ipCounts.stream().collect(Collectors.toMap(VisitCountDO::getDate, VisitCountDO::getCount));

        // 匹配日期和访问量/访问 IP 数
        List<Integer> pvList = new ArrayList<>();
        List<Integer> ipList = new ArrayList<>();

        for (String date : dates) {
            pvList.add(pvMap.getOrDefault(date, 0));
            ipList.add(ipMap.getOrDefault(date, 0));
        }

        visitTrend.setPvList(pvList);
        visitTrend.setIpList(ipList);

        return visitTrend;
    }

    /**
     * 访问量统计
     */
    @Override
    public VisitStatsVO getVisitStats() {
        VisitStatsVO result = new VisitStatsVO();

        // 访客数统计(UV)
        VisitStatsDO uvStats = logDAO.getUvStats();
        if (uvStats != null) {
            result.setTodayUvCount(uvStats.getTodayCount());
            result.setTotalUvCount(uvStats.getTotalCount());
            result.setUvGrowthRate(uvStats.getGrowthRate());
        }

        // 浏览量统计(PV)
        VisitStatsDO pvStats = logDAO.getPvStats();
        if (pvStats != null) {
            result.setTodayPvCount(pvStats.getTodayCount());
            result.setTotalPvCount(pvStats.getTotalCount());
            result.setPvGrowthRate(pvStats.getGrowthRate());
        }

        return result;
    }

    @Override
    public LogDO queryById(Long id) {
        LogQuery logQuery = new LogQuery();
        logQuery.setId(id);
        List<LogDO> logDOS = queryList(logQuery);
        if (CollectionUtils.isNotEmpty(logDOS)) {
            return logDOS.get(0);
        }
        return null;
    }

    @Override
    public List<LogDO> queryList(LogQuery logQuery) {
        return logDAO.queryList(logQuery);
    }

    @Override
    public PagedResponse<LogDO> queryForPage(LogQuery logQuery) {
        int total = logDAO.queryCount(logQuery);
        List<LogDO> doList = logDAO.queryForPage(logQuery);
        return PagedResponse.writeSuccess(doList, new Pagination(total, logQuery));
    }

    @Override
    public Response<?> insert(LogDTO logDTO) {
        LogDO logDO = logDTODOConverterAssembler.dtoToDO(logDTO);
        if (logDAO.insert(logDO) > 0) {
            return Response.writeSuccess("新增成功");
        }
        return Response.writeError("新增失败");
    }

    @Override
    public Response<?> updateById(LogDTO logDTO) {
        LogDO logDO = logDTODOConverterAssembler.dtoToDO(logDTO);
        if (logDAO.updateById(logDO) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Override
    public Response<?> deleteById(Long id) {
        if (logDAO.deleteById(id) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }

}