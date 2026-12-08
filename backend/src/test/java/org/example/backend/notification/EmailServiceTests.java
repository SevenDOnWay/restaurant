package org.example.backend.notification;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.example.backend.booking.repository.ReservationRepository;
import org.example.backend.booking.repository.ReservationTableRepository;
import org.example.backend.booking.repository.RestaurantTableRepository;
import org.example.backend.notification.EmailService.BookingData;
import org.example.backend.notification.EmailService.Line;
import org.example.backend.notification.EmailService.Mail;
import org.example.backend.notification.EmailService.OrderData;
import org.example.backend.notification.EmailService.ReceiptData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

/** Pure unit tests: no Spring context, no database, no SMTP. */
class EmailServiceTests {

    private final JavaMailSender mailSender = mock(JavaMailSender.class);

    @BeforeEach
    void setUp() {
        when(mailSender.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
    }

    private EmailService service(boolean enabled, String username) {
        return spy(new EmailService(mailSender, mock(JdbcTemplate.class), mock(ReservationRepository.class),
                mock(ReservationTableRepository.class), mock(RestaurantTableRepository.class),
                enabled, username, "no-reply@restaurant.local", "Happy Bites"));
    }

    private static BookingData booking(String note) {
        // 12:00 UTC = 19:00 in Asia/Ho_Chi_Minh
        return new BookingData("RSV-20261210-0001", "Thanh", OffsetDateTime.of(2026, 12, 10, 12, 0, 0, 0, ZoneOffset.UTC),
                4, "INDOOR", "T05", note);
    }

    private static ReceiptData receipt(String email, String method, BigDecimal change) {
        return new ReceiptData("ORD-1001", email, "Thanh", OffsetDateTime.of(2026, 12, 10, 12, 0, 0, 0, ZoneOffset.UTC),
                List.of(new Line("Pho bo", 2, new BigDecimal("65000"), new BigDecimal("130000")),
                        new Line("Tra da", 1, new BigDecimal("10000"), new BigDecimal("10000"))),
                new BigDecimal("140000"), new BigDecimal("0"), new BigDecimal("140000"),
                method, new BigDecimal("200000"), change);
    }

    private static OrderData order(String type, String email) {
        return new OrderData("ORD-20261210-0007", type, email, "Thanh", OffsetDateTime.of(2026, 12, 10, 5, 30, 0, 0, ZoneOffset.UTC),
                List.of(new Line("Banh mi", 2, new BigDecimal("30000"), new BigDecimal("60000"))),
                new BigDecimal("60000"), new BigDecimal("4800"), new BigDecimal("64800"),
                "DELIVERY".equals(type) ? "Lan" : null, "DELIVERY".equals(type) ? "12 Le Loi, Q1" : null, "No chili");
    }

    private String sentTo(ArgumentCaptor<MimeMessage> sent) throws Exception {
        return sent.getValue().getRecipients(Message.RecipientType.TO)[0].toString();
    }

    // ---- content

    @Test
    void bookingMailHasSubjectRecipientAndGuestCount() {
        Mail mail = service(true, "user").buildBookingMail("a@x.com", booking(null));
        assertEquals("a@x.com", mail.to());
        assertTrue(mail.subject().contains("Booking confirmed"));
        assertTrue(mail.subject().contains("10/12/2026 19:00"), mail.subject()); // restaurant time zone
        assertTrue(mail.html().contains("<strong>4</strong>"), "guest count in HTML");
        assertTrue(mail.text().contains("Guests: 4"), "plain-text fallback");
        assertTrue(mail.text().contains("RSV-20261210-0001"));
    }

    @Test
    void receiptMailHasOrderCodeLinesAndTotals() {
        Mail mail = service(true, "user").buildReceiptMail("a@x.com", receipt("a@x.com", "CASH", new BigDecimal("60000")));
        assertEquals("Your receipt – Order ORD-1001", mail.subject());
        assertTrue(mail.html().contains("ORD-1001"));
        assertTrue(mail.html().contains("Pho bo"));
        assertTrue(mail.html().contains("140.000 ₫"), "total formatted in VND");
        assertTrue(mail.html().contains("Change given: 60.000 ₫"));
        assertTrue(mail.text().contains("Total: 140.000 ₫"));
    }

    @Test
    void noChangeLineForCardPayments() {
        Mail mail = service(true, "user").buildReceiptMail("a@x.com", receipt("a@x.com", "CARD", BigDecimal.ZERO));
        assertFalse(mail.html().contains("Change given"));
        assertFalse(mail.text().contains("Change given"));
    }

    @Test
    void userTextIsHtmlEscaped() {
        Mail mail = service(true, "user").buildBookingMail("a@x.com", booking("<script>alert(1)</script>"));
        assertFalse(mail.html().contains("<script>"), "raw script tag must not appear in HTML");
        assertTrue(mail.html().contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
    }

    // ---- sending rules

    @Test
    void bookingConfirmationIsSent() throws Exception {
        EmailService svc = service(true, "user");
        doReturn(booking("window")).when(svc).loadBooking(7L);

        svc.sendBookingConfirmation(7L, "a@x.com");

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        assertEquals("a@x.com", sent.getValue().getRecipients(Message.RecipientType.TO)[0].toString());
        assertTrue(sent.getValue().getSubject().contains("10/12/2026"));
    }

    @Test
    void bookingWithoutEmailSendsNothing() {
        EmailService svc = service(true, "user");
        svc.sendBookingConfirmation(7L, null);
        svc.sendBookingConfirmation(7L, "  ");
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void receiptIsSentForCustomerOrder() throws Exception {
        EmailService svc = service(true, "user");
        doReturn(receipt("c@x.com", "CASH", new BigDecimal("60000"))).when(svc).loadReceipt(1L);

        svc.sendOrderReceipt(1L, null);

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        assertEquals("c@x.com", sent.getValue().getRecipients(Message.RecipientType.TO)[0].toString());
        assertTrue(sent.getValue().getSubject().contains("ORD-1001"));
    }

    @Test
    void walkInOrderSendsNothing() {
        EmailService svc = service(true, "user");
        doReturn(receipt(null, "CASH", BigDecimal.ZERO)).when(svc).loadReceipt(1L);
        svc.sendOrderReceipt(1L, null);
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void smtpFailureNeverReachesTheCaller() {
        EmailService svc = service(true, "user");
        doReturn(booking(null)).when(svc).loadBooking(7L);
        doThrow(new MailSendException("SMTP down")).when(mailSender).send(any(MimeMessage.class));

        assertDoesNotThrow(() -> svc.sendBookingConfirmation(7L, "a@x.com"));
    }

    @Test
    void databaseFailureNeverReachesTheCaller() {
        EmailService svc = service(true, "user");
        doThrow(new IllegalStateException("db down")).when(svc).loadReceipt(1L);
        assertDoesNotThrow(() -> svc.sendOrderReceipt(1L, null));
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void disabledOrCredentialLessMailOnlyLogs() {
        for (EmailService svc : List.of(service(false, "user"), service(true, ""))) {
            doReturn(booking(null)).when(svc).loadBooking(7L);
            assertDoesNotThrow(() -> svc.sendBookingConfirmation(7L, "a@x.com"));
        }
        verify(mailSender, never()).send(any(MimeMessage.class));
        verify(mailSender, never()).createMimeMessage();
    }

    // ---- receipt address typed at the till

    @Test
    void receiptGoesToTypedAddressBeforeAccountAddress() throws Exception {
        EmailService svc = service(true, "user");
        doReturn(receipt("account@x.com", "CARD", BigDecimal.ZERO)).when(svc).loadReceipt(1L);

        svc.sendOrderReceipt(1L, "  walkin@x.com ");

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        assertEquals("walkin@x.com", sentTo(sent));
    }

    @Test
    void walkInOrderWithTypedAddressGetsReceipt() throws Exception {
        EmailService svc = service(true, "user");
        doReturn(receipt(null, "CASH", BigDecimal.ZERO)).when(svc).loadReceipt(1L);

        svc.sendOrderReceipt(1L, "walkin@x.com");

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        assertEquals("walkin@x.com", sentTo(sent));
    }

    // ---- order received (checkout)

    @Test
    void deliveryOrderPlacedMailHasAddressLinesAndTotal() {
        Mail mail = service(true, "user").buildOrderPlacedMail(order("DELIVERY", "c@x.com"));
        assertEquals("c@x.com", mail.to());
        assertEquals("Order received – ORD-20261210-0007", mail.subject());
        assertTrue(mail.html().contains("Lan"), "greets the recipient");
        assertTrue(mail.html().contains("12 Le Loi, Q1"));
        assertTrue(mail.html().contains("Banh mi"));
        assertTrue(mail.html().contains("64.800 ₫"));
        assertTrue(mail.text().contains("10/12/2026 12:30"), mail.text()); // restaurant time zone
        assertTrue(mail.text().contains("on its way"));
    }

    @Test
    void takeawayOrderPlacedMailMentionsPickup() {
        Mail mail = service(true, "user").buildOrderPlacedMail(order("TAKEAWAY", "c@x.com"));
        assertTrue(mail.text().contains("takeaway order"));
        assertTrue(mail.text().contains("ready for pickup"));
        assertFalse(mail.text().contains("Deliver to"));
    }

    @Test
    void orderPlacedIsSentToTheCustomer() throws Exception {
        EmailService svc = service(true, "user");
        doReturn(order("TAKEAWAY", "c@x.com")).when(svc).loadOrder(9L);

        svc.sendOrderPlaced(9L);

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        assertEquals("c@x.com", sentTo(sent));
    }

    @Test
    void orderPlacedWithoutEmailSendsNothing() {
        EmailService svc = service(true, "user");
        doReturn(order("TAKEAWAY", null)).when(svc).loadOrder(9L);
        svc.sendOrderPlaced(9L);
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    // ---- order ready

    @Test
    void readyMailSubjectDependsOnOrderType() {
        EmailService svc = service(true, "user");
        assertEquals("Your order is ready for pickup – ORD-20261210-0007",
                svc.buildOrderReadyMail(order("TAKEAWAY", "c@x.com")).subject());
        Mail delivery = svc.buildOrderReadyMail(order("DELIVERY", "c@x.com"));
        assertEquals("Your order is on its way – ORD-20261210-0007", delivery.subject());
        assertTrue(delivery.html().contains("12 Le Loi, Q1"));
    }

    @Test
    void readyNoticeIsSentForTakeaway() throws Exception {
        EmailService svc = service(true, "user");
        doReturn(order("TAKEAWAY", "c@x.com")).when(svc).loadOrder(9L);

        svc.sendOrderReady(9L);

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        assertTrue(sent.getValue().getSubject().contains("ready for pickup"));
    }

    @Test
    void dineInOrderGetsNoReadyNotice() {
        EmailService svc = service(true, "user");
        doReturn(order("DINE_IN", "c@x.com")).when(svc).loadOrder(9L);
        svc.sendOrderReady(9L);
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void newMailsNeverThrowWhenTheDatabaseFails() {
        EmailService svc = service(true, "user");
        doThrow(new IllegalStateException("db down")).when(svc).loadOrder(9L);
        assertDoesNotThrow(() -> svc.sendOrderPlaced(9L));
        assertDoesNotThrow(() -> svc.sendOrderReady(9L));
        verify(mailSender, never()).send(any(MimeMessage.class));
    }
}
