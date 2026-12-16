import type { BaseQueryParams } from "./common";

export interface TravelSensitiveWordQueryParams extends BaseQueryParams {
  word?: string;
  status?: 0 | 1;
}

export interface TravelSensitiveWordForm {
  word: string;
  remark: string;
}

export interface TravelSensitiveWordItem {
  id: string;
  word: string;
  remark?: string | null;
  status: 0 | 1;
  createAt?: string;
  updateAt?: string;
}
