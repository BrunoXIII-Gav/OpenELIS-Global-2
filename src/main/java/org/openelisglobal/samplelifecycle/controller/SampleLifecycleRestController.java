package org.openelisglobal.samplelifecycle.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.*;
import org.openelisglobal.common.rest.BaseRestController;
import org.openelisglobal.samplelifecycle.form.*;
import org.openelisglobal.samplelifecycle.service.SampleLifecycleService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/rest/patient-history/{patientId}/samples/lifecycle")
public class SampleLifecycleRestController extends BaseRestController {
    private final SampleLifecycleService service;

    public SampleLifecycleRestController(SampleLifecycleService service) {
        this.service = service;
    }

    @GetMapping
    public List<SampleLifecycleRecord> records(@PathVariable String patientId, HttpServletRequest request) {
        return service.records(patientId, getSysUserId(request));
    }

    @GetMapping("/{id}/preview")
    public SampleCascadePreview preview(@PathVariable String patientId, @PathVariable String id,
            HttpServletRequest request) {
        return service.preview(patientId, id, getSysUserId(request));
    }

    @PostMapping("/{id}/void")
    public ResponseEntity<?> voidSample(@PathVariable String patientId, @PathVariable String id,
            @Valid @RequestBody SampleLifecycleAction action, HttpServletRequest request) {
        service.voidSample(patientId, id, action, getSysUserId(request));
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<?> forbidden() {
        return ResponseEntity.status(403).body(Map.of("error", "sample.lifecycle.forbidden"));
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
