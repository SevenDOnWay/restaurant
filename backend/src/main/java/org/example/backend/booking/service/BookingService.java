package org.example.backend.booking.service;

import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.example.backend.booking.dto.CreateDeliveryOrderRequest;
import org.example.backend.booking.dto.CreateTableReservationRequest;
import org.example.backend.booking.dto.DeliveryOrderResponse;
import org.example.backend.booking.dto.TableReservationResponse;
import org.example.backend.booking.entity.BookingStatus;
import org.example.backend.booking.entity.DeliveryOrder;
import org.example.backend.booking.entity.DeliveryOrderItem;
import org.example.backend.booking.entity.Reservation;
import org.example.backend.booking.entity.ReservationTable;
import org.example.backend.booking.entity.RestaurantTable;
import org.example.backend.booking.repository.DeliveryOrderRepository;
import org.example.backend.booking.repository.ReservationRepository;
import org.example.backend.booking.repository.ReservationTableRepository;
import org.example.backend.booking.repository.RestaurantTableRepository;
import org.example.backend.menu.MenuItem;
import org.example.backend.menu.MenuItemRepository;
import org.example.backend.user.User;
import org.example.backend.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.example.backend.notification.NotificationEvents.BookingConfirmedEvent;
import org.springframework.context.ApplicationEventPublisher;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class BookingService {

    private static final ZoneId RESTAURANT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final Set<LocalTime> BOOKING_TIMES = Set.of(
            LocalTime.of(11, 0), LocalTime.of(11, 30),
            LocalTime.of(12, 0), LocalTime.of(12, 30),
            LocalTime.of(13, 0), LocalTime.of(13, 30),
            LocalTime.of(17, 30), LocalTime.of(18, 0),
            LocalTime.of(18, 30), LocalTime.of(19, 0),
            LocalTime.of(19, 30), LocalTime.of(20, 0),
            LocalTime.of(20, 30)
    );

    private final ReservationRepository reservationRepository;
    private final RestaurantTableRepository restaurantTableRepository;
    private final ReservationTableRepository reservationTableRepository;
    private final UserRepository userRepository;
    private final DeliveryOrderRepository deliveryOrderRepository;

    private final MenuItemRepository menuItemRepository;

    private final ApplicationEventPublisher events;

    public BookingService(ReservationRepository reservationRepository,
                          RestaurantTableRepository restaurantTableRepository,
                          ReservationTableRepository reservationTableRepository,
                          UserRepository userRepository,
                          DeliveryOrderRepository deliveryOrderRepository,
                          MenuItemRepository menuItemRepository,
                          ApplicationEventPublisher events) {
        this.menuItemRepository = menuItemRepository;
        this.events = events;
        this.reservationRepository = reservationRepository;
        this.restaurantTableRepository = restaurantTableRepository;
        this.reservationTableRepository = reservationTableRepository;
        this.userRepository = userRepository;
        this.deliveryOrderRepository = deliveryOrderRepository;
    }

    @Transactional
    public TableReservationResponse createTableReservation(CreateTableReservationRequest request, String userEmail) {
        LocalDateTime requestedDateTime = request.date().atTime(request.time());
        LocalDateTime earliestAllowed = LocalDateTime.now(RESTAURANT_ZONE).plusMinutes(30);

        if (requestedDateTime.isBefore(earliestAllowed)) {
            throw new IllegalArgumentException("Please choose a time at least 30 minutes from now.");
        }
        if (!BOOKING_TIMES.contains(request.time())) {
            throw new IllegalArgumentException("The selected booking time is not available.");
        }

        User user = (userEmail != null && !userEmail.isBlank())
                ? userRepository.findByEmail(userEmail).orElse(null)
                : null;

        String contactName = blankToNull(request.customerName());
        if (contactName == null && user != null) {
            contactName = user.getName();
        }
        if (contactName == null || contactName.trim().isEmpty()) {
            throw new IllegalArgumentException("Please provide a contact name for the reservation.");
        }
        contactName = contactName.trim();

        if (request.phone() == null || request.phone().isBlank()) {
            throw new IllegalArgumentException("Phone number is required.");
        }
        String cleanPhone = request.phone().replaceAll("[\\s\\-\\(\\)]", "").trim();
        if (!cleanPhone.matches("^\\+?[0-9]{9,14}$")) {
            throw new IllegalArgumentException("Phone number must contain between 9 and 14 digits (e.g. 0912345678).");
        }

        String areaLabel = request.area().trim();
        String targetZone = switch (areaLabel.toLowerCase()) {
            case "indoor" -> "INDOOR";
            case "outdoor" -> "OUTDOOR";
            case "private room", "vip" -> "VIP";
            case "rooftop" -> "ROOFTOP";
            case "anywhere", "any" -> null;
            default -> throw new IllegalArgumentException("The selected seating area is invalid: " + request.area());
        };

        OffsetDateTime startTime = requestedDateTime.atZone(RESTAURANT_ZONE).toOffsetDateTime();
        OffsetDateTime endTime = startTime.plusHours(2);

        List<RestaurantTable> availableTables = restaurantTableRepository.findAvailableTables(
                targetZone, request.guests(), startTime, endTime
        );
        if (availableTables.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No available tables found in the " + areaLabel + " area for " + request.guests()
                            + " guests at " + request.time() + ". Please choose another time slot or seating area."
            );
        }

        RestaurantTable assignedTable = availableTables.get(0);
        String reservationCode = generateReservationCode(request.date());

        Reservation reservation = new Reservation();
        reservation.setReservationCode(reservationCode);
        reservation.setCustomerId(user != null ? user.getId() : null);
        reservation.setContactName(contactName);
        reservation.setContactPhone(cleanPhone);
        reservation.setPartySize(request.guests());
        reservation.setStartTime(startTime);
        reservation.setEndTime(endTime);
        reservation.setStatus(BookingStatus.CONFIRMED);
        reservation.setSpecialRequest(blankToNull(request.note()));
        reservation.setDepositAmount(BigDecimal.ZERO);
        reservation.setCreatedBy(user != null ? user.getId() : null);
        reservation.setUpdatedBy(user != null ? user.getId() : null);

        Reservation saved = reservationRepository.save(reservation);

        ReservationTable reservationTable = new ReservationTable(saved.getId(), assignedTable.getId());

        reservationTableRepository.save(reservationTable);

        // Mail goes out only after this transaction commits (see EmailEventListener).
        // Logged-in user: their account address. Guest: the optional email from the form.
        String recipient = user != null ? user.getEmail() : blankToNull(request.email());
        events.publishEvent(new BookingConfirmedEvent(saved.getId(), recipient));

        return TableReservationResponse.from(saved, areaLabel, assignedTable);

    }

    @Transactional(readOnly = true)
    public List<TableReservationResponse> getCustomerReservations(String userEmail) {
        if (userEmail == null || userEmail.isBlank()) {
            return List.of();
        }
        User user = userRepository.findByEmail(userEmail).orElse(null);
        if (user == null) {
            return List.of();
        }

        List<Reservation> reservations = reservationRepository.findByCustomerIdOrderByStartTimeDesc(user.getId());
        List<TableReservationResponse> responses = new ArrayList<>();
        for (Reservation r : reservations) {
            RestaurantTable assignedTable = null;
            List<ReservationTable> rts = reservationTableRepository.findByReservationId(r.getId());
            if (!rts.isEmpty()) {
                assignedTable = restaurantTableRepository.findById(rts.get(0).getTableId()).orElse(null);
            }
            responses.add(TableReservationResponse.from(r, null, assignedTable));
        }
        return responses;
    }

    private String generateReservationCode(LocalDate date) {
        String datePart = date.format(DateTimeFormatter.BASIC_ISO_DATE);
        String prefix = "RSV-" + datePart + "-";
        long count = reservationRepository.countByReservationCodeStartingWith(prefix);
        long seq = count + 1;
        String candidate = String.format("%s%04d", prefix, seq);
        while (reservationRepository.findByReservationCode(candidate).isPresent()) {
            seq++;
            candidate = String.format("%s%04d", prefix, seq);
        }
        return candidate;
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
            String key = requestedItem.productName().trim();
            List<MenuItem> matches = menuItemRepository
                    .findByNameIgnoreCaseAndActiveTrueAndAvailableTrueAndDeletedAtIsNullOrderByIdAsc(key);
            if (matches.isEmpty()) {
                throw new IllegalArgumentException(
                        "Product is not available on the menu: " + requestedItem.productName()
                );
            }

            MenuItem product = matches.get(0);
            long unitPrice = product.getPrice().setScale(0, RoundingMode.HALF_UP).longValueExact();
            long lineTotal = Math.multiplyExact(unitPrice, requestedItem.quantity().longValue());
            total = Math.addExact(total, lineTotal);

            DeliveryOrderItem item = new DeliveryOrderItem();
            item.setProductName(product.getName());
            item.setUnitPrice(unitPrice);
            item.setQuantity(requestedItem.quantity());
            item.setLineTotal(lineTotal);
            order.addItem(item);
        }

        order.setTotalAmount(total);
        return deliveryOrderRepository.save(order);
    }

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
