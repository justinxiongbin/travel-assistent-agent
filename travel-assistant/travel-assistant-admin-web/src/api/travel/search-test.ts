import request from "@/utils/request";
import type {
  TravelImportResult,
  TravelIndexCheckResult,
  TravelSearchQuery,
  TravelSearchResult,
  TravelSearchStatus,
} from "@/types/api";

const BASE_URL = "/api/v1/admin/travel-search-test";

const TravelSearchTestAPI = {
  status() {
    return request<unknown, TravelSearchStatus>({ url: BASE_URL + "/status", method: "get" });
  },
  initialize() {
    return request<unknown, TravelSearchStatus>({ url: BASE_URL + "/initialize", method: "post" });
  },
  importData() {
    return request<unknown, TravelImportResult>({
      url: BASE_URL + "/import",
      method: "post",
      timeout: 300000,
    });
  },
  query(data: TravelSearchQuery) {
    return request<unknown, TravelSearchResult>({
      url: BASE_URL + "/query",
      method: "post",
      timeout: 60000,
      data,
    });
  },
  checkIndex(mode: "FAQ" | "DOCUMENT", id: string) {
    return request<unknown, TravelIndexCheckResult>({
      url: BASE_URL + "/index",
      method: "get",
      params: { mode, id },
    });
  },
};

export default TravelSearchTestAPI;
