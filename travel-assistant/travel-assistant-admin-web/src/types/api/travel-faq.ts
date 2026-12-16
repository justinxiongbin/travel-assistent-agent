import type { BaseQueryParams } from "./common";

export interface TravelFaqQueryParams extends BaseQueryParams {
  keywords?: string;
  category?: string;
  status?: number;
  indexState?: number;
}

export interface TravelFaqForm {
  category: string;
  question: string;
  answer: string;
  variants: string[];
}

export interface TravelFaqItem extends TravelFaqForm {
  id: string;
  status: 0 | 1;
  indexRevision: number;
  indexState: number;
  failureReason?: string;
  createAt?: string;
  updateAt?: string;
}
