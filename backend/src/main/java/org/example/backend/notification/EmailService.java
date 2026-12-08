package org.example.backend.notification;

import static org.example.backend.notification.MailLayout.esc;
import static org.example.backend.notification.MailLayout.linesTable;
import static org.example.backend.notification.MailLayout.linesText;
import static org.example.backend.notification.MailLayout.note;
import static org.example.backend.notification.MailLayout.pageEnd;
import static org.example.backend.notification.MailLayout.pageStart;
import static org.example.backend.notification.MailLayout.row;
import static org.example.backend.notification.MailLayout.vnd;

import jakarta.mail.internet.MimeMessage;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import org.example.backend.booking.entity.Reservation;
import org.example.backend.booking.entity.ReservationTable;
import org.example.backend.booking.entity.RestaurantTable;
import org.example.backend.booking.repository.ReservationRepository;
import org.example.backend.booking.repository.ReservationTableRepository;
import org.example.backend.booking.repository.RestaurantTableRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Sends the booking confirmation, the order receipt, the "order received" mail for online orders
 * and the "order ready" mail for takeaway / delivery.
 *
 * Contract: the public methods never throw. They run on the "mailExecutor" pool (so the HTTP request
 * never waits for SMTP) and load their data again by id (no JPA entity crosses a thread).
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final JavaMailSender mailSender;
    private final JdbcTemplate jdbc;
    private final ReservationRepository reservations;
    private final ReservationTableRepository reservationTables;
    private final RestaurantTableRepository tables;
    private final boolean enabled;
    private final boolean hasCredentials;
    private final String from;
    private final String restaurant;

    public EmailService(JavaMailSender mailSender, JdbcTemplate jdbc, ReservationRepository reservations,
                        ReservationTableRepository reservationTables, RestaurantTableRepository tables,
                        @Value("${app.mail.enabled:false}") boolean enabled,
                        @Value("${spring.mail.username:}") String username,
                        @Value("${app.mail.from:no-reply@restaurant.local}") String from,
                        @Value("${app.mail.restaurant-name:Happy Bites}") String restaurant) {
        this.mailSender = mailSender;
        this.jdbc = jdbc;
        this.reservations = reservations;
        this.reservationTables = reservationTables;
        this.tables = tables;
        this.enabled = enabled;
        this.hasCredentials = username != null && !username.isBlank();
        this.from = from;
        this.restaurant = restaurant;
    }

    // ---------------------------------------------------------------- data holders

    /** A finished mail, before it is handed to SMTP. */
    public record Mail(String to, String subject, String text, String html) {}

    record BookingData(String code, String name, OffsetDateTime start, int guests, String area,
                       String tableNumber, String note) {}

    record Line(String dish, int qty, BigDecimal unitPrice, BigDecimal lineTotal) {}

    record ReceiptData(String orderCode, String customerEmail, String customerName, OffsetDateTime paidAt,
                       List<Line> lines, BigDecimal subtotal, BigDecimal tax, BigDecimal total,
                       String method, BigDecimal received, BigDecimal change) {}

    /** An online (takeaway / delivery) or dine-in order, as the "received" and "ready" mails need it. */
    record OrderData(String orderCode, String orderType, String customerEmail, String customerName,
                     OffsetDateTime orderedAt, List<Line> lines, BigDecimal subtotal, BigDecimal tax,
                     BigDecimal total, String recipientName, String deliveryAddress, String note) {

        boolean isDelivery() {
            return "DELIVERY".equalsIgnoreCase(orderType);
        }

        boolean isDineIn() {
            return orderType == null || "DINE_IN".equalsIgnoreCase(orderType);
        }

        String greetingName() {
            return recipientName != null && !recipientName.isBlank() ? recipientName : customerName;
        }
    }

    // ---------------------------------------------------------------- public API

    @Async(MailConfig.MAIL_EXECUTOR)
    public void sendBookingConfirmation(Long reservationId, String toEmail) {
        try {
            if (isBlank(toEmail)) {
                log.info("Booking {}: no email address, confirmation skipped", reservationId);
                return;
            }
            BookingData data = loadBooking(reservationId);
            if (data == null) {
                log.warn("Booking {} not found, confirmation skipped", reservationId);
                return;
            }
            deliver(buildBookingMail(toEmail.trim(), data));
        } catch (Exception e) {
            log.warn("Booking confirmation for reservation {} failed: {}", reservationId, e.toString());
        }
    }

    /**
     * @param toEmail address the cashier typed at the till; when blank the customer's account address is used
     */
    @Async(MailConfig.MAIL_EXECUTOR)
    public void sendOrderReceipt(Long orderId, String toEmail) {
        try {
            ReceiptData data = loadReceipt(orderId);
            if (data == null) {
                log.warn("Order {} not found, receipt skipped", orderId);
                return;
            }
            String to = !isBlank(toEmail) ? toEmail.trim() : data.customerEmail();
            if (isBlank(to)) {
                log.info("Order {}: no email address for the receipt, skipped", orderId);
                return;
            }
            deliver(buildReceiptMail(to.trim(), data));
        } catch (Exception e) {
            log.warn("Receipt for order {} failed: {}", orderId, e.toString());
        }
    }

    /** "We received your order": sent when a customer checks out their cart. */
    @Async(MailConfig.MAIL_EXECUTOR)
    public void sendOrderPlaced(Long orderId) {
        try {
            OrderData data = loadOrder(orderId);
            if (data == null) {
                log.warn("Order {} not found, order confirmation skipped", orderId);
                return;
            }
            if (isBlank(data.customerEmail())) {
                log.info("Order {}: no customer email, order confirmation skipped", orderId);
                return;
            }
            deliver(buildOrderPlacedMail(data));
        } catch (Exception e) {
            log.warn("Order confirmation for order {} failed: {}", orderId, e.toString());
        }
    }

    /** "Your order is ready / on its way": takeaway and delivery only; dine-in guests are at the table. */
    @Async(MailConfig.MAIL_EXECUTOR)
    public void sendOrderReady(Long orderId) {
        try {
            OrderData data = loadOrder(orderId);
            if (data == null) {
                log.warn("Order {} not found, ready notice skipped", orderId);
                return;
            }
            if (data.isDineIn()) {
                log.debug("Order {} is dine-in, no ready notice", orderId);
                return;
            }
            if (isBlank(data.customerEmail())) {
                log.info("Order {}: no customer email, ready notice skipped", orderId);
                return;
            }
            deliver(buildOrderReadyMail(data));
        } catch (Exception e) {
            log.warn("Ready notice for order {} failed: {}", orderId, e.toString());
        }
    }

    // ---------------------------------------------------------------- delivery

    /** Sends the mail, or only logs it when email is disabled / has no credentials. Never throws. */
    void deliver(Mail mail) {
        if (!enabled || !hasCredentials) {
            log.info("email disabled, would send \"{}\" to {}", mail.subject(), mail.to());
            return;
        }
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(mail.to());
            helper.setSubject(mail.subject());
            helper.setText(mail.text(), mail.html()); // plain-text fallback + HTML
            mailSender.send(message);
            log.info("Sent \"{}\" to {}", mail.subject(), mail.to());
        } catch (Exception e) { // SMTP down, wrong credentials, timeouts...
            log.warn("Could not send \"{}\" to {}: {}", mail.subject(), mail.to(), e.toString());
        }
    }

    // ---------------------------------------------------------------- data loading (fresh, by id)

    BookingData loadBooking(Long reservationId) {
        Reservation r = reservations.findById(reservationId).orElse(null);
        if (r == null) {
            return null;
        }
        String tableNumber = null;
        String area = null;
        List<ReservationTable> links = reservationTables.findByReservationId(r.getId());
        if (!links.isEmpty()) {
            RestaurantTable table = tables.findById(links.get(0).getTableId()).orElse(null);
            if (table != null) {
                tableNumber = table.getTableNumber();
                area = table.getZone();
            }
        }
        return new BookingData(r.getReservationCode(), r.getContactName(), r.getStartTime(),
                r.getPartySize(), area, tableNumber, r.getSpecialRequest());
    }

    ReceiptData loadReceipt(Long orderId) {
        var orders = jdbc.queryForList("""
                SELECT o.order_code, o.subtotal, o.tax_amount, o.total_amount,
                       COALESCE(o.completed_at, o.ordered_at) AS paid_at,
                       u.email, u.full_name
                FROM orders o
                LEFT JOIN users u ON u.id = o.customer_id
                WHERE o.id = ?
                """, orderId);
        if (orders.isEmpty()) {
            return null;
        }
        var o = orders.get(0);

        var pay = jdbc.queryForList("""
                SELECT method, amount, amount_received, change_amount
                FROM payments WHERE order_id = ? ORDER BY id DESC LIMIT 1
                """, orderId);

        String method = pay.isEmpty() ? null : (String) pay.get(0).get("method");
        BigDecimal received = pay.isEmpty() ? null : dec(pay.get(0).get("amount_received"));
        BigDecimal change = pay.isEmpty() ? null : dec(pay.get(0).get("change_amount"));

        return new ReceiptData(
                (String) o.get("order_code"), (String) o.get("email"), (String) o.get("full_name"),
                toOffset(o.get("paid_at")), loadLines(orderId),
                dec(o.get("subtotal")), dec(o.get("tax_amount")),
                dec(o.get("total_amount")), method, received, change);
    }

    OrderData loadOrder(Long orderId) {
        var orders = jdbc.queryForList("""
                SELECT o.order_code, o.order_type, o.subtotal, o.tax_amount, o.total_amount,
                       o.ordered_at, o.note, u.email, u.full_name,
                       od.recipient_name, od.delivery_address
                FROM orders o
                LEFT JOIN users u ON u.id = o.customer_id
                LEFT JOIN order_deliveries od ON od.order_id = o.id
                WHERE o.id = ?
                """, orderId);
        if (orders.isEmpty()) {
            return null;
        }
        Map<String, Object> o = orders.get(0);
        return new OrderData(
                (String) o.get("order_code"), (String) o.get("order_type"),
                (String) o.get("email"), (String) o.get("full_name"),
                toOffset(o.get("ordered_at")), loadLines(orderId),
                dec(o.get("subtotal")), dec(o.get("tax_amount")), dec(o.get("total_amount")),
                (String) o.get("recipient_name"), (String) o.get("delivery_address"), (String) o.get("note"));
    }

    /** The order's dishes, cancelled ones left out. */
    private List<Line> loadLines(Long orderId) {
        return jdbc.query("""
                SELECT COALESCE(m.name, 'Dish') AS dish, oi.quantity, oi.unit_price,
                       COALESCE(oi.line_total, oi.quantity * oi.unit_price) AS line_total
                FROM order_items oi
                LEFT JOIN menu_items m ON m.id = oi.menu_item_id
                WHERE oi.order_id = ? AND COALESCE(oi.kitchen_status, '') <> 'CANCELLED'
                ORDER BY oi.id
                """, (rs, i) -> new Line(rs.getString("dish"), rs.getInt("quantity"),
                money(rs.getBigDecimal("unit_price")), money(rs.getBigDecimal("line_total"))), orderId);
    }

    // ---------------------------------------------------------------- content

    Mail buildBookingMail(String to, BookingData d) {
        var start = d.start().atZoneSameInstant(ZONE);
        String date = start.format(DATE);
        String time = start.format(TIME);
        String subject = "Booking confirmed – " + date + " " + time;
        String where = d.tableNumber() != null
                ? (d.area() != null ? d.area() + ", table " + d.tableNumber() : "table " + d.tableNumber())
                : (d.area() != null ? d.area() : "to be assigned");

        String text = """
                %s – booking confirmed

                Hello %s,
                your table is booked.

                Reference: %s
                Date: %s
                Time: %s
                Guests: %d
                Seating: %s
                %s
                Please arrive within 15 minutes of your booking time; after that we may release the table.
                """.formatted(restaurant, d.name(), d.code(), date, time, d.guests(), where,
                d.note() != null ? "Note: " + d.note() + "\n" : "");

        StringBuilder h = new StringBuilder();
        h.append(pageStart(restaurant + " – booking confirmed"));
        h.append("<p>Hello <strong>").append(esc(d.name())).append("</strong>, your table is booked.</p>");
        h.append("<table style=\"border-collapse:collapse;width:100%\">");
        row(h, "Reference", d.code());
        row(h, "Date", date);
        row(h, "Time", time);
        row(h, "Guests", String.valueOf(d.guests()));
        row(h, "Seating", where);
        if (d.note() != null) {
            row(h, "Note", d.note());
        }
        h.append("</table>");
        note(h, "Please arrive within 15 minutes of your booking time; after that we may release the table.");
        h.append(pageEnd());
        return new Mail(to, subject, text, h.toString());
    }

    Mail buildReceiptMail(String to, ReceiptData d) {
        String subject = "Your receipt – Order " + d.orderCode();
        String paidAt = d.paidAt() != null ? d.paidAt().atZoneSameInstant(ZONE).format(DATE_TIME) : "";

        StringBuilder t = new StringBuilder();
        t.append(restaurant).append(" – receipt\n\n");
        t.append("Order: ").append(d.orderCode()).append('\n');
        if (!paidAt.isEmpty()) {
            t.append("Date: ").append(paidAt).append('\n');
        }
        t.append('\n');
        linesText(t, d.lines());
        t.append("\nSubtotal: ").append(vnd(d.subtotal())).append('\n');
        if (d.tax() != null && d.tax().signum() > 0) {
            t.append("Tax: ").append(vnd(d.tax())).append('\n');
        }
        t.append("Total: ").append(vnd(d.total())).append('\n');
        if (d.method() != null) {
            t.append("Payment: ").append(d.method()).append('\n');
        }
        if (isCash(d) && d.change() != null && d.change().signum() > 0) {
            t.append("Change given: ").append(vnd(d.change())).append('\n');
        }

        StringBuilder h = new StringBuilder();
        h.append(pageStart(restaurant + " – receipt"));
        h.append("<p>Order <strong>").append(esc(d.orderCode())).append("</strong>");
        if (!paidAt.isEmpty()) {
            h.append(" · ").append(esc(paidAt));
        }
        h.append("</p>");
        linesTable(h, d.lines());
        h.append("<p style=\"text-align:right\">Subtotal: ").append(esc(vnd(d.subtotal()))).append("<br>");
        if (d.tax() != null && d.tax().signum() > 0) {
            h.append("Tax: ").append(esc(vnd(d.tax()))).append("<br>");
        }
        h.append("<strong>Total: ").append(esc(vnd(d.total()))).append("</strong>");
        if (d.method() != null) {
            h.append("<br>Payment: ").append(esc(d.method()));
        }
        if (isCash(d) && d.change() != null && d.change().signum() > 0) {
            h.append("<br>Change given: ").append(esc(vnd(d.change())));
        }
        h.append("</p>");
        note(h, "Thank you for dining with us!");
        h.append(pageEnd());
        return new Mail(to, subject, t.toString(), h.toString());
    }

    Mail buildOrderPlacedMail(OrderData d) {
        String subject = "Order received – " + d.orderCode();
        String kind = d.isDelivery() ? "delivery" : "takeaway";
        String orderedAt = d.orderedAt() != null ? d.orderedAt().atZoneSameInstant(ZONE).format(DATE_TIME) : "";
        String next = d.isDelivery()
                ? "We will email you again when your order is on its way."
                : "We will email you again when your order is ready for pickup.";

        StringBuilder t = new StringBuilder();
        t.append(restaurant).append(" – order received\n\n");
        t.append("Hello ").append(nullToEmpty(d.greetingName())).append(",\n");
        t.append("we have received your ").append(kind).append(" order.\n\n");
        t.append("Order: ").append(d.orderCode()).append('\n');
        if (!orderedAt.isEmpty()) {
            t.append("Placed: ").append(orderedAt).append('\n');
        }
        if (d.isDelivery() && d.deliveryAddress() != null) {
            t.append("Deliver to: ").append(d.deliveryAddress()).append('\n');
        }
        if (d.note() != null && !d.note().isBlank()) {
            t.append("Note: ").append(d.note()).append('\n');
        }
        t.append('\n');
        linesText(t, d.lines());
        t.append("\nTotal: ").append(vnd(d.total())).append("\n\n").append(next).append('\n');

        StringBuilder h = new StringBuilder();
        h.append(pageStart(restaurant + " – order received"));
        h.append("<p>Hello <strong>").append(esc(d.greetingName())).append("</strong>, we have received your ")
                .append(kind).append(" order.</p>");
        h.append("<table style=\"border-collapse:collapse;width:100%\">");
        row(h, "Order", d.orderCode());
        if (!orderedAt.isEmpty()) {
            row(h, "Placed", orderedAt);
        }
        if (d.isDelivery() && d.deliveryAddress() != null) {
            row(h, "Deliver to", d.deliveryAddress());
        }
        if (d.note() != null && !d.note().isBlank()) {
            row(h, "Note", d.note());
        }
        h.append("</table><br>");
        linesTable(h, d.lines());
        h.append("<p style=\"text-align:right\"><strong>Total: ").append(esc(vnd(d.total()))).append("</strong></p>");
        note(h, next);
        h.append(pageEnd());
        return new Mail(d.customerEmail().trim(), subject, t.toString(), h.toString());
    }

    Mail buildOrderReadyMail(OrderData d) {
        boolean delivery = d.isDelivery();
        String subject = (delivery ? "Your order is on its way – " : "Your order is ready for pickup – ") + d.orderCode();
        String message = delivery
                ? "your order has left the kitchen and is on its way to you."
                : "your order is ready. Please come to the counter and show this order code.";

        StringBuilder t = new StringBuilder();
        t.append(restaurant).append(delivery ? " – order on its way\n\n" : " – order ready\n\n");
        t.append("Hello ").append(nullToEmpty(d.greetingName())).append(",\n").append(message).append("\n\n");
        t.append("Order: ").append(d.orderCode()).append('\n');
        if (delivery && d.deliveryAddress() != null) {
            t.append("Deliver to: ").append(d.deliveryAddress()).append('\n');
        }
        t.append("Total: ").append(vnd(d.total())).append('\n');

        StringBuilder h = new StringBuilder();
        h.append(pageStart(restaurant + (delivery ? " – order on its way" : " – order ready")));
        h.append("<p>Hello <strong>").append(esc(d.greetingName())).append("</strong>, ")
                .append(esc(message)).append("</p>");
        h.append("<table style=\"border-collapse:collapse;width:100%\">");
        row(h, "Order", d.orderCode());
        if (delivery && d.deliveryAddress() != null) {
            row(h, "Deliver to", d.deliveryAddress());
        }
        row(h, "Total", vnd(d.total()));
        h.append("</table>");
        note(h, "Thank you for ordering from us!");
        h.append(pageEnd());
        return new Mail(d.customerEmail().trim(), subject, t.toString(), h.toString());
    }

    // ---------------------------------------------------------------- helpers

    private static boolean isCash(ReceiptData d) {
        return d.method() != null && d.method().equalsIgnoreCase("CASH");
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private static BigDecimal money(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    /** JDBC may hand back BigDecimal, Double or Long depending on the column type. */
    private static BigDecimal dec(Object v) {
        if (v instanceof BigDecimal b) {
            return b;
        }
        return v instanceof Number n ? new BigDecimal(n.toString()) : BigDecimal.ZERO;
    }

    private static OffsetDateTime toOffset(Object value) {
        if (value instanceof OffsetDateTime o) {
            return o;
        }
        if (value instanceof java.sql.Timestamp ts) {
            return ts.toInstant().atZone(ZONE).toOffsetDateTime();
        }
        if (value instanceof java.time.LocalDateTime ldt) {
            return ldt.atZone(ZONE).toOffsetDateTime();
        }
        return null;
    }
}
