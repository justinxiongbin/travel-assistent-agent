import request from "@/utils/request";
import type { HealthTipQueryParams, HealthTipForm, HealthTipItem } from "@/types/api";

const HEALTH_TIP_BASE_URL = "/api/v1/health-tips";

const HealthTipAPI = {
  /** 获取康养小贴士分页数据 */
  getPage(queryParams?: HealthTipQueryParams) {
    return request<any, PageResult<HealthTipItem>>({
      url: `${HEALTH_TIP_BASE_URL}`,
      method: "get",
      params: queryParams,
    });
  },
  /** 获取康养小贴士表单数据 */
  getFormData(id: string) {
    return request<any, HealthTipForm>({
      url: `${HEALTH_TIP_BASE_URL}/${id}/form`,
      method: "get",
    });
  },
  /** 新增康养小贴士 */
  create(data: HealthTipForm) {
    return request({ url: `${HEALTH_TIP_BASE_URL}`, method: "post", data });
  },
  /** 修改康养小贴士 */
  update(id: string, data: HealthTipForm) {
    return request({ url: `${HEALTH_TIP_BASE_URL}/${id}`, method: "put", data });
  },
  /** 批量删除康养小贴士，多个以英文逗号(,)分割 */
  deleteByIds(ids: string) {
    return request({ url: `${HEALTH_TIP_BASE_URL}/${ids}`, method: "delete" });
  },
  /** 发布/下架康养小贴士 */
  updatePublishStatus(id: string, publishStatus: number) {
    return request({
      url: `${HEALTH_TIP_BASE_URL}/${id}/publish`,
      method: "put",
      params: { publishStatus },
    });
  },
};

export default HealthTipAPI;
