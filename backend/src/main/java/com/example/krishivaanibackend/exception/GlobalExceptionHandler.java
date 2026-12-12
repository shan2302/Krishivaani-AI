package com.example.krishivaanibackend.exception;
import com.example.krishivaanibackend.dto.ErrorResponseDTO;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.RestClientException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.List;
import java.util.stream.Collectors;
/**
 * Centralised exception → JSON error response mapping.
 * Every controller in the app is covered automatically.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    // ── 400: Bean Validation failures (@Valid) ─────────────────────────────────
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponseDTO> handleValidation(
            MethodArgumentNotValidException ex,
            HttpServletRequest request) {
        List<String> details = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.toList());
        ErrorResponseDTO body = new ErrorResponseDTO(
                400, "Bad Request",
                "Validation failed. Check 'details' for field errors.",
                details, request.getRequestURI());
        return ResponseEntity.badRequest().body(body);
    }
    // ── 400: Wrong path variable type (e.g. /questions/abc instead of a number)
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponseDTO> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex,
            HttpServletRequest request) {
        Class<?> requiredType = ex.getRequiredType();
        String expected = requiredType != null ? requiredType.getSimpleName() : "valid value";
        String detail = "Parameter '" + ex.getName() + "' should be of type " + expected;
        ErrorResponseDTO body = new ErrorResponseDTO(
                400, "Bad Request", "Invalid parameter type",
                List.of(detail), request.getRequestURI());
        return ResponseEntity.badRequest().body(body);
    }
    // ── 400: Missing params/multipart parts or malformed JSON ──────────────────
    @ExceptionHandler({
            MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class,
            HttpMessageNotReadableException.class
    })
    public ResponseEntity<ErrorResponseDTO> handleBadRequestInput(
            Exception ex,
            HttpServletRequest request) {
        ErrorResponseDTO body = new ErrorResponseDTO(
                400, "Bad Request", "Malformed request or missing required parameter.",
                List.of(ex.getMessage() != null ? ex.getMessage() : "Invalid request payload"),
                request.getRequestURI());
        return ResponseEntity.badRequest().body(body);
    }
    // ── 400: Invalid argument (e.g. blank search query) ──────────────────────
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponseDTO> handleIllegalArgument(
            IllegalArgumentException ex,
            HttpServletRequest request) {
        ErrorResponseDTO body = new ErrorResponseDTO(
                400, "Bad Request", ex.getMessage(),
                List.of(), request.getRequestURI());
        return ResponseEntity.badRequest().body(body);
    }
    // ── 401: Invalid login credentials or authentication failure ──────────────
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponseDTO> handleAuthenticationException(
            AuthenticationException ex,
            HttpServletRequest request) {
        ErrorResponseDTO body = new ErrorResponseDTO(
                401, "Unauthorized", "Invalid email or password.",
                List.of(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(body);
    }
    // ── 403: Forbidden access ─────────────────────────────────────────────────
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponseDTO> handleAccessDenied(
            AccessDeniedException ex,
            HttpServletRequest request) {
        ErrorResponseDTO body = new ErrorResponseDTO(
                403, "Forbidden", "You do not have permission to access this resource.",
                List.of(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }
    // ── 404: Resource not found ────────────────────────────────────────────────
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponseDTO> handleNotFound(
            ResourceNotFoundException ex,
            HttpServletRequest request) {
        ErrorResponseDTO body = new ErrorResponseDTO(
                404, "Not Found", ex.getMessage(),
                List.of(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }
    // ── 405: Method not allowed ───────────────────────────────────────────────
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponseDTO> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException ex,
            HttpServletRequest request) {
        ErrorResponseDTO body = new ErrorResponseDTO(
                405, "Method Not Allowed", ex.getMessage(),
                List.of(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(body);
    }
    // ── 415: Unsupported Media Type ──────────────────────────────────────────
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponseDTO> handleUnsupportedMediaType(
            HttpMediaTypeNotSupportedException ex,
            HttpServletRequest request) {
        ErrorResponseDTO body = new ErrorResponseDTO(
                415, "Unsupported Media Type", ex.getMessage(),
                List.of(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).body(body);
    }
    // ── 422: Document parsing / embedding / vector store failure ───────────────
    @ExceptionHandler(KnowledgeIngestionException.class)
    public ResponseEntity<ErrorResponseDTO> handleKnowledgeIngestion(
            KnowledgeIngestionException ex,
            HttpServletRequest request) {
        ErrorResponseDTO body = new ErrorResponseDTO(
                422, "Unprocessable Entity", ex.getMessage(),
                List.of(), request.getRequestURI());
        return ResponseEntity.status(422).body(body);
    }
    // ── 413: Audio file too large ──────────────────────────────────────────────
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponseDTO> handleFileTooLarge(
            MaxUploadSizeExceededException ex,
            HttpServletRequest request) {
        ErrorResponseDTO body = new ErrorResponseDTO(
                413, "Payload Too Large",
                "Uploaded file exceeds the maximum allowed size (25 MB).",
                List.of(), request.getRequestURI());
        return ResponseEntity.status(413).body(body);
    }
    // ── 503: Local/upstream TTS engine unavailable ────────────────────────────
    @ExceptionHandler(TtsUnavailableException.class)
    public ResponseEntity<ErrorResponseDTO> handleTtsUnavailable(
            TtsUnavailableException ex,
            HttpServletRequest request) {
        log.warn("TTS unavailable on {}: {}", request.getRequestURI(), ex.getMessage());
        ErrorResponseDTO body = new ErrorResponseDTO(
                503, "Service Unavailable",
                ex.getMessage(),
                List.of(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
    }
    // ── 503: Upstream AI / HTTP client errors (e.g. missing/invalid API keys) ─
    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<ErrorResponseDTO> handleUpstreamAiError(
            Exception ex,
            HttpServletRequest request) {
        log.warn("Upstream AI request failed on {}: {}", request.getRequestURI(), ex.getMessage());
        ErrorResponseDTO body = new ErrorResponseDTO(
                503, "Service Unavailable",
                "AI service is currently unavailable. Please verify GROQ_API_KEY and GEMINI_API_KEY configuration.",
                List.of(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
    }
    // ── 500: Catch-all ─────────────────────────────────────────────────────────
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponseDTO> handleGeneric(
            Exception ex,
            HttpServletRequest request) {
        String msg = ex.getMessage() != null ? ex.getMessage() : "";
        String lower = msg.toLowerCase();
        if (lower.contains("invalid_api_key") || lower.contains("invalid api key")
                || lower.contains("valid api key") || ex.getClass().getName().startsWith("com.openai.errors.")) {
            return handleUpstreamAiError(ex, request);
        }
        log.error("Unhandled exception on {}", request.getRequestURI(), ex);
        ErrorResponseDTO body = new ErrorResponseDTO(
                500, "Internal Server Error",
                "An unexpected error occurred. Please try again later.",
                List.of(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }
}
