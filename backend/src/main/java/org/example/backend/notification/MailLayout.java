package org.example.backend.notification;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import org.example.backend.notification.EmailService.Line;
import org.springframework.web.util.HtmlUtils;

/** Shared building blocks for every mail: page frame, label rows, dish table, money. */
final class MailLayout {

    private MailLayout() {}

    static String pageStart(String title) {
        return "<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"UTF-8\"><title>" + esc(title)
                + "</title></head><body style=\"font-family:Arial,sans-serif;color:#1f1b16;max-width:560px;margin:0 auto;padding:16px\">"
                + "<h2 style=\"margin:0 0 12px\">" + esc(title) + "</h2>";
    }

    static String pageEnd() {
        return "</body></html>";
    }

    static void row(StringBuilder h, String label, String value) {
        h.append("<tr><td style=\"padding:4px 8px 4px 0;color:#6b645b\">").append(esc(label))
                .append("</td><td style=\"padding:4px 0\"><strong>").append(esc(value)).append("</strong></td></tr>");
    }

    static void note(StringBuilder h, String text) {
        h.append("<p style=\"color:#6b645b\">").append(esc(text)).append("</p>");
    }

    /** Dish / Qty / Price / Total table in HTML. */
    static void linesTable(StringBuilder h, List<Line> lines) {
        h.append("<table style=\"border-collapse:collapse;width:100%\">")
                .append("<tr style=\"text-align:left;border-bottom:1px solid #ddd\">")
                .append("<th>Dish</th><th style=\"text-align:right\">Qty</th>")
                .append("<th style=\"text-align:right\">Price</th><th style=\"text-align:right\">Total</th></tr>");
        for (Line l : lines) {
            h.append("<tr><td>").append(esc(l.dish())).append("</td><td style=\"text-align:right\">")
                    .append(l.qty()).append("</td><td style=\"text-align:right\">").append(esc(vnd(l.unitPrice())))
                    .append("</td><td style=\"text-align:right\">").append(esc(vnd(l.lineTotal())))
                    .append("</td></tr>");
        }
        h.append("</table>");
    }

    /** One "Dish x 2  65.000 ₫  =  130.000 ₫" line per dish, for the plain-text part. */
    static void linesText(StringBuilder t, List<Line> lines) {
        for (Line l : lines) {
            t.append(l.dish()).append(" x ").append(l.qty()).append("  ")
                    .append(vnd(l.unitPrice())).append("  =  ").append(vnd(l.lineTotal())).append('\n');
        }
    }

    /** Every user-supplied value goes through here before it enters HTML. */
    static String esc(String s) {
        return s == null ? "" : HtmlUtils.htmlEscape(s);
    }

    static String vnd(BigDecimal amount) {
        BigDecimal v = amount == null ? BigDecimal.ZERO : amount;
        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.of("vi", "VN"));
        return nf.format(v.setScale(0, RoundingMode.HALF_UP)) + " ₫";
    }
}
