import request from "@/utils/request";
import type {
  PageResult,
  BaseQueryParams,
  TravelDocumentChunk,
  TravelDocumentForm,
  TravelDocumentItem,
  TravelDocumentQueryParams,
} from "@/types/api";

const BASE_URL = "/api/v1/admin/travel-documents";

const TravelDocumentAPI = {
  getPage(params: TravelDocumentQueryParams) {
    return request<any, PageResult<TravelDocumentItem>>({ url: BASE_URL, method: "get", params });
  },
  getFormData(id: string) {
    return request<any, TravelDocumentItem>({ url: `${BASE_URL}/${id}/form`, method: "get" });
  },
  download(id: string) {
    return request<Blob>({
      url: `${BASE_URL}/${id}/download`,
      method: "get",
      responseType: "blob",
    });
  },
  create(form: TravelDocumentForm) {
    const data = new FormData();
    data.append("knowledgeBaseId", form.knowledgeBaseId);
    data.append("file", form.file);
    if (form.source) data.append("source", form.source);
    return request<any, string>({
      url: BASE_URL,
      method: "post",
      data,
      headers: { "Content-Type": "multipart/form-data" },
    });
  },
  getChunks(id: string, params: Pick<BaseQueryParams, "curPage" | "pageSize">) {
    return request<any, PageResult<TravelDocumentChunk>>({
      url: `${BASE_URL}/${id}/chunks`,
      method: "get",
      params,
    });
  },
  updateStatus(id: string, status: 0 | 1) {
    return request<any, void>({ url: `${BASE_URL}/${id}/status`, method: "put", data: { status } });
  },
  changeKnowledgeBase(id: string, originalKnowledgeBaseId: string, knowledgeBaseId: string) {
    return request<any, void>({
      url: `${BASE_URL}/${id}/knowledge-base`,
      method: "put",
      data: { originalKnowledgeBaseId, knowledgeBaseId },
    });
  },
  reindex(id: string) {
    return request<any, void>({ url: `${BASE_URL}/${id}/reindex`, method: "post" });
  },
  deleteByIds(ids: string[]) {
    return request<any, void>({ url: BASE_URL, method: "delete", data: ids });
  },
};

export default TravelDocumentAPI;
