import request from "@/utils/request";
import type { PageResult, TravelFaqForm, TravelFaqItem, TravelFaqQueryParams } from "@/types/api";

const BASE_URL = "/api/v1/admin/travel-faqs";

const TravelFaqAPI = {
  getPage(params: TravelFaqQueryParams) {
    return request<any, PageResult<TravelFaqItem>>({ url: BASE_URL, method: "get", params });
  },
  getFormData(id: string) {
    return request<any, TravelFaqItem>({ url: `${BASE_URL}/${id}/form`, method: "get" });
  },
  create(data: TravelFaqForm) {
    return request<any, string>({ url: BASE_URL, method: "post", data });
  },
  update(id: string, data: TravelFaqForm) {
    return request<any, void>({ url: `${BASE_URL}/${id}`, method: "put", data });
  },
  updateStatus(id: string, status: 0 | 1) {
    return request<any, void>({ url: `${BASE_URL}/${id}/status`, method: "put", data: { status } });
  },
  reindex(id: string) {
    return request<any, void>({ url: `${BASE_URL}/${id}/reindex`, method: "post" });
  },
  deleteByIds(ids: string[]) {
    return request<any, void>({ url: BASE_URL, method: "delete", data: ids });
  },
};

export default TravelFaqAPI;
