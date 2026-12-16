import TravelKnowledgeBaseAPI from "@/api/travel/knowledge-base";
import type { TravelKnowledgeBaseItem } from "@/types/api";

// 与 TravelDemandType 一致；分类名就是知识库名称，不另设可编辑字典。
export const demandTypes = [
  "景点攻略",
  "美食攻略",
  "住宿攻略",
  "交通攻略",
  "行程攻略",
  "出行注意事项",
];

export function baseLabel(base: TravelKnowledgeBaseItem) {
  return [base.cityName, base.name].filter(Boolean).join(" / ");
}

export async function getCityBases(districtId: string) {
  const { data } = await TravelKnowledgeBaseAPI.getPage({ districtId, curPage: 1, pageSize: 100 });
  return data.filter((item) => String(item.districtId) === String(districtId));
}
