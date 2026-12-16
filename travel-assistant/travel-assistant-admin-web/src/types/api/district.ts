/**
 * District 行政区域类型定义
 */

import type { BaseQueryParams } from "./common";

/** 行政区域查询参数 */
export interface DistrictQueryParams extends BaseQueryParams {
  /** 父级行政区划代码 */
  parentId?: number;
  /** 关键字（匹配名称/简称/合并名称/拼音） */
  keywords?: string;
  /** 行政区划名称 */
  name?: string;
  /** 层级：1-省级，2-地级，3-区县级 */
  level?: number;
}

/** 行政区域表单对象 */
export interface DistrictForm {
  /** 行政区域ID */
  id?: number;
  /** 父级行政区划代码 */
  parentId?: number;
  /** 行政区划名称 */
  name?: string;
  /** 层级：1-省级，2-地级，3-区县级 */
  level?: number;
  /** 合并名称（省+市+区县） */
  mergerName?: string;
  /** 简称 */
  shortName?: string;
  /** 拼音 */
  pinyin?: string;
  /** 排序 */
  sort?: number;
}

/** 行政区域列表项 */
export interface DistrictItem {
  /** 子区域 */
  children?: DistrictItem[];
  /** 行政区域ID */
  id?: number;
  /** 父级行政区划代码 */
  parentId?: number;
  /** 行政区划名称 */
  name?: string;
  /** 层级：1-省级，2-地级，3-区县级 */
  level?: number;
  /** 合并名称（省+市+区县） */
  mergerName?: string;
  /** 简称 */
  shortName?: string;
  /** 拼音 */
  pinyin?: string;
  /** 排序 */
  sort?: number;
}
