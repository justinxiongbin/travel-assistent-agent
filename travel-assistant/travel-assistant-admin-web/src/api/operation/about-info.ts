import request from "@/utils/request";
import type { AboutInfoItem } from "@/types/api";

const BASE_URL = "/api/v1/about";

const AboutInfoAPI = {
  get() {
    return request<any, AboutInfoItem>({ url: BASE_URL, method: "get" });
  },
  save(data: { content: string }) {
    return request({ url: BASE_URL, method: "put", data });
  },
};

export default AboutInfoAPI;
