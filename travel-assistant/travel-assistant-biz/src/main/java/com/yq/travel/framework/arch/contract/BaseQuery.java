package com.yq.travel.framework.arch.contract;

import io.swagger.v3.oas.annotations.media.Schema;
import org.apache.commons.lang3.StringUtils;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public abstract class BaseQuery implements Serializable {

    private static final long serialVersionUID = 4991537697741552559L;
    private Long id;

    @Schema(description="关键字(菜单名称)")
    private String keywords;

    private Long createBy;
    private LocalDateTime createAt;
    private Long updateBy;
    private LocalDateTime updateAt;

    private LocalDate startDate;
    private LocalDate endDate;

    private LocalDateTime startTime;
    private LocalDateTime endTime;

    private Integer curPage;
    private Integer pageSize;

    private Integer startRow;
    private Integer endRow;

    private Integer isDelete;

    private Collection<Long> idList;

    private List<String> orderByFieldList = new ArrayList<>();
    private List<OrderByEntry> orderByFields;
    private boolean toIgnoreIdSorting = true;

    public String getKeywords() {
        return keywords;
    }

    public void setKeywords(String keywords) {
        this.keywords = keywords;
    }

    public Integer getIsDelete() {
        return isDelete;
    }

    public void setIsDelete(Integer isDelete) {
        this.isDelete = isDelete;
    }

    public Integer getCurPage() {
        return curPage;
    }

    public void setCurPage(Integer curPage) {
        this.curPage = curPage;
    }

    public Integer getPageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }

    public final Long getId() {
        return id;
    }

    public final void setId(Long id) {
        this.id = id;
    }

    public Long getCreateBy() {
        return createBy;
    }

    public void setCreateBy(Long createBy) {
        this.createBy = createBy;
    }

    public Long getUpdateBy() {
        return updateBy;
    }

    public void setUpdateBy(Long updateBy) {
        this.updateBy = updateBy;
    }

    public LocalDateTime getCreateAt() {
        return createAt;
    }

    public void setCreateAt(LocalDateTime createAt) {
        this.createAt = createAt;
    }

    public LocalDateTime getUpdateAt() {
        return updateAt;
    }

    public void setUpdateAt(LocalDateTime updateAt) {
        this.updateAt = updateAt;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public LocalDateTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalDateTime startTime) {
        this.startTime = startTime;
    }

    public LocalDateTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalDateTime endTime) {
        this.endTime = endTime;
    }

    public boolean isToIgnoreIdSorting() {
        return toIgnoreIdSorting;
    }

    public void setToIgnoreIdSorting(boolean toIgnoreIdSorting) {
        this.toIgnoreIdSorting = toIgnoreIdSorting;
    }

    public Integer getStartRow() {
        return (this.curPage - 1) * this.pageSize;
    }

    public void setStartRow(Integer startRow) {
        this.startRow = startRow;
    }

    public Integer getEndRow() {
        return endRow;
    }

    public void setEndRow(Integer endRow) {
        this.endRow = endRow;
    }

    public Collection<Long> getIdList() {
        return idList;
    }

    public void setIdList(Collection<Long> idList) {
        this.idList = idList;
    }

    public String getOrderByFields() {
        if (this.orderByFieldList.isEmpty()) {
            return null;
        }

        if (!toIgnoreIdSorting) {
            boolean havingIdField = false;
            for (String orderByField : orderByFieldList) {
                if (!StringUtils.isEmpty(orderByField) && orderByField.startsWith("id ")) {
                    havingIdField = true;
                    break;
                }
            }
            if (!havingIdField) {
                this.orderByFieldList.add("id ");
            }
        }
        return StringUtils.join(this.orderByFieldList.toArray(new String[0]), ",");
    }

    public BaseQuery orderBy(String field, OrderType orderType) {
        String orderByField = field + " " + orderType.getCode();
        if (!this.orderByFieldList.contains(orderByField)) {
            this.orderByFieldList.add(orderByField);
        }
        return this;
    }

    @Deprecated
    public <T extends BaseQuery> T appendOrderByField(String field, OrderType orderType) {
        if (StringUtils.isEmpty(field) || orderType == null) {
            return (T) this;
        }
        if (orderByFields == null) {
            orderByFields = new ArrayList<>();
        }
        orderByFields.add(new OrderByEntry(field, orderType));
        return (T) this;
    }

    public enum OrderType {

        Asc(10, "asc", "升序"),
        Desc(20, "desc", "降序");

        private Integer index;
        private String code;
        private String name;

        OrderType(Integer index, String code, String name) {
            this.index = index;
            this.code = code;
            this.name = name;
        }

        public static OrderType getType(String code) {
            for (OrderType type : OrderType.values()) {
                if (type.code.equals(code)) {
                    return type;
                }
            }
            return null;
        }

        public static OrderType getType(Integer index) {
            for (OrderType type : OrderType.values()) {
                if (type.index.equals(index)) {
                    return type;
                }
            }
            return null;
        }

        public Integer getIndex() {
            return this.index;
        }

        public String getCode() {
            return this.code;
        }

        public String getName() {
            return this.name;
        }

        public boolean equals(String code) {
            return null == code ? false : code.equals(this.code);
        }

        public boolean equals(Integer index) {
            return null == index ? false : index.equals(this.index);
        }
    }

    private static class OrderByEntry {
        private String field;
        private OrderType orderType;

        public OrderByEntry(String field, OrderType orderType) {
            this.field = field;
            this.orderType = orderType;
        }

        public String getField() {
            return field;
        }

        public OrderType getOrderType() {
            return orderType;
        }
    }

}
