package org.openelisglobal.patient.controller.rest;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.openelisglobal.common.rest.BaseRestController;
import org.openelisglobal.patient.form.PatientsWithoutOrdersPage;
import org.openelisglobal.patient.service.PatientsWithoutOrdersService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/rest/home-dashboard/PATIENTS_WITHOUT_ORDERS")
public class PatientsWithoutOrdersRestController extends BaseRestController {
    private final PatientsWithoutOrdersService service;

    public PatientsWithoutOrdersRestController(PatientsWithoutOrdersService service) {
        this.service = service;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary(HttpServletRequest request) {
        String userId = getSysUserId(request);
        boolean allowed = service.canView(userId);
        return Map.of("allowed", allowed, "total", allowed ? service.countPatients(userId) : 0L);
    }

    @GetMapping
    public PatientsWithoutOrdersPage patients(HttpServletRequest request, @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "100") int pageSize) {
        return service.getPatients(getSysUserId(request), page, pageSize);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalidPagination(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", ex.getMessage()));
    }
}
