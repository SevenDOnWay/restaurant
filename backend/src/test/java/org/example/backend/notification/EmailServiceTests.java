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
        Mail mail = service(true, "user").buildReceiptMail(receipt("a@x.com", "CASH", new BigDecimal("60000")));
        assertEquals("Your receipt – Order ORD-1001", mail.subject());
        assertTrue(mail.html().contains("ORD-1001"));
        assertTrue(mail.html().contains("Pho bo"));
        assertTrue(mail.html().contains("140.000 ₫"), "total formatted in VND");
        assertTrue(mail.html().contains("Change given: 60.000 ₫"));
        assertTrue(mail.text().contains("Total: 140.000 ₫"));
    }

    @Test
    void noChangeLineForCardPayments() {
        Mail mail = service(true, "user").buildReceiptMail(receipt("a@x.com", "CARD", BigDecimal.ZERO));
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

        svc.sendOrderReceipt(1L);

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        assertEquals("c@x.com", sent.getValue().getRecipients(Message.RecipientType.TO)[0].toString());
        assertTrue(sent.getValue().getSubject().contains("ORD-1001"));
    }

    @Test
    void walkInOrderSendsNothing() {
        EmailService svc = service(true, "user");
        doReturn(receipt(null, "CASH", BigDecimal.ZERO)).when(svc).loadReceipt(1L);
        svc.sendOrderReceipt(1L);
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
        assertDoesNotThrow(() -> svc.sendOrderReceipt(1L));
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
}
