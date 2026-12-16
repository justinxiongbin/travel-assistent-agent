import type { BaseQueryParams } from "./common";

export type TravelTripStatus = "UNDATED" | "UPCOMING" | "ACTIVE" | "FINISHED";

export interface TravelTripQueryParams extends BaseQueryParams {
  id?: string;
  tripStatus?: TravelTripStatus;
  pendingOnly?: boolean;
}

export interface TravelTripItem {
  id: string;
  tripStatus: TravelTripStatus;
  dayCount: number;
  travelerCount: number;
  activityCount: number;
  totalEstimate: number | null;
  knownCount: number;
  estimatedCount: number;
  pendingCount: number;
  excludedCount: number;
  updateAt: string;
}
