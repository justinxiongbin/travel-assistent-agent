import type { BaseQueryParams } from "./common";

export interface TravelKnowledgeBaseQueryParams extends BaseQueryParams {
  id?: string;
  provinceId?: string;
  districtId?: string;
  name?: string;
  status?: number;
}

export interface TravelKnowledgeBaseForm {
  provinceId?: string;
  districtId: string;
  name: string;
}

export interface TravelKnowledgeBaseItem extends TravelKnowledgeBaseForm {
  id: string;
  provinceName?: string;
  cityName?: string;
  documentCount: number;
  readyCount: number;
  processingCount: number;
  failedCount: number;
  status: 0 | 1;
  createAt?: string;
  updateAt?: string;
}
