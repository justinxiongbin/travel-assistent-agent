package com.yq.travel.entity.dto.visitor;

/**
 * 账单输入只含计价因子。单位为人民币整元，null 表示待核价，0 才是明确免费。
 * 类别与 travel_trip_cost 对齐：1 交通、2 住宿、3 餐饮、4 门票、5 其他。
 */
public record Expense(int category, String name, Integer unitPrice, int quantity, int periods, boolean estimated) {
    public Expense {
        if (category < 1 || category > 5 || name == null || name.isBlank() || name.length() > 160
                || (unitPrice != null && (unitPrice < 0 || unitPrice > 999_999))
                || quantity < 1 || quantity > 30 || periods < 1 || periods > 30) {
            throw new IllegalArgumentException("请核对费用明细");
        }
        name = name.strip();
    }

    /** 待核价项不计入已报价小计，单项最大 999999 × 30 × 30，不会溢出。 */
    public int amount() {
        return unitPrice == null ? 0 : unitPrice * quantity * periods;
    }
}
