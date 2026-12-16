import request from "@/utils/request";
import type { PageResult } from "@/types/api/common";
import type { TravelTripItem, TravelTripQueryParams } from "@/types/api/travel-trip";

const BASE_URL = "/api/v1/admin/travel-trips";

const TravelTripAPI = {
  getPage(params: TravelTripQueryParams) {
    return request<unknown, PageResult<TravelTripItem>>({ url: BASE_URL, method: "get", params });
  },
};

export default TravelTripAPI;
