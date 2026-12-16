/**
 * Moment 与心同行动态类型定义
 */

import type { BaseQueryParams } from "./common";

/** 动态分页查询参数 */
export interface MomentQueryParams extends BaseQueryParams {
  /** 搜索关键字（标题） */
  keywords?: string;
  /** 内容类型：0-图文，1-视频，2-链接 */
  contentType?: number;
  /** 发布状态：0-草稿，1-已发布，2-下架 */
  publishStatus?: number;
}

/** 动态表单对象 */
export interface MomentForm {
  /** 动态ID */
  id?: number;
  /** 动态标题 */
  title: string;
  /** 内容类型：0-图文，1-视频，2-链接 */
  contentType: number;
  /** 正文内容（图文类型使用） */
  content?: string;
  /** 视频链接 */
  videoUrl?: string;
  /** 外部链接 */
  externalUrl?: string;
  /** 封面图URL */
  coverImage?: string;
  /** 是否置顶：0-否，1-是 */
  isTop?: number;
  /** 发布状态：0-草稿，1-已发布，2-下架 */
  publishStatus?: number;
}

/** 动态分页列表项 */
export interface MomentItem {
  /** 动态ID */
  id?: number;
  /** 动态标题 */
  title?: string;
  /** 内容类型：0-图文，1-视频，2-链接 */
  contentType?: number;
  /** 正文内容 */
  content?: string;
  /** 视频链接 */
  videoUrl?: string;
  /** 外部链接 */
  externalUrl?: string;
  /** 封面图URL */
  coverImage?: string;
  /** 是否置顶：0-否，1-是 */
  isTop?: number;
  /** 发布状态：0-草稿，1-已发布，2-下架 */
  publishStatus?: number;
  /** 发布时间 */
  publishTime?: string;
  /** 创建时间 */
  createAt?: string;
  /** 更新时间 */
  updateAt?: string;
}
