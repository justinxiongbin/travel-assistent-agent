import type { DistrictForm, DistrictItem, DistrictQueryParams } from "@/types/api";
import request from "@/utils/request";

const DISTRICT_BASE_URL = "/api/v1/districts";

const DistrictAPI = {
  /** 获取行政区域列表（不分页） */
  getList(queryParams?: Omit<DistrictQueryParams, 'curPage' | 'pageSize'>) {
    return request<any, DistrictItem[]>({
      url: `${DISTRICT_BASE_URL}/list`,
      method: "get",
      params: queryParams,
    });
  },
  /** 获取行政区域分页数据 */
  getPage(queryParams?: DistrictQueryParams) {
    return request<any, PageResult<DistrictItem>>({
      url: DISTRICT_BASE_URL,
      method: "get",
      params: queryParams,
    });
  },
  /** 获取行政区域表单数据 */
  getFormData(id: string) {
    return request<any, DistrictForm>({
      url: `${DISTRICT_BASE_URL}/${id}/form`,
      method: "get",
    });
  },
  /** 新增行政区域 */
  create(data: DistrictForm) {
    return request({ url: DISTRICT_BASE_URL, method: "post", data });
  },
  /** 修改行政区域 */
  update(id: string, data: DistrictForm) {
    return request({ url: `${DISTRICT_BASE_URL}/${id}`, method: "put", data });
  },
  /** 批量删除行政区域 */
  deleteByIds(ids: string[]) {
    return request({ url: DISTRICT_BASE_URL, method: "delete", data: ids });
  },
};

export default DistrictAPI;
