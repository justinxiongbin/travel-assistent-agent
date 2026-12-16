import request from "@/utils/request";
import type { PageResult } from "@/types/api/common";
import type { TravelUserItem, TravelUserQueryParams } from "@/types/api/travel-user";

const BASE_URL = "/api/v1/admin/travel-users";

const TravelUserAPI = {
  getPage(params: TravelUserQueryParams) {
    return request<unknown, PageResult<TravelUserItem>>({ url: BASE_URL, method: "get", params });
  },
  updateStatus(id: string, status: 0 | 1) {
    return request<unknown, void>({
      url: `${BASE_URL}/${id}/status`,
      method: "put",
      data: { status },
    });
  },
};

export default TravelUserAPI;
