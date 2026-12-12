package com.smarthr.common.error;

import java.time.OffsetDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest req) {
        List<ErrorResponse.FieldError> details = ex.getBindingResult().getAllErrors().stream()
                .map(e -> new ErrorResponse.FieldError(
                        e instanceof org.springframework.validation.FieldError fe ? fe.getField() : e.getObjectName(),
                        e.getDefaultMessage()))
                .toList();
        return build(HttpStatus.BAD_REQUEST, "Validation failed", req, details);
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MissingRequestHeaderException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            MaxUploadSizeExceededException.class})
    public ResponseEntity<ErrorResponse> handleBadRequest(Exception ex, HttpServletRequest req) {
        HttpStatus status = ex instanceof MaxUploadSizeExceededException
                ? HttpStatus.PAYLOAD_TOO_LARGE
                : HttpStatus.BAD_REQUEST;
        String message = ex instanceof MaxUploadSizeExceededException
                ? "File size must not exceed 5 MB"
                : ex.getMessage();
        return build(status, message, req, List.of());
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> handleStatus(ResponseStatusException ex, HttpServletRequest req) {
        return build(ex.getStatusCode(), ex.getReason(), req, List.of());
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleOptimisticLock(OptimisticLockingFailureException ex,
            HttpServletRequest req) {
        return build(HttpStatus.CONFLICT, "The resource was modified concurrently, please retry", req, List.of());
    }

    /**
     * Vi phạm ràng buộc DB (trùng khóa, chuỗi quá dài so với cột...): lỗi do dữ liệu gửi lên, không phải lỗi
     * máy chủ. Trước đây thành 500. Không trả chi tiết SQL cho client, chỉ ghi log.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex,
            HttpServletRequest req) {
        log.warn("Vi phạm ràng buộc dữ liệu tại {}: {}", req.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return build(HttpStatus.CONFLICT, "The data conflicts with existing data or violates a constraint", req,
                List.of());
    }

    /**
     * Lỗi chuẩn của Spring MVC đã tự mang status: không có route (404), sai method (405),
     * sai Content-Type (415)... Trước đây rơi vào handler chung và thành 500.
     */
    ResponseEntity<ErrorResponse> handleSpringError(org.springframework.web.ErrorResponse er, Exception ex,
            HttpServletRequest req) {
        HttpStatusCode status = er.getStatusCode();
        String detail = er.getBody().getDetail();
        return build(status, detail != null ? detail : ex.getMessage(), req, List.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex, HttpServletRequest req) {
        if (ex instanceof org.springframework.web.ErrorResponse er) {
            return handleSpringError(er, ex, req);
        }
        HttpStatus mapped = mapByClassName(ex);
        if (mapped != null) {
            log.debug("{} on {}: {}", mapped.value(), req.getRequestURI(), ex.getMessage());
            String message = switch (mapped) {
                case FORBIDDEN -> "Access denied";
                case UNAUTHORIZED -> "Authentication required";
                default -> ex.getMessage();
            };
            return build(mapped, message, req, List.of());
        }
        log.error("Unhandled exception on {}", req.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error", req, List.of());
    }

    /**
     * common-lib không phụ thuộc Spring Security / Spring Data, nên nhận diện các exception đó theo tên lớp
     * (cả lớp cha) để service nào có chúng trên classpath cũng trả đúng mã lỗi.
     */
    static HttpStatus mapByClassName(Throwable ex) {
        for (Class<?> c = ex.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            switch (c.getName()) {
                case "org.springframework.security.access.AccessDeniedException":
                case "org.springframework.security.authorization.AuthorizationDeniedException":
                    return HttpStatus.FORBIDDEN;
                case "org.springframework.security.core.AuthenticationException":
                    return HttpStatus.UNAUTHORIZED;
                // sort/filter theo thuộc tính không tồn tại, ví dụ ?sort=khongCo,asc
                case "org.springframework.data.mapping.PropertyReferenceException":
                case "org.springframework.data.mapping.PropertyPathException":
                    return HttpStatus.BAD_REQUEST;
                default:
                    break;
            }
        }
        return null;
    }

    private ResponseEntity<ErrorResponse> build(HttpStatusCode status, String message, HttpServletRequest req,
            List<ErrorResponse.FieldError> details) {
        String error = status instanceof HttpStatus hs ? hs.getReasonPhrase() : String.valueOf(status.value());
        ErrorResponse body = new ErrorResponse(OffsetDateTime.now(), status.value(), error, message,
                req.getRequestURI(), details);
        return ResponseEntity.status(status).body(body);
    }
}
