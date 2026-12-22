package org.openelisglobal.samplelifecycle.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.util.*;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.audittrail.dao.AuditEventDAO;
import org.openelisglobal.audittrail.valueholder.AuditEvent;
import org.openelisglobal.authorization.service.ModuleAuthorizationService;
import org.openelisglobal.common.services.IStatusService;
import org.openelisglobal.common.services.StatusService.AnalysisStatus;
import org.openelisglobal.common.services.StatusService.SampleStatus;
import org.openelisglobal.patient.service.PatientAuthorizationService;
import org.openelisglobal.resultlifecycle.dao.ResultLifecycleDAO;
import org.openelisglobal.resultlifecycle.service.ResultLifecycleService;
import org.openelisglobal.sampleitem.service.SampleItemService;
import org.openelisglobal.sampleitem.valueholder.SampleItem;
import org.openelisglobal.samplelifecycle.dao.SampleLifecycleDAO;
import org.openelisglobal.samplelifecycle.form.*;
import org.openelisglobal.samplelifecycle.valueholder.SampleLifecycleEvent;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SampleLifecycleServiceImpl implements SampleLifecycleService {
    private final SampleLifecycleDAO dao;
    private final ResultLifecycleDAO resultDAO;
    private final ResultLifecycleService results;
    private final SampleItemService items;
    private final ModuleAuthorizationService permissions;
    private final PatientAuthorizationService patients;
    private final IStatusService statuses;
    private final AuditEventDAO audit;
    private final org.openelisglobal.sample.service.SampleCugService cugs;

    public SampleLifecycleServiceImpl(SampleLifecycleDAO dao, ResultLifecycleDAO resultDAO,
            ResultLifecycleService results, SampleItemService items, ModuleAuthorizationService permissions,
            PatientAuthorizationService patients, IStatusService statuses, AuditEventDAO audit,
            org.openelisglobal.sample.service.SampleCugService cugs) {
        this.dao = dao;
        this.resultDAO = resultDAO;
        this.results = results;
        this.items = items;
        this.permissions = permissions;
        this.patients = patients;
        this.statuses = statuses;
        this.audit = audit;
        this.cugs = cugs;
    }

    private void access(String patient, String actor) {
        if (!patients.canAccessPatient(actor, patient, "read"))
            throw new AccessDeniedException("sample.lifecycle.forbidden");
        var groups = permissions.getRestrictedFieldGroupKeys(actor, "patients");
        var tags = permissions.getRestrictedFieldTagKeys(actor, "patients");
        if (groups.contains("patient-history") || groups.contains("patient-validations")
                || tags.contains("patient-history-samples"))
            throw new AccessDeniedException("sample.lifecycle.forbidden");
    }

    private boolean closed(SampleItem item) {
        return item.isVoided() || statuses.matches(item.getStatusId(), SampleStatus.Canceled)
                || dao.event(item.getId()) != null;
    }

    private boolean closed(Analysis a) {
        return statuses.matches(a.getStatusId(), AnalysisStatus.Canceled) || resultDAO.findEvent(a.getId()) != null;
    }

    private boolean recorded(Analysis a) {
        return a.getValidationDate() != null || a.getDeliveredDate() != null || a.getResultFile() != null
                || resultDAO.hasResults(a.getId());
    }

    private boolean visible(String actor, List<Analysis> tests) {
        var read = permissions.getAuthorization(actor, "patients", "read");
        return read.allowed() && (read.allLabUnits() || !tests.isEmpty() && tests.stream()
                .allMatch(a -> a.getTestSection() != null && read.appliesToLabUnit(a.getTestSection().getId())));
    }

    private boolean allowed(String actor, List<Analysis> tests, boolean order) {
        var cancel = permissions.getAuthorization(actor, order ? "orders" : "sample-management", "void");
        if (!visible(actor, tests) || !cancel.allowed() || tests.isEmpty() && !cancel.allLabUnits())
            return false;
        for (var a : tests) {
            if (!cancel.allLabUnits()
                    && (a.getTestSection() == null || !cancel.appliesToLabUnit(a.getTestSection().getId())))
                return false;
            if (!closed(a) && recorded(a)) {
                var decision = permissions.getAuthorization(actor, "results", "void");
                if (!decision.allowed() || !decision.allLabUnits()
                        && (a.getTestSection() == null || !decision.appliesToLabUnit(a.getTestSection().getId())))
                    return false;
            }
        }
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SampleLifecycleRecord> records(String patient, String actor) {
        access(patient, actor);
        boolean valuesHidden = permissions.getRestrictedFieldTagKeys(actor, "patients")
                .contains("patient-history-result-values");
        var records = new ArrayList<SampleLifecycleRecord>();
        for (var item : dao.patientItems(patient)) {
            var tests = dao.analyses(List.of(item.getId()), false);
            if (!visible(actor, tests))
                continue;
            var event = dao.event(item.getId());
            boolean annulled = closed(item);
            records.add(new SampleLifecycleRecord(item.getId(), item.getCugCode(), annulled,
                    valuesHidden ? null : event == null ? item.getCancellationReason() : event.getReason(),
                    event == null || valuesHidden ? null : event.getActorName(),
                    event == null || valuesHidden ? null : event.getOccurredAt().toInstant().toString(),
                    !annulled && allowed(actor, tests, false)));
        }
        return records;
    }

    private record Scope(List<SampleItem> items, List<Analysis> tests, List<String> blockers, String fingerprint) {
    }

    private Scope scope(String patient, String id, String actor, boolean lock) {
        return scope(patient, id, actor, lock, null);
    }

    private Scope scope(String patient, String id, String actor, boolean lock, String orderId) {
        var samples = new TreeMap<String, SampleItem>();
        if (orderId == null) {
            var root = dao.patientItem(patient, id, lock);
            if (root == null)
                throw new IllegalArgumentException("record.lifecycle.notFound");
            samples.put(id, root);
        } else {
            for (var item : dao.patientItems(patient)) {
                if (orderId.equals(item.getSample().getId())) {
                    var owned = dao.patientItem(patient, item.getId(), lock);
                    if (owned == null)
                        throw new IllegalStateException("sample.lifecycle.sharedData");
                    samples.put(item.getId(), owned);
                }
            }
        }
        boolean changed;
        do {
            int size = samples.size();
            for (var child : samples.isEmpty() ? List.<SampleItem>of() : dao.descendants(samples.keySet())) {
                if (!samples.containsKey(child.getId())) {
                    // Every derived specimen must still belong to the same patient.
                    var owned = dao.patientItem(patient, child.getId(), lock);
                    if (owned == null || orderId != null && !orderId.equals(owned.getSample().getId()))
                        return new Scope(new ArrayList<>(samples.values()), List.of(),
                                List.of("sample.lifecycle.sharedData"), "");
                    samples.put(owned.getId(), owned);
                }
            }
            changed = size != samples.size();
        } while (changed);
        var tests = samples.isEmpty() ? List.<Analysis>of() : dao.analyses(samples.keySet(), lock);
        var blockers = new ArrayList<String>();
        if (orderId == null && closed(samples.get(id)))
            blockers.add("sample.lifecycle.alreadyClosed");
        if (!allowed(actor, tests, orderId != null))
            blockers.add("sample.lifecycle.forbidden");
        var ids = tests.stream().map(Analysis::getId).toList();
        if (dao.outsideDependencies(ids, samples.keySet()))
            blockers.add("sample.lifecycle.sharedData");
        var version = new StringBuilder(patient + ":" + id);
        for (var item : samples.values())
            version.append("|sample:").append(item.getId()).append(':').append(item.getLastupdated()).append(':')
                    .append(item.getStatusId()).append(':').append(item.isVoided());
        for (var test : tests)
            version.append("|analysis:").append(test.getId()).append(':').append(test.getLastupdated()).append(':')
                    .append(test.getStatusId());
        version.append(dao.resultVersions(ids));
        try {
            return new Scope(new ArrayList<>(samples.values()), tests, blockers, HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(version.toString().getBytes(StandardCharsets.UTF_8))));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public SampleCascadePreview preview(String patient, String id, String actor) {
        access(patient, actor);
        return preview(id, scope(patient, id, actor, false), false);
    }

    @Override
    @Transactional(readOnly = true)
    public SampleCascadePreview previewOrder(String patient, String orderId, String actor) {
        access(patient, actor);
        return preview(orderId, scope(patient, orderId, actor, false, orderId), true);
    }

    private SampleCascadePreview preview(String id, Scope scope, boolean order) {
        if (scope.blockers.contains("sample.lifecycle.forbidden")
                || scope.blockers.contains("sample.lifecycle.sharedData"))
            return new SampleCascadePreview(id, "", false, scope.blockers, List.of(), List.of());
        var affected = scope.items.stream().filter(item -> !order || !closed(item)).toList();
        var ids = affected.stream().map(SampleItem::getId).toList();
        return new SampleCascadePreview(id, scope.fingerprint, scope.blockers.isEmpty(), scope.blockers,
                affected.stream()
                        .map(item -> new SampleCascadePreview.Sample(item.getId(), item.getCugCode(),
                                item.getSample().getAccessionNumber()))
                        .toList(),
                scope.tests.stream().filter(a -> ids.contains(a.getSampleItem().getId()))
                        .map(a -> new SampleCascadePreview.Test(a.getId(), a.getSampleItem().getId(),
                                a.getTest().getLocalizedName(), recorded(a), a.getValidationDate() != null,
                                a.getDeliveredDate() != null, closed(a)))
                        .toList());
    }

    @Override
    public void voidSample(String patient, String id, SampleLifecycleAction action, String actor) {
        close(patient, id, action, actor, null, UUID.randomUUID().toString());
    }

    @Override
    public void voidOrder(String patient, String orderId, SampleLifecycleAction action, String actor,
            String operationId) {
        close(patient, orderId, action, actor, orderId, operationId);
    }

    private void close(String patient, String id, SampleLifecycleAction action, String actor, String orderId,
            String operation) {
        access(patient, actor);
        if (action == null || action.reason() == null || action.reason().isBlank() || action.reason().length() > 2000)
            throw new IllegalArgumentException("record.lifecycle.reasonRequired");
        if (!action.confirmed())
            throw new IllegalArgumentException("record.lifecycle.confirmRequired");
        var scope = scope(patient, id, actor, true, orderId);
        if (scope.blockers.contains("sample.lifecycle.forbidden"))
            throw new AccessDeniedException("sample.lifecycle.forbidden");
        if (!scope.blockers.isEmpty())
            throw new IllegalStateException(scope.blockers.get(0));
        if (!scope.fingerprint.equals(action.fingerprint()))
            throw new IllegalStateException("sample.lifecycle.stalePreview");
        String reason = action.reason().trim();
        for (var analysis : scope.tests) {
            if (orderId == null)
                results.voidForSample(patient, analysis.getId(), reason, actor);
            else
                results.voidForOrder(patient, analysis.getId(), reason, actor);
        }
        dao.flush();
        Timestamp at = new Timestamp(System.currentTimeMillis());
        String name = resultDAO.actorName(actor);
        for (var item : scope.items) {
            if (closed(item))
                continue;
            var event = new SampleLifecycleEvent();
            event.setId(UUID.randomUUID().toString());
            event.setOperationId(operation);
            event.setSampleItemId(item.getId());
            event.setRootSampleItemId(orderId == null ? id : item.getId());
            event.setPreviousStatusId(item.getStatusId());
            event.setCanceledStatusId(statuses.getStatusID(SampleStatus.Canceled));
            event.setActorId(actor);
            event.setActorName(name);
            event.setOccurredAt(at);
            event.setReason(reason);
            dao.record(event);
            item.setStatusId(event.getCanceledStatusId());
            item.setCancellationReason(reason);
            item.setVoided(true);
            item.setSysUserId(actor);
            items.update(item);
            dao.flush();
            cugs.releaseRemovedSampleCug(item, patient, actor);
            var auditEvent = new AuditEvent();
            auditEvent.setId(UUID.randomUUID().toString());
            auditEvent.setOperationId(operation);
            auditEvent.setModule("sampleitem");
            auditEvent.setEntityName("SampleItem");
            auditEvent.setEntityId(item.getId());
            auditEvent.setAction("U");
            auditEvent.setField("sampleDisposition");
            auditEvent.setFieldLabel("sample.lifecycle.status");
            auditEvent.setOldValue("CURRENT");
            auditEvent.setNewValue("VOID");
            auditEvent.setPatientId(patient);
            auditEvent.setSampleItemId(item.getId());
            auditEvent.setSampleId(item.getSample().getId());
            auditEvent.setActorId(actor);
            auditEvent.setActorName(name);
            auditEvent.setActorSource("USER");
            auditEvent.setOccurredAt(at);
            auditEvent.setSource("/rest/patient-history/samples/lifecycle");
            audit.insert(auditEvent);
        }
    }
}
