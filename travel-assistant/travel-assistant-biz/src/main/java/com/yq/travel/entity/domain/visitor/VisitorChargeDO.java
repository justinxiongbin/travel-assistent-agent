package com.yq.travel.entity.domain.visitor;

/** 按确认快照投影整元计价因子；待核价项目不写价格。 */
public record VisitorChargeDO(int category, String item, int basis, Integer price,
                              Integer unit, Integer quantity, Integer periods) {
    public int amount() {
        return price == null ? 0 : price * quantity * (periods == null ? 1 : periods);
    }
}
