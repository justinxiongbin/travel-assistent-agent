import request from "@/utils/request";
import type { PageResult } from "@/types/api/common";
import type {
  TravelConversationItem,
  TravelConversationQueryParams,
} from "@/types/api/travel-conversation";

const BASE_URL = "/api/v1/admin/travel-conversations";

const TravelConversationAPI = {
  getPage(params: TravelConversationQueryParams) {
    return request<unknown, PageResult<TravelConversationItem>>({
      url: BASE_URL,
      method: "get",
      params,
    });
  },
};

export default TravelConversationAPI;
