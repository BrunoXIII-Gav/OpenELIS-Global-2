package org.openelisglobal.resultlifecycle.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.*;
import org.openelisglobal.common.rest.BaseRestController;
import org.openelisglobal.resultlifecycle.form.*;
import org.openelisglobal.resultlifecycle.service.ResultLifecycleService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/rest/patient-history/{patientId}/results/lifecycle")
public class ResultLifecycleRestController extends BaseRestController {
    private final ResultLifecycleService service;

    public ResultLifecycleRestController(ResultLifecycleService service) {
        this.service = service;
    }

    @GetMapping
    public List<ResultLifecycleRecord> records(@PathVariable String patientId, HttpServletRequest request) {
        return service.records(patientId, getSysUserId(request));
    }

    @PostMapping("/{id}/void")
    public ResponseEntity<?> voidResult(@PathVariable String patientId, @PathVariable String id,
            @Valid @RequestBody ResultLifecycleAction action, HttpServletRequest request) {
        service.voidResult(patientId, id, action, getSysUserId(request));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/correct")
    public Map<String, String> correct(@PathVariable String patientId, @PathVariable String id,
            @Valid @RequestBody ResultLifecycleAction action, HttpServletRequest request) {
        return Map.of("analysisId", service.correct(patientId, id, action, getSysUserId(request)));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<?> forbidden() {
        return ResponseEntity.status(403).body(Map.of("error", "result.lifecycle.forbidden"));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<?> conflict(IllegalStateException e) {
        return ResponseEntity.status(409).body(Map.of("error", e.getMessage()));
    }
}
