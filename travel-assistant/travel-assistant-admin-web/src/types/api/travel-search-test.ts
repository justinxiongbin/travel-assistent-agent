export type TravelSearchMode = "FAQ" | "DOCUMENT";

export interface TravelSearchStatus {
  enabled: boolean;
  embeddingReady: boolean;
  ready: boolean;
  message: string;
  collections: { name: string; ready: boolean; message: string }[];
}

export interface TravelSearchQuery {
  mode: TravelSearchMode;
  question?: string;
  topK?: number;
  provinceId?: string;
  districtId?: string;
  knowledgeBaseId?: string;
  category?: string;
}

export interface TravelSearchResult {
  hits: {
    id: string;
    title: string;
    text: string;
    score?: number;
    matchedQuestion?: string;
    source?: string;
    locator?: string;
    category?: string;
  }[];
  threshold?: number;
  matched: boolean;
  elapsedMs: number;
}

export interface TravelIndexCheckResult {
  revision: number;
  expected: number;
  actual?: number;
  message: string;
}

export interface TravelImportResult {
  inserted: number;
  skipped: number;
  message: string;
}
