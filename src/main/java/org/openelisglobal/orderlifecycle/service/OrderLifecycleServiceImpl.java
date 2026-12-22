package org.openelisglobal.orderlifecycle.service;

import java.sql.Timestamp;
import java.util.*;
import org.openelisglobal.audittrail.dao.AuditEventDAO;
import org.openelisglobal.audittrail.valueholder.AuditEvent;
import org.openelisglobal.authorization.service.ModuleAuthorizationService;
import org.openelisglobal.orderlifecycle.dao.OrderLifecycleDAO;
import org.openelisglobal.orderlifecycle.form.*;
import org.openelisglobal.orderlifecycle.valueholder.OrderLifecycleEvent;
import org.openelisglobal.patient.service.PatientAuthorizationService;
import org.openelisglobal.resultlifecycle.dao.ResultLifecycleDAO;
import org.openelisglobal.sample.valueholder.Sample;
import org.openelisglobal.samplelifecycle.form.*;
import org.openelisglobal.samplelifecycle.service.SampleLifecycleService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OrderLifecycleServiceImpl implements OrderLifecycleService {
    private final OrderLifecycleDAO dao;
    private final SampleLifecycleService samples;
    private final PatientAuthorizationService patients;
    private final ModuleAuthorizationService permissions;
    private final ResultLifecycleDAO actors;
    private final AuditEventDAO audit;

    public OrderLifecycleServiceImpl(OrderLifecycleDAO dao, SampleLifecycleService samples,
            PatientAuthorizationService patients, ModuleAuthorizationService permissions, ResultLifecycleDAO actors,
            AuditEventDAO audit) {
        this.dao = dao;
        this.samples = samples;
        this.patients = patients;
        this.permissions = permissions;
        this.actors = actors;
        this.audit = audit;
    }

    private void access(String patient, String actor) {
        var groups = permissions.getRestrictedFieldGroupKeys(actor, "patients");
        var tags = permissions.getRestrictedFieldTagKeys(actor, "patients");
        if (!patients.canAccessPatient(actor, patient, "read") || groups.contains("patient-history")
                || groups.contains("patient-validations") || tags.contains("patient-history-orders")
                || tags.contains("patient-history-samples"))
            throw new AccessDeniedException("order.lifecycle.forbidden");
    }

    private Sample order(String patient, String id, boolean lock) {
        var order = dao.patientOrder(patient, id, lock);
        if (order == null)
            throw new IllegalArgumentException("record.lifecycle.notFound");
        if (dao.event(id) != null)
            throw new IllegalStateException("order.lifecycle.alreadyClosed");
        return order;
    }

    private SampleCascadePreview impact(String patient, String id, String actor) {
        // Dedicated program reports have their own lifecycle; never silently close only
        // the ordinary analyses.
        if (dao.hasSpecializedData(id))
            return new SampleCascadePreview(id, "", false, List.of("order.lifecycle.specializedData"), List.of(),
                    List.of());
        return samples.previewOrder(patient, id, actor);
    }

    private String fingerprint(Sample order, SampleCascadePreview scope) {
        return order.getId() + ":" + order.getLastupdated() + ":" + scope.fingerprint();
    }

    @Transactional(readOnly = true)
    public List<OrderLifecycleRecord> records(String patient, String actor) {
        access(patient, actor);
        var records = new ArrayList<OrderLifecycleRecord>();
        for (var order : dao.patientOrders(patient)) {
            if (dao.event(order.getId()) != null)
                continue;
            var impact = impact(patient, order.getId(), actor);
            records.add(new OrderLifecycleRecord(order.getId(), order.getAccessionNumber(), impact.canVoid()));
        }
        return records;
    }

    @Transactional(readOnly = true)
    public OrderCascadePreview preview(String patient, String id, String actor) {
        access(patient, actor);
        var order = order(patient, id, false);
        var impact = impact(patient, id, actor);
        return new OrderCascadePreview(id, order.getAccessionNumber(),
                impact.canVoid() ? fingerprint(order, impact) : "", impact.canVoid(), impact.blockers(),
                impact.samples(), impact.tests());
    }

    public void voidOrder(String patient, String id, OrderLifecycleAction action, String actor) {
        access(patient, actor);
        if (action == null || action.reason() == null || action.reason().isBlank() || action.reason().length() > 2000)
            throw new IllegalArgumentException("record.lifecycle.reasonRequired");
        if (!action.confirmed())
            throw new IllegalArgumentException("record.lifecycle.confirmRequired");
        var order = order(patient, id, true);
        var impact = impact(patient, id, actor);
        if (!impact.canVoid()) {
            if (impact.blockers().contains("sample.lifecycle.forbidden"))
                throw new AccessDeniedException("order.lifecycle.forbidden");
            throw new IllegalStateException(
                    impact.blockers().isEmpty() ? "order.lifecycle.forbidden" : impact.blockers().get(0));
        }
        if (!fingerprint(order, impact).equals(action.fingerprint()))
            throw new IllegalStateException("order.lifecycle.stalePreview");
        String operation = UUID.randomUUID().toString(), reason = action.reason().trim();
        samples.voidOrder(patient, id, new SampleLifecycleAction(reason, true, impact.fingerprint()), actor, operation);
        var event = new OrderLifecycleEvent();
        event.setId(UUID.randomUUID().toString());
        event.setOperationId(operation);
        event.setSampleId(id);
        event.setReason(reason);
        event.setActorId(actor);
        event.setActorName(actors.actorName(actor));
        event.setOccurredAt(new Timestamp(System.currentTimeMillis()));
        dao.record(event);
        var entry = new AuditEvent();
        entry.setId(UUID.randomUUID().toString());
        entry.setOperationId(operation);
        entry.setModule("sample");
        entry.setEntityName("Sample");
        entry.setEntityId(id);
        entry.setSampleId(id);
        entry.setPatientId(patient);
        entry.setAction("U");
        entry.setField("orderDisposition");
        entry.setFieldLabel("order.lifecycle.status");
        entry.setOldValue("CURRENT");
        entry.setNewValue("VOID");
        entry.setActorId(actor);
        entry.setActorName(event.getActorName());
        entry.setActorSource("USER");
        entry.setOccurredAt(event.getOccurredAt());
        entry.setSource("/rest/patient-history/orders/lifecycle");
        audit.insert(entry);
    }
}
