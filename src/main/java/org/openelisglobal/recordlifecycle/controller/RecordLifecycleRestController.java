package org.openelisglobal.recordlifecycle.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.openelisglobal.common.rest.BaseRestController;
import org.openelisglobal.recordlifecycle.form.*;
import org.openelisglobal.recordlifecycle.service.RecordLifecycleService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/rest/record-lifecycle")
public class RecordLifecycleRestController extends BaseRestController {
    private final RecordLifecycleService service;

    public RecordLifecycleRestController(RecordLifecycleService service) {
        this.service = service;
    }

    @GetMapping("/access")
    public Map<String, Boolean> access(HttpServletRequest request) {
        return service.access(getSysUserId(request));
    }

    @GetMapping("/{type}/{id}/preview")
    public DeletionPreview preview(@PathVariable String type, @PathVariable String id, HttpServletRequest request) {
        return service.preview(type, id, getSysUserId(request));
    }

    @PostMapping("/{type}/{id}/delete")
    public Map<String, Object> delete(@PathVariable String type, @PathVariable String id,
            @Valid @RequestBody LifecycleAction action, HttpServletRequest request) {
        return service.execute(type, id, action, getSysUserId(request));
    }

    @PostMapping("/user/{id}/deactivate")
    public Map<String, String> deactivate(@PathVariable String id, @Valid @RequestBody LifecycleAction action,
            HttpServletRequest request) {
        if (!action.confirmed())
            throw new IllegalArgumentException("record.lifecycle.confirmRequired");
        service.deactivate(id, action.reason(), getSysUserId(request));
        return Map.of("status", "DEACTIVATED");
    }

    @GetMapping("/follow-up")
    public List<Map<String, Object>> externalFollowUp(HttpServletRequest request) {
        return service.externalFollowUp(getSysUserId(request));
    }

    @PostMapping("/follow-up/{id}/resolve")
    public Map<String, String> resolve(@PathVariable String id, @Valid @RequestBody LifecycleAction action,
            HttpServletRequest request) {
        service.resolveExternal(id, action, getSysUserId(request));
        return Map.of("status", "COMPLETED");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> forbidden(AccessDeniedException e) {
        return ResponseEntity.status(403).body(Map.of("message", message(e)));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("message", message(e)));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> conflict(IllegalStateException e) {
        return ResponseEntity.status(409).body(Map.of("message", message(e)));
    }

    private String message(RuntimeException error) {
        String message = error.getMessage();
        return message != null && message.startsWith("record.lifecycle.") ? message : "record.lifecycle.unavailable";
    }

}
