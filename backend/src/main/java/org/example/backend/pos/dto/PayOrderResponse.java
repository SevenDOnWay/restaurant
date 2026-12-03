package org.example.backend.pos.dto;

import java.util.List;

public record PayOrderResponse(
        List<UnpaidOrderDto> unpaidOrders,
        List<TableDto> tables
) {}
