package org.example.backend.notification;

import jakarta.mail.internet.MimeMessage;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
import org.springframework.web.util.HtmlUtils;

/**
 * Sends the order receipt and the booking confirmation.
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

    // ---------------------------------------------------------------- public API

    @Async(MailConfig.MAIL_EXECUTOR)
    public void sendBookingConfirmation(Long reservationId, String toEmail) {
        try {
            if (toEmail == null || toEmail.isBlank()) {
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

    @Async(MailConfig.MAIL_EXECUTOR)
    public void sendOrderReceipt(Long orderId) {
        try {
            ReceiptData data = loadReceipt(orderId);
            if (data == null) {
                log.warn("Order {} not found, receipt skipped", orderId);
                return;
            }
            if (data.customerEmail() == null || data.customerEmail().isBlank()) {
                log.info("Order {}: walk-in order without a customer email, receipt skipped", orderId);
                return;
            }
            deliver(buildReceiptMail(data));
        } catch (Exception e) {
            log.warn("Receipt for order {} failed: {}", orderId, e.toString());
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

        List<Line> lines = new ArrayList<>(jdbc.query("""
                SELECT COALESCE(m.name, 'Dish') AS dish, oi.quantity, oi.unit_price,
                       COALESCE(oi.line_total, oi.quantity * oi.unit_price) AS line_total
                FROM order_items oi
                LEFT JOIN menu_items m ON m.id = oi.menu_item_id
                WHERE oi.order_id = ?
                ORDER BY oi.id
                """, (rs, i) -> new Line(rs.getString("dish"), rs.getInt("quantity"),
                money(rs.getBigDecimal("unit_price")), money(rs.getBigDecimal("line_total"))), orderId));

        var pay = jdbc.queryForList("""
                SELECT method, amount, amount_received, change_amount
                FROM payments WHERE order_id = ? ORDER BY id DESC LIMIT 1
                """, orderId);

        String method = pay.isEmpty() ? null : (String) pay.get(0).get("method");
        BigDecimal received = pay.isEmpty() ? null : dec(pay.get(0).get("amount_received"));
        BigDecimal change = pay.isEmpty() ? null : dec(pay.get(0).get("change_amount"));

        Object paidAt = o.get("paid_at");
        return new ReceiptData(
                (String) o.get("order_code"), (String) o.get("email"), (String) o.get("full_name"),
                toOffset(paidAt), lines,
                dec(o.get("subtotal")), dec(o.get("tax_amount")),
                dec(o.get("total_amount")), method, received, change);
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
        h.append("<p style=\"color:#6b645b\">Please arrive within 15 minutes of your booking time; ")
                .append("after that we may release the table.</p>");
        h.append(pageEnd());
        return new Mail(to, subject, text, h.toString());
    }

    Mail buildReceiptMail(ReceiptData d) {
        String subject = "Your receipt – Order " + d.orderCode();
        String paidAt = d.paidAt() != null ? d.paidAt().atZoneSameInstant(ZONE).format(DATE_TIME) : "";

        StringBuilder t = new StringBuilder();
        t.append(restaurant).append(" – receipt\n\n");
        t.append("Order: ").append(d.orderCode()).append('\n');
        if (!paidAt.isEmpty()) {
            t.append("Date: ").append(paidAt).append('\n');
        }
        t.append('\n');
        for (Line l : d.lines()) {
            t.append(l.dish()).append(" x ").append(l.qty()).append("  ")
                    .append(vnd(l.unitPrice())).append("  =  ").append(vnd(l.lineTotal())).append('\n');
        }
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
        h.append("<table style=\"border-collapse:collapse;width:100%\">")
                .append("<tr style=\"text-align:left;border-bottom:1px solid #ddd\">")
                .append("<th>Dish</th><th style=\"text-align:right\">Qty</th>")
                .append("<th style=\"text-align:right\">Price</th><th style=\"text-align:right\">Total</th></tr>");
        for (Line l : d.lines()) {
            h.append("<tr><td>").append(esc(l.dish())).append("</td><td style=\"text-align:right\">")
                    .append(l.qty()).append("</td><td style=\"text-align:right\">").append(esc(vnd(l.unitPrice())))
                    .append("</td><td style=\"text-align:right\">").append(esc(vnd(l.lineTotal())))
                    .append("</td></tr>");
        }
        h.append("</table>");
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
        h.append("</p>").append("<p style=\"color:#6b645b\">Thank you for dining with us!</p>").append(pageEnd());
        return new Mail(d.customerEmail().trim(), subject, t.toString(), h.toString());
    }

    // ---------------------------------------------------------------- helpers

    private static boolean isCash(ReceiptData d) {
        return d.method() != null && d.method().equalsIgnoreCase("CASH");
    }

    private String pageStart(String title) {
        return "<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"UTF-8\"><title>" + esc(title)
                + "</title></head><body style=\"font-family:Arial,sans-serif;color:#1f1b16;max-width:560px;margin:0 auto;padding:16px\">"
                + "<h2 style=\"margin:0 0 12px\">" + esc(title) + "</h2>";
    }

    private static String pageEnd() {
        return "</body></html>";
    }

    private static void row(StringBuilder h, String label, String value) {
        h.append("<tr><td style=\"padding:4px 8px 4px 0;color:#6b645b\">").append(esc(label))
                .append("</td><td style=\"padding:4px 0\"><strong>").append(esc(value)).append("</strong></td></tr>");
    }

    /** Every user-supplied value goes through here before it enters HTML. */
    static String esc(String s) {
        return s == null ? "" : HtmlUtils.htmlEscape(s);
    }

    static String vnd(BigDecimal amount) {
        BigDecimal v = amount == null ? BigDecimal.ZERO : amount;
        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.of("vi", "VN"));
        return nf.format(v.setScale(0, java.math.RoundingMode.HALF_UP)) + " ₫";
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
