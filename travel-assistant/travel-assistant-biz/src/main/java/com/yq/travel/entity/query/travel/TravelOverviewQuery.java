package com.yq.travel.entity.query.travel;

import com.yq.travel.framework.arch.contract.BaseQuery;
import com.yq.travel.framework.exception.BusinessException;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.ZoneId;

/** 内部查询对象，不从请求绑定排序、归属、删除标记等公共字段。 */
@Getter
@Setter
public class TravelOverviewQuery extends BaseQuery {
    private Integer status;
    private boolean faqMissOnly;
    private boolean failureOnly;
    private boolean pendingOnly;
    private String tripStatus;
    // 同一次查询的统计与分页共用同一个业务日，避免跨过午夜后结果不一致。
    private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));

    public TravelOverviewQuery(int curPage, int pageSize, Long id) {
        if (curPage < 1 || pageSize < 1 || pageSize > 100 || (long) (curPage - 1) * pageSize > Integer.MAX_VALUE) {
            throw new BusinessException("页码或每页条数不正确");
        }
        if (id != null && id <= 0) {
            throw new BusinessException("编号必须为正整数");
        }
        setCurPage(curPage);
        setPageSize(pageSize);
        setId(id);
    }
}
