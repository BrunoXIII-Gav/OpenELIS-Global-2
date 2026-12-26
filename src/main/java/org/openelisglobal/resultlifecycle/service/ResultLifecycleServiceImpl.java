package org.openelisglobal.resultlifecycle.service;

import java.sql.Timestamp;
import java.util.*;
import org.openelisglobal.analysis.service.AnalysisService;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.audittrail.dao.AuditEventDAO;
import org.openelisglobal.audittrail.valueholder.AuditEvent;
import org.openelisglobal.authorization.service.ModuleAuthorizationService;
import org.openelisglobal.common.services.IStatusService;
import org.openelisglobal.common.services.StatusService.AnalysisStatus;
import org.openelisglobal.patient.service.PatientAuthorizationService;
import org.openelisglobal.resultlifecycle.dao.ResultLifecycleDAO;
import org.openelisglobal.resultlifecycle.form.*;
import org.openelisglobal.resultlifecycle.valueholder.ResultLifecycleEvent;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ResultLifecycleServiceImpl implements ResultLifecycleService {
    private final ResultLifecycleDAO dao;
    private final AnalysisService analyses;
    private final ModuleAuthorizationService permissions;
    private final PatientAuthorizationService patients;
    private final IStatusService statuses;
    private final AuditEventDAO audit;

    public ResultLifecycleServiceImpl(ResultLifecycleDAO dao, AnalysisService analyses,
            ModuleAuthorizationService permissions, PatientAuthorizationService patients, IStatusService statuses,
            AuditEventDAO audit) {
        this.dao = dao;
        this.analyses = analyses;
        this.permissions = permissions;
        this.patients = patients;
        this.statuses = statuses;
        this.audit = audit;
    }

    private void access(String patient, String actor) {
        if (!patients.canAccessPatient(actor, patient, "read"))
            throw new AccessDeniedException("result.lifecycle.forbidden");
        var groups = permissions.getRestrictedFieldGroupKeys(actor, "patients");
        if (groups.contains("patient-history") || groups.contains("patient-validations"))
            throw new AccessDeniedException("result.lifecycle.forbidden");
    }

    private boolean permitted(String actor, String action, Analysis analysis) {
        // Annulment metadata contains no clinical values. Editing still requires value
        // visibility.
        if ("correct".equals(action)
                && permissions.getRestrictedFieldTagKeys(actor, "patients").contains("patient-history-result-values"))
            return false;
        var d = permissions.getAuthorization(actor, "results", action);
        return d.allowed() && (d.allLabUnits()
                || analysis.getTestSection() != null && d.appliesToLabUnit(analysis.getTestSection().getId()));
    }

    private boolean recorded(Analysis a) {
        return a.getResultFile() != null || a.getValidationDate() != null || a.getDeliveredDate() != null
                || dao.hasResults(a.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ResultLifecycleRecord> records(String patientId, String actor) {
        access(patientId, actor);
        boolean valuesHidden = permissions.getRestrictedFieldTagKeys(actor, "patients")
                .contains("patient-history-result-values");
        List<ResultLifecycleRecord> result = new ArrayList<>();
        for (var a : dao.findPatientResults(patientId)) {
            if (!permitted(actor, "read", a) && !permitted(actor, "void", a) && !permitted(actor, "correct", a))
                continue;
            var event = dao.findEvent(a.getId());
            if (event == null && !recorded(a))
                continue;
            boolean amended = dao.hasAmendment(a.getId());
            boolean active = event == null && !amended && !statuses.matches(a.getStatusId(), AnalysisStatus.Canceled);
            result.add(new ResultLifecycleRecord(a.getId(), a.getSampleItem().getSample().getAccessionNumber(),
                    a.getSampleItem().getExternalId(), a.getTest().getLocalizedName(),
                    event == null ? (amended ? "SUPERSEDED" : "CURRENT") : event.getKind(),
                    event == null || valuesHidden ? null : event.getReason(),
                    event == null || valuesHidden ? null : dao.actorName(event.getActorId()),
                    event == null || valuesHidden ? null : event.getOccurredAt().toInstant().toString(),
                    event == null ? null : event.getReplacementAnalysisId(), a.getAmendsAnalysisId(),
                    active && permitted(actor, "void", a), active && permitted(actor, "correct", a)));
        }
        return result;
    }

    private Analysis target(String patient, String id, ResultLifecycleAction action, String actor, String permission) {
        access(patient, actor);
        if (action == null || action.reason() == null || action.reason().isBlank() || action.reason().length() > 2000)
            throw new IllegalArgumentException("record.lifecycle.reasonRequired");
        if (!action.confirmed())
            throw new IllegalArgumentException("record.lifecycle.confirmRequired");
        var a = dao.lockPatientAnalysis(patient, id);
        if (a == null)
            throw new IllegalArgumentException("record.lifecycle.notFound");
        if (!permitted(actor, permission, a))
            throw new AccessDeniedException("result.lifecycle.forbidden");
        if (dao.findEvent(id) != null || dao.hasAmendment(id)
                || statuses.matches(a.getStatusId(), AnalysisStatus.Canceled))
            throw new IllegalStateException("result.lifecycle.alreadyClosed");
        if (!recorded(a))
            throw new IllegalStateException("result.lifecycle.noResults");
        return a;
    }

    @Override
    public String correct(String patient, String id, ResultLifecycleAction action, String actor) {
        var source = target(patient, id, action, actor, "correct");
        var next = analyses.buildAnalysis(source.getTest(), source.getSampleItem());
        next.setTestSection(source.getTestSection());
        next.setPanel(source.getPanel());
        next.setParentAnalysis(source.getParentAnalysis());
        next.setParentResult(source.getParentResult());
        next.setAmendsAnalysisId(source.getId());
        next.setAmendmentReason(action.reason().trim());
        next.setSysUserId(actor);
        String nextId = analyses.insert(next);
        close(patient, source, nextId, "SUPERSEDED", action.reason(), actor);
        return nextId;
    }

    @Override
    public void voidResult(String patient, String id, ResultLifecycleAction action, String actor) {
        close(patient, target(patient, id, action, actor, "void"), null, "VOID", action.reason(), actor);
    }

    @Override
    public void voidForSample(String patient, String id, String reason, String actor) {
        voidForCascade(patient, id, reason, actor, "sample-management");
    }

    @Override
    public void voidForOrder(String patient, String id, String reason, String actor) {
        voidForCascade(patient, id, reason, actor, "orders");
    }

    private void voidForCascade(String patient, String id, String reason, String actor, String module) {
        access(patient, actor);
        org.openelisglobal.recordlifecycle.service.CancellationReason.require(reason);
        var source = dao.lockPatientAnalysis(patient, id);
        if (source == null)
            throw new IllegalArgumentException("record.lifecycle.notFound");
        var cancel = permissions.getAuthorization(actor, module, "void");
        if (!cancel.allowed() || !cancel.allLabUnits()
                && (source.getTestSection() == null || !cancel.appliesToLabUnit(source.getTestSection().getId())))
            throw new AccessDeniedException("sample.lifecycle.forbidden");
        if (dao.findEvent(id) != null || statuses.matches(source.getStatusId(), AnalysisStatus.Canceled))
            return;
        if (recorded(source) && !permitted(actor, "void", source))
            throw new AccessDeniedException("result.lifecycle.forbidden");
        close(patient, source, null, "VOID", reason, actor);
    }

    private void close(String patient, Analysis source, String replacement, String kind, String reason, String actor) {
        var event = new ResultLifecycleEvent();
        event.setId(UUID.randomUUID().toString());
        event.setAnalysisId(source.getId());
        event.setReplacementAnalysisId(replacement);
        event.setKind(kind);
        event.setPreviousStatusId(source.getStatusId());
        event.setCanceledStatusId(statuses.getStatusID(AnalysisStatus.Canceled));
        event.setReason(reason.trim());
        event.setActorId(actor);
        event.setOccurredAt(new Timestamp(System.currentTimeMillis()));
        dao.record(event);
        source.setStatusId(event.getCanceledStatusId());
        source.setCancellationReason(event.getReason());
        source.setSysUserId(actor);
        analyses.update(source);
        var e = new AuditEvent();
        e.setId(UUID.randomUUID().toString());
        e.setOperationId(event.getId());
        e.setModule("result");
        e.setEntityName("Analysis");
        e.setEntityId(source.getId());
        e.setAction("U");
        e.setField("resultDisposition");
        e.setOldValue(dao.hasAmendment(source.getId()) ? "SUPERSEDED" : "CURRENT");
        e.setNewValue(kind);
        e.setFieldLabel("result.lifecycle.status");
        e.setPatientId(patient);
        e.setAnalysisId(source.getId());
        e.setActorId(actor);
        e.setActorName(dao.actorName(actor));
        e.setSampleItemId(source.getSampleItem().getId());
        e.setSampleId(source.getSampleItem().getSample().getId());
        e.setTestId(source.getTest().getId());
        e.setActorSource("USER");
        e.setOccurredAt(event.getOccurredAt());
        e.setSource("/rest/patient-history/results/lifecycle");
        audit.insert(e);
    }
}
