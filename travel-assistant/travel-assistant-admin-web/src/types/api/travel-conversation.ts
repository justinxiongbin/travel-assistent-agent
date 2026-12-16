import type { BaseQueryParams } from "./common";

export interface TravelConversationQueryParams extends BaseQueryParams {
  id?: string;
  faqMissOnly?: boolean;
  failureOnly?: boolean;
}

export interface TravelConversationItem {
  id: string;
  hasTrip: boolean;
  questionCount: number;
  replyCount: number;
  stoppedCount: number;
  failureCount: number;
  faqHitCount: number;
  faqMissCount: number;
  updateAt: string;
}
