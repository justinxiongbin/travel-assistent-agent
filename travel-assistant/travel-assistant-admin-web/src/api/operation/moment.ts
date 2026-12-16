import request from "@/utils/request";
import type { MomentQueryParams, MomentForm, MomentItem } from "@/types/api";

const MOMENT_BASE_URL = "/api/v1/moments";

const MomentAPI = {
  /** 获取动态分页数据 */
  getPage(queryParams?: MomentQueryParams) {
    return request<any, PageResult<MomentItem>>({
      url: `${MOMENT_BASE_URL}`,
      method: "get",
      params: queryParams,
    });
  },
  /** 获取动态表单数据 */
  getFormData(id: number) {
    return request<any, MomentForm>({
      url: `${MOMENT_BASE_URL}/${id}/form`,
      method: "get",
    });
  },
  /** 新增动态 */
  create(data: MomentForm) {
    return request({ url: `${MOMENT_BASE_URL}`, method: "post", data });
  },
  /** 修改动态 */
  update(id: number, data: MomentForm) {
    return request({ url: `${MOMENT_BASE_URL}/${id}`, method: "put", data });
  },
  /** 删除动态（批量，逗号分隔ID） */
  deleteByIds(ids: string) {
    return request({ url: `${MOMENT_BASE_URL}/${ids}`, method: "delete" });
  },
  /** 发布/下架动态 */
  publish(id: number, publishStatus: number) {
    return request({
      url: `${MOMENT_BASE_URL}/${id}/publish`,
      method: "put",
      params: { publishStatus },
    });
  },
  /** 置顶/取消置顶 */
  toggleTop(id: number, isTop: number) {
    return request({
      url: `${MOMENT_BASE_URL}/${id}/top`,
      method: "put",
      params: { isTop },
    });
  },
};

export default MomentAPI;
