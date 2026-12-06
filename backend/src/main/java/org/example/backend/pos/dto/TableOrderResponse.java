package org.example.backend.pos.dto;

import java.util.List;

public record TableOrderResponse(
    String orderId,
    List<TableDto> tables,
    List<UnpaidOrderDto> unpaidOrders
) {}
