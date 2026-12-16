import request from "@/utils/request";
import type {
  PageResult,
  TravelSensitiveWordForm,
  TravelSensitiveWordItem,
  TravelSensitiveWordQueryParams,
} from "@/types/api";

const BASE_URL = "/api/v1/admin/travel-sensitive-words";

const TravelSensitiveWordAPI = {
  getPage(params: TravelSensitiveWordQueryParams) {
    return request<any, PageResult<TravelSensitiveWordItem>>({
      url: BASE_URL,
      method: "get",
      params: { ...params, word: params.word || undefined, isDelete: 0 },
    });
  },
  getFormData(id: string) {
    return request<any, TravelSensitiveWordItem>({ url: `${BASE_URL}/${id}/form`, method: "get" });
  },
  create(data: TravelSensitiveWordForm) {
    return request<any, string>({ url: BASE_URL, method: "post", data });
  },
  update(id: string, data: TravelSensitiveWordForm) {
    return request<any, void>({ url: `${BASE_URL}/${id}`, method: "put", data });
  },
  updateStatus(id: string, status: 0 | 1) {
    return request<any, void>({ url: `${BASE_URL}/${id}/status`, method: "put", data: { status } });
  },
  deleteByIds(ids: string[]) {
    return request<any, void>({ url: BASE_URL, method: "delete", data: ids });
  },
};

export default TravelSensitiveWordAPI;
