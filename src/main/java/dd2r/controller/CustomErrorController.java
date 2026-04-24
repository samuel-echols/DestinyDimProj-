package dd2r.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Controller
public class CustomErrorController implements ErrorController {

    @RequestMapping("/error")
    public String handleError(HttpServletRequest request, Model model) {
        // Get error attributes
        Object status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        Object errorMessage = request.getAttribute(RequestDispatcher.ERROR_MESSAGE);
        Object exception = request.getAttribute(RequestDispatcher.ERROR_EXCEPTION);
        Object requestUri = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);

        // Add status code
        if (status != null) {
            Integer statusCode = Integer.valueOf(status.toString());
            model.addAttribute("status", statusCode);
            model.addAttribute("error", getErrorName(statusCode));
        } else {
            model.addAttribute("status", 500);
            model.addAttribute("error", "Internal Server Error");
        }

        // Add error message
        if (errorMessage != null && !errorMessage.toString().isEmpty()) {
            model.addAttribute("message", errorMessage.toString());
        } else if (exception != null) {
            Throwable throwable = (Throwable) exception;
            model.addAttribute("message", throwable.getMessage() != null ?
                throwable.getMessage() : throwable.getClass().getSimpleName());
        } else {
            model.addAttribute("message", "An unexpected error occurred. Please try again.");
        }

        // Add request path
        if (requestUri != null) {
            model.addAttribute("path", requestUri.toString());
        }

        // Add timestamp
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        model.addAttribute("timestamp", timestamp);

        return "error";
    }

    private String getErrorName(int statusCode) {
        return switch (statusCode) {
            case 400 -> "Bad Request";
            case 401 -> "Unauthorized";
            case 403 -> "Forbidden";
            case 404 -> "Not Found";
            case 405 -> "Method Not Allowed";
            case 500 -> "Internal Server Error";
            case 502 -> "Bad Gateway";
            case 503 -> "Service Unavailable";
            default -> "Error";
        };
    }
}
