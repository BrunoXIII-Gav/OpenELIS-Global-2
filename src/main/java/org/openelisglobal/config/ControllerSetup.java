package org.openelisglobal.config;

import java.net.URI;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.openelisglobal.common.exception.LIMSRuntimeException;
import org.openelisglobal.common.log.LogEvent;
import org.openelisglobal.common.propertyeditor.CaseInsensitiveEnumPropertyEditor;
import org.openelisglobal.externalconnections.valueholder.ExternalConnection.AuthType;
import org.openelisglobal.externalconnections.valueholder.ExternalConnection.ProgrammedConnection;
import org.openelisglobal.sample.exception.ConsentDownloadRequiredException;
import org.openelisglobal.sample.exception.OrderDocumentConsentRequiredException;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.beans.propertyeditors.URIEditor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@Order(Ordered.HIGHEST_PRECEDENCE)
@ControllerAdvice
public class ControllerSetup extends ResponseEntityExceptionHandler {

    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.setAutoGrowCollectionLimit(2048);
        StringTrimmerEditor stringTrimmer = new StringTrimmerEditor(false);
        binder.registerCustomEditor(String.class, stringTrimmer);
        binder.registerCustomEditor(URI.class, new URIEditor(false));
        binder.registerCustomEditor(AuthType.class, new CaseInsensitiveEnumPropertyEditor<>(AuthType.class));
        binder.registerCustomEditor(ProgrammedConnection.class,
                new CaseInsensitiveEnumPropertyEditor<>(ProgrammedConnection.class));
    }

    static final String DELIVERED_LOCKED = "analysis.delivered.locked";

    @ExceptionHandler(ConsentDownloadRequiredException.class)
    protected ResponseEntity<Object> handleConsentDownloadRequired(ConsentDownloadRequiredException ex) {
        return ResponseEntity.status(HttpStatus.PRECONDITION_REQUIRED)
                .header("X-OpenELIS-Error-Code", ConsentDownloadRequiredException.CODE)
                .body(Map.of("code", ConsentDownloadRequiredException.CODE));
    }

    @ExceptionHandler(OrderDocumentConsentRequiredException.class)
    protected ResponseEntity<Object> handleOrderDocumentConsentRequired(OrderDocumentConsentRequiredException ex) {
        return ResponseEntity.status(HttpStatus.PRECONDITION_REQUIRED)
                .header("X-OpenELIS-Error-Code", OrderDocumentConsentRequiredException.CODE)
                .body(Map.of("code", OrderDocumentConsentRequiredException.CODE, "fieldKey", ex.getFieldKey()));
    }

    @ExceptionHandler(org.openelisglobal.sample.exception.AmbiguousCugException.class)
    protected ResponseEntity<Object> handleAmbiguousCug(org.openelisglobal.sample.exception.AmbiguousCugException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).header("X-OpenELIS-Error-Code", ex.CODE).body(Map.of("code",
                ex.CODE, "message", org.openelisglobal.internationalization.MessageUtil.getMessage(ex.CODE)));
    }

    @ExceptionHandler(value = { RuntimeException.class })
    protected ResponseEntity<Object> handleRuntimeException(RuntimeException ex, WebRequest request) {
        LogEvent.logError(ex);
        return deliveredLockResponse(ex).orElseGet(
                () -> new ResponseEntity<>("Check server logs", new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR));
    }

    @ExceptionHandler(value = { LIMSRuntimeException.class })
    protected ResponseEntity<Object> handleLIMSRuntimeException(RuntimeException ex, WebRequest request) {
        LogEvent.logError(ex);
        return deliveredLockResponse(ex).orElseGet(
                () -> new ResponseEntity<>("Check server logs", new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR));
    }

    /**
     * The database rejects writes to delivered results whatever the entry point;
     * report it as a conflict the screens can explain instead of a server error.
     */
    static java.util.Optional<ResponseEntity<Object>> deliveredLockResponse(Throwable ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause() == cause ? null : cause.getCause()) {
            for (String code : java.util.List.of(DELIVERED_LOCKED, "order.lifecycle.closed")) {
                if (cause.getMessage() != null && cause.getMessage().contains(code))
                    return java.util.Optional.of(new ResponseEntity<>(java.util.Map.of("error", code),
                            new HttpHeaders(), HttpStatus.CONFLICT));
            }
        }
        return java.util.Optional.empty();
    }

    @ExceptionHandler(value = { AccessDeniedException.class })
    protected ResponseEntity<Object> handleAccessDeniedException(AccessDeniedException ex, WebRequest request) {
        LogEvent.logWarn(this.getClass().getName(), "handleAccessDeniedException", ex.getMessage());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", new Date());
        body.put("status", HttpStatus.FORBIDDEN.value());
        body.put("message", "Access denied");
        body.put("error", "FORBIDDEN");

        return new ResponseEntity<>(body, new HttpHeaders(), HttpStatus.FORBIDDEN);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        LogEvent.logError(ex);
        return super.handleHttpMessageNotReadable(ex, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(MissingServletRequestParameterException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        LogEvent.logError(ex);
        return super.handleMissingServletRequestParameter(ex, headers, status, request);
    }

    // error handle for @Valid
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {

        // Log validation errors for debugging
        LogEvent.logWarn(this.getClass().getName(), "handleMethodArgumentNotValid",
                "Validation failed for " + ex.getObjectName() + ": " + ex.getMessage());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", new Date());
        body.put("status", status.value());

        // Get all errors
        Map<String, String> errors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(FieldError::getField, FieldError::getDefaultMessage));

        // Get all errors
        List<String> globalErrors = ex.getBindingResult().getGlobalErrors().stream().map(x -> x.getDefaultMessage())
                .collect(Collectors.toList());
        if (!errors.isEmpty()) {
            body.put("errors", errors);
        }
        if (!globalErrors.isEmpty()) {
            body.put("globalErrors", globalErrors);
        }

        return new ResponseEntity<>(body, headers, status);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        LogEvent.logError(ex);
        return super.handleHttpMediaTypeNotSupported(ex, headers, status, request);
    }
}
