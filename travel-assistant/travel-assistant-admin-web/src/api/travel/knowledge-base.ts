import request from "@/utils/request";
import type {
  PageResult,
  TravelKnowledgeBaseForm,
  TravelKnowledgeBaseItem,
  TravelKnowledgeBaseQueryParams,
} from "@/types/api";

const BASE_URL = "/api/v1/admin/travel-knowledge-bases";

const TravelKnowledgeBaseAPI = {
  getPage(params: TravelKnowledgeBaseQueryParams) {
    return request<any, PageResult<TravelKnowledgeBaseItem>>({
      url: BASE_URL,
      method: "get",
      params: { ...params, isDelete: 0 },
    });
  },
  getFormData(id: string) {
    return request<any, TravelKnowledgeBaseItem>({ url: `${BASE_URL}/${id}/form`, method: "get" });
  },
  create({ districtId, name }: TravelKnowledgeBaseForm) {
    return request<any, string>({ url: BASE_URL, method: "post", data: { districtId, name } });
  },
  update(id: string, { districtId, name }: TravelKnowledgeBaseForm) {
    return request<any, void>({
      url: `${BASE_URL}/${id}`,
      method: "put",
      data: { districtId, name },
    });
  },
  updateStatus(id: string, status: 0 | 1) {
    return request<any, void>({ url: `${BASE_URL}/${id}/status`, method: "put", data: { status } });
  },
  deleteByIds(ids: string[]) {
    return request<any, void>({ url: BASE_URL, method: "delete", data: ids });
  },
};

export default TravelKnowledgeBaseAPI;
