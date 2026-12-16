// 微信支付支持的快递公司编码（国内常用，通过 get_delivery_list 接口获取）
export const DELIVERY_COMPANIES = [
  { value: "AYCA", label: "澳邮专线" },
  { value: "DBL", label: "德邦快递" },
  { value: "EMS", label: "EMS" },
  { value: "FASTGO", label: "速派快递" },
  { value: "HOAU", label: "天地华宇" },
  { value: "HTKY", label: "百世快递" },
  { value: "JD", label: "京东快递" },
  { value: "JTSD", label: "极兔速递" },
  { value: "LB", label: "龙邦快递" },
  { value: "PJ", label: "品骏快递" },
  { value: "SF", label: "顺丰速运" },
  { value: "STO", label: "申通快递" },
  { value: "SURE", label: "速尔快递" },
  { value: "UC", label: "优速快递" },
  { value: "YD", label: "韵达速递" },
  { value: "YTO", label: "圆通速递" },
  { value: "YUNDX", label: "运东西网" },
  { value: "ZJS", label: "宅急送" },
  { value: "ZTE", label: "众通快递" },
  { value: "ZTO", label: "中通快递" }
];

export function getDeliveryName(code: string): string {
  return DELIVERY_COMPANIES.find(c => c.value === code)?.label || code || "-";
}
