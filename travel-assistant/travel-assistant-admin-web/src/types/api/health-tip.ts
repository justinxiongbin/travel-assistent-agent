/**
 * HealthTip 康养小贴士类型定义
 */

import type { BaseQueryParams } from "./common";

/** 康养小贴士分页查询参数 */
export interface HealthTipQueryParams extends BaseQueryParams {
  /** 搜索关键字 */
  keywords?: string;
  /** 发布状态：0-草稿，1-已发布，2-下架 */
  publishStatus?: number;
}

/** 康养小贴士表单对象 */
export interface HealthTipForm {
  /** ID */
  id?: string;
  /** 简介 */
  summary?: string;
  /** 富文本内容 */
  content?: string;
  /** 发布状态：0-草稿，1-已发布，2-下架 */
  publishStatus?: number;
}

/** 康养小贴士分页列表项 */
export interface HealthTipItem {
  /** ID */
  id?: string;
  /** 简介 */
  summary?: string;
  /** 富文本内容 */
  content?: string;
  /** 发布状态：0-草稿，1-已发布，2-下架 */
  publishStatus?: number;
  /** 发布时间 */
  publishTime?: string;
  /** 创建时间 */
  createAt?: string;
  /** 更新时间 */
  updateAt?: string;
}
