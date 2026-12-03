package org.example.backend.booking.service;

import org.example.backend.booking.dto.CreateDeliveryOrderRequest;
import org.example.backend.booking.dto.CreateTableReservationRequest;
import org.example.backend.booking.entity.DeliveryOrder;
import org.example.backend.booking.entity.DeliveryOrderItem;
import org.example.backend.booking.repository.DeliveryOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class BookingService {

    private static final Set<LocalTime> BOOKING_TIMES = Set.of(
            LocalTime.of(11, 0), LocalTime.of(11, 30),
            LocalTime.of(12, 0), LocalTime.of(12, 30),
            LocalTime.of(13, 0), LocalTime.of(13, 30),
            LocalTime.of(17, 30), LocalTime.of(18, 0),
            LocalTime.of(18, 30), LocalTime.of(19, 0),
            LocalTime.of(19, 30), LocalTime.of(20, 0),
            LocalTime.of(20, 30)
    );

    private static final Map<String, MenuProduct> MENU = Map.of(
            "classic burger", new MenuProduct("Classic Burger", 59_000L),
            "double cheese burger", new MenuProduct("Double Cheese Burger", 79_000L),
            "crispy fried chicken", new MenuProduct("Crispy Fried Chicken", 49_000L),
            "chicken rice combo", new MenuProduct("Chicken Rice Combo", 69_000L),
            "golden french fries", new MenuProduct("Golden French Fries", 29_000L),
            "fresh garden salad", new MenuProduct("Fresh Garden Salad", 35_000L),
            "strawberry milkshake", new MenuProduct("Strawberry Milkshake", 35_000L),
            "iced lemon tea", new MenuProduct("Iced Lemon Tea", 25_000L)
    );

    private final DeliveryOrderRepository deliveryOrderRepository;

                          DeliveryOrderRepository deliveryOrderRepository) {
        this.reservationRepository = reservationRepository;
        this.deliveryOrderRepository = deliveryOrderRepository;
    }

    @Transactional
        LocalDateTime requestedDateTime = request.date().atTime(request.time());
        if (requestedDateTime.isBefore(earliestAllowed)) {
            throw new IllegalArgumentException("Please choose a time at least 30 minutes from now.");
        }
        if (!BOOKING_TIMES.contains(request.time())) {
            throw new IllegalArgumentException("The selected booking time is not available.");
        }
        }

    }

    @Transactional
    public DeliveryOrder createDeliveryOrder(CreateDeliveryOrderRequest request) {
        DeliveryOrder order = new DeliveryOrder();
        order.setCustomerName(request.customerName().trim());
        order.setPhone(request.phone().trim());
        order.setAddress(request.address().trim());
        order.setNote(blankToNull(request.note()));

        long total = 0L;
        for (var requestedItem : request.items()) {
            String key = requestedItem.productName().trim().toLowerCase(Locale.ROOT);
            MenuProduct product = MENU.get(key);
            if (product == null) {
                throw new IllegalArgumentException(
                        "Product is not available on the menu: " + requestedItem.productName()
                );
            }

            long lineTotal = Math.multiplyExact(product.price(), requestedItem.quantity().longValue());
            total = Math.addExact(total, lineTotal);

            DeliveryOrderItem item = new DeliveryOrderItem();
            item.setProductName(product.name());
            item.setUnitPrice(product.price());
            item.setLineTotal(lineTotal);
            order.addItem(item);
        }

        order.setTotalAmount(total);
        return deliveryOrderRepository.save(order);
    }

    private String blankToNull(String value) {
    }

}
