package org.example.backend;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.util.HtmlUtils;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;

@Controller
public class AppErrorController implements ErrorController {

    @RequestMapping("/error")
    public ResponseEntity<?> handleError(HttpServletRequest request) {
        int status = resolveStatus(request);
        String path = resolvePath(request);
        String rawMessage = (String) request.getAttribute(RequestDispatcher.ERROR_MESSAGE);

        if (isApiRequest(request, path)) {
            String message = (rawMessage != null && !rawMessage.isBlank())
                    ? rawMessage
                    : defaultReason(status);
            return ResponseEntity.status(status)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(buildErrorJson(status, message, path));
        }

        if (status == HttpStatus.UNAUTHORIZED.value()) {
            return ResponseEntity.status(HttpStatus.FOUND)
                    .header(HttpHeaders.LOCATION, "/?login=1")
                    .build();
        }

        String title = defaultTitle(status);
        String reason = (rawMessage != null && !rawMessage.isBlank() && status != HttpStatus.NOT_FOUND.value())
                ? rawMessage
                : defaultReason(status);

        return ResponseEntity.status(status)
                .contentType(new MediaType(MediaType.TEXT_HTML, java.nio.charset.StandardCharsets.UTF_8))
                .body(renderErrorHtml(status, title, reason, path));
    }

    public static Map<String, Object> buildErrorJson(int status, String message, String path) {
        HttpStatus resolved = HttpStatus.resolve(status);
        String code = resolved != null ? resolved.name() : "ERROR_" + status;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("message", message);
        body.put("fieldErrors", Map.of());
        body.put("path", path);
        body.put("timestamp", OffsetDateTime.now(ZoneOffset.UTC).toString());
        return body;
    }

    public static boolean isApiRequest(HttpServletRequest request, String path) {
        if (path != null && (path.startsWith("/api/") || path.equals("/api"))) {
            return true;
        }
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        return accept != null && accept.contains(MediaType.APPLICATION_JSON_VALUE)
                && !accept.contains(MediaType.TEXT_HTML_VALUE);
    }

    private int resolveStatus(HttpServletRequest request) {
        Object code = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        if (code instanceof Integer i) return i;
        if (code != null) {
            try {
                return Integer.parseInt(code.toString());
            } catch (NumberFormatException ignored) {
            }
        }
        return HttpStatus.INTERNAL_SERVER_ERROR.value();
    }

    private String resolvePath(HttpServletRequest request) {
        Object uri = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        return uri != null ? uri.toString() : request.getRequestURI();
    }

    private static String defaultTitle(int status) {
        return switch (status) {
            case 403 -> "Access Denied";
            case 404 -> "Page Not Found";
            case 405 -> "Method Not Allowed";
            default -> status >= 500 ? "Server Error" : "Request Error";
        };
    }

    private static String defaultReason(int status) {
        return switch (status) {
            case 401 -> "Please log in to continue.";
            case 403 -> "You do not have permission to view this page.";
            case 404 -> "The page you are looking for doesn't exist or has been moved.";
            case 405 -> "This request method is not supported for this endpoint.";
            default -> status >= 500
                    ? "An unexpected server error occurred. Please try again later."
                    : "The request could not be completed.";
        };
    }

    private static String renderErrorHtml(int status, String title, String reason, String path) {
        String safeTitle = HtmlUtils.htmlEscape(title);
        String safeReason = HtmlUtils.htmlEscape(reason);
        String safePath = HtmlUtils.htmlEscape(path != null ? path : "/");
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <title>%d - %s</title>
                  <style>
                    body { margin: 0; font-family: system-ui, -apple-system, sans-serif; background: #faf7f2; color: #2b2118; display: grid; place-items: center; min-height: 100vh; padding: 24px; }
                    .card { max-width: 480px; width: 100%%; background: #fff; border: 1px solid #e6dfd5; border-radius: 16px; padding: 36px 32px; box-shadow: 0 10px 30px rgba(43,33,24,0.08); text-align: center; }
                    .code { font-size: 3.5rem; font-weight: 800; color: #b83b2b; line-height: 1; margin: 0 0 8px; }
                    h1 { font-size: 1.4rem; margin: 0 0 12px; }
                    p { color: #6b5e53; margin: 0 0 18px; line-height: 1.5; }
                    .path { font-family: ui-monospace, monospace; font-size: 0.85rem; background: #f4efe8; padding: 6px 10px; border-radius: 6px; display: inline-block; margin-bottom: 24px; word-break: break-all; }
                    .btn { display: inline-block; background: #2b6a47; color: #fff; text-decoration: none; padding: 10px 20px; border-radius: 8px; font-weight: 600; }
                    .btn:hover { background: #225438; }
                  </style>
                </head>
                <body>
                  <main class="card">
                    <p class="code">%d</p>
                    <h1>%s</h1>
                    <p>%s</p>
                    <div class="path">%s</div><br/>
                    <a class="btn" href="/">Back to Home</a>
                  </main>
                </body>
                </html>
                """.formatted(status, safeTitle, status, safeTitle, safeReason, safePath);
    }
}
