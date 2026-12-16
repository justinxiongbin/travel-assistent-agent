import type { BaseQueryParams } from "./common";

export interface TravelUserQueryParams extends BaseQueryParams {
  id?: string;
  status?: 0 | 1;
}

export interface TravelUserItem {
  id: string;
  username: string;
  nickname: string | null;
  /** JPEG 的 Base64 正文，旧账号可能没有头像。 */
  avatar: string | null;
  passwordSet: boolean;
  status: 0 | 1;
  createAt: string;
  updateAt: string;
}
