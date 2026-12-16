package com.yq.travel.framework.arch.contract;

import org.apache.commons.lang3.StringUtils;

import java.io.Serializable;
import java.util.List;

/**
 * 带可分页数据的响应结构
 */
public class PagedResponse<T> extends Response<List<T>> implements Serializable {

    private static final long serialVersionUID = 5272565846369528032L;

    private Pagination page;

    /**
     * 获取分页信息
     *
     * @return
     */
    public Pagination getPage() {
        return page;
    }

    public void setPage(Pagination page) {
        this.page = page;
    }

    public static <T> PagedResponse<T> initializePagedResultsResponse() {
        PagedResponse pagedResponse = new PagedResponse();
        pagedResponse.setCode(ResponseConstants.CODE_SUCCESS);
        return pagedResponse;
    }

    public static <T> PagedResponse<T> writeSuccess(List<T> data, Pagination page) {
        PagedResponse<T> pagedResponse = new PagedResponse<>();
        pagedResponse.setCode(ResponseConstants.CODE_SUCCESS);
        pagedResponse.setMessage(ResponseConstants.MSG_SUCCESS);
        pagedResponse.setPage(page);
        pagedResponse.setData(data);
        return pagedResponse;
    }

    public static PagedResponse writeError(String messageText) {
        return writeError(null, messageText);
    }

    public static PagedResponse writeError(Integer messageCode, String messageText) {
        PagedResponse pagedResponse = new PagedResponse<>();
        pagedResponse.setSuccess(false);
        pagedResponse.setCode(null == messageCode ? ResponseConstants.CODE_DEFAULT_FAILURE : messageCode);
        pagedResponse.setMessage(StringUtils.isEmpty(messageText) ? ResponseConstants.MSG_DEFAULT_FAILURE : messageText);
        return pagedResponse;
    }

}
