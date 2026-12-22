package org.openelisglobal.orderlifecycle.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.*;
import org.openelisglobal.common.rest.BaseRestController;
import org.openelisglobal.orderlifecycle.form.*;
import org.openelisglobal.orderlifecycle.service.OrderLifecycleService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/rest/patient-history/{patientId}/orders/lifecycle")
public class OrderLifecycleRestController extends BaseRestController {
    private final OrderLifecycleService service;

    public OrderLifecycleRestController(OrderLifecycleService service) {
        this.service = service;
    }

    @GetMapping
    public List<OrderLifecycleRecord> records(@PathVariable String patientId, HttpServletRequest request) {
        return service.records(patientId, getSysUserId(request));
    }

    @GetMapping("/{id}/preview")
    public OrderCascadePreview preview(@PathVariable String patientId, @PathVariable String id,
            HttpServletRequest request) {
        return service.preview(patientId, id, getSysUserId(request));
    }

    @PostMapping("/{id}/void")
    public ResponseEntity<?> voidOrder(@PathVariable String patientId, @PathVariable String id,
            @Valid @RequestBody OrderLifecycleAction action, HttpServletRequest request) {
        service.voidOrder(patientId, id, action, getSysUserId(request));
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<?> forbidden() {
        return ResponseEntity.status(403).body(Map.of("error", "order.lifecycle.forbidden"));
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
