import type { BaseQueryParams } from "./common";

export interface TravelDocumentQueryParams extends BaseQueryParams {
  keywords?: string;
  knowledgeBaseId?: string;
  status?: number;
  indexState?: number;
}

export interface TravelDocumentForm {
  knowledgeBaseId: string;
  file: File;
  source?: string;
}

export interface TravelDocumentItem {
  id: string;
  knowledgeBaseId: string;
  knowledgeBaseName: string;
  cityName?: string;
  fileName: string;
  fileType: string;
  source?: string;
  progressPercent: number;
  status: 0 | 1;
  indexRevision: number;
  indexState: number;
  failureReason?: string;
  createAt?: string;
  updateAt?: string;
}

export interface TravelDocumentChunk {
  id: string;
  documentId: string;
  indexRevision: number;
  chunkNo: number;
  content: string;
  sourceLocator?: string;
}
