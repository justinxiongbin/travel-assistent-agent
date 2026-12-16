package com.yq.travel.framework.arch.contract;

import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;

/**
 * 分页信息
 */
@Getter
@Setter
public class Pagination implements Serializable {

    private static final long serialVersionUID = -3808213564565284415L;

    //获取当前页页码
    private int curPage;

    //每页记录条数
    private int pageSize;

    //总页数
    private int totalPage;

    //总记录数
    private int totalNum;

    public Pagination(int totalNum, BaseDTO baseDTO) {
        this.totalNum = totalNum;
        this.curPage = baseDTO.getCurPage();
        this.pageSize = baseDTO.getPageSize();
        this.totalPage = this.totalNum % this.pageSize == 0 ? this.totalNum / this.pageSize : this.totalNum / this.pageSize + 1;
    }
    
    public Pagination(int totalNum, BaseQuery baseQuery) {
    	this.totalNum = totalNum;
    	this.curPage = baseQuery.getCurPage();
    	this.pageSize = baseQuery.getPageSize();
    	this.totalPage = this.totalNum % this.pageSize == 0 ? this.totalNum / this.pageSize : this.totalNum / this.pageSize + 1;
    }
    
}
