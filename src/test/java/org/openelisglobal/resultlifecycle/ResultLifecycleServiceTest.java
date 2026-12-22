package org.openelisglobal.resultlifecycle;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.sql.Timestamp;
import java.util.*;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.openelisglobal.analysis.service.AnalysisService;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.audittrail.dao.AuditEventDAO;
import org.openelisglobal.authorization.service.ModuleAuthorizationService;
import org.openelisglobal.authorization.service.ModuleAuthorizationService.AuthorizationDecision;
import org.openelisglobal.authorization.service.ModuleAuthorizationService.AuthorizationSource;
import org.openelisglobal.common.services.IStatusService;
import org.openelisglobal.common.services.StatusService.AnalysisStatus;
import org.openelisglobal.patient.service.PatientAuthorizationService;
import org.openelisglobal.resultlifecycle.dao.ResultLifecycleDAO;
import org.openelisglobal.resultlifecycle.form.ResultLifecycleAction;
import org.openelisglobal.resultlifecycle.service.ResultLifecycleServiceImpl;
import org.openelisglobal.resultlifecycle.valueholder.ResultLifecycleEvent;
import org.openelisglobal.sample.valueholder.Sample;
import org.openelisglobal.sampleitem.valueholder.SampleItem;
import org.openelisglobal.test.valueholder.TestSection;
import org.springframework.security.access.AccessDeniedException;

public class ResultLifecycleServiceTest {
    private ResultLifecycleDAO dao;
    private AnalysisService analyses;
    private ModuleAuthorizationService permissions;
    private PatientAuthorizationService patients;
    private IStatusService statuses;
    private AuditEventDAO audit;
    private ResultLifecycleServiceImpl service;
    private Analysis source;
    private final ResultLifecycleAction action = new ResultLifecycleAction("  Incorrect specimen  ", true);

    @Before
    public void setup() {
        dao = mock(ResultLifecycleDAO.class);
        analyses = mock(AnalysisService.class);
        permissions = mock(ModuleAuthorizationService.class);
        patients = mock(PatientAuthorizationService.class);
        statuses = mock(IStatusService.class);
        audit = mock(AuditEventDAO.class);
        service = new ResultLifecycleServiceImpl(dao, analyses, permissions, patients, statuses, audit);
        source = new Analysis();
        source.setId("20");
        source.setStatusId("5");
        org.springframework.test.util.ReflectionTestUtils.setField(source, "validationDate", new java.sql.Date(1000));
        source.setDeliveredDate(new java.sql.Date(2000));
        var item = new SampleItem();
        var sample = new Sample();
        sample.setId("3");
        sample.setAccessionNumber("ORDER3");
        item.setSample(sample);
        source.setSampleItem(item);
        var test = mock(org.openelisglobal.test.valueholder.Test.class);
        when(test.getId()).thenReturn("1");
        when(test.getLocalizedName()).thenReturn("Glucose");
        source.setTest(test);
        var unit = new TestSection();
        unit.setId("7");
        source.setTestSection(unit);
        when(dao.lockPatientAnalysis("10", "20")).thenReturn(source);
        when(patients.canAccessPatient("7", "10", "read")).thenReturn(true);
        when(permissions.getAuthorization(anyString(), eq("results"), anyString()))
                .thenReturn(new AuthorizationDecision(true, AuthorizationSource.MODULE_PERMISSION, true, Set.of()));
        when(statuses.getStatusID(AnalysisStatus.Canceled)).thenReturn("99");
    }

    @Test
    public void reasonAndExplicitConfirmationRequired() {
        assertThrows(IllegalArgumentException.class,
                () -> service.voidResult("10", "20", new ResultLifecycleAction(" ", true), "7"));
        assertThrows(IllegalArgumentException.class,
                () -> service.correct("10", "20", new ResultLifecycleAction("reason", false), "7"));
        verifyNoMoreInteractions(audit);
        verify(dao, never()).record(any());
    }

 @Test public void patientAndLabUnitPermissionsAreEnforced(){
  when(patients.canAccessPatient("7","10","read")).thenReturn(false);
  assertThrows(AccessDeniedException.class,()->service.voidResult("10","20",action,"7"));
  when(patients.canAccessPatient("7","10","read")).thenReturn(true);
  when(permissions.getAuthorization("7","results","void")).thenReturn(new AuthorizationDecision(true,AuthorizationSource.MODULE_PERMISSION,false,Set.of("8")));
  assertThrows(AccessDeniedException.class,()->service.voidResult("10","20",action,"7"));
  when(permissions.getRestrictedFieldTagKeys("7","patients")).thenReturn(Set.of("patient-history-result-values"));
  assertThrows(AccessDeniedException.class,()->service.correct("10","20",action,"7"));
  verify(analyses,never()).update(any());
 }

    @Test
    public void voidPreservesDeliveredAndValidatedOriginalAndRecordsActorAndReason() {
        service.voidResult("10", "20", action, "7");
        assertEquals("99", source.getStatusId());
        assertEquals("Incorrect specimen", source.getCancellationReason());
        assertEquals(new java.sql.Date(1000), source.getValidationDate());
        assertEquals(new java.sql.Date(2000), source.getDeliveredDate());
        var event = ArgumentCaptor.forClass(ResultLifecycleEvent.class);
        verify(dao).record(event.capture());
        assertEquals("VOID", event.getValue().getKind());
        assertEquals("7", event.getValue().getActorId());
        assertEquals("5", event.getValue().getPreviousStatusId());
        assertNotNull(event.getValue().getOccurredAt());
        verify(audit).insert(any());
        verify(analyses, never()).insert(any());
    }

    @Test
    public void correctionCreatesSeparateUnvalidatedCycleAndClosesSource() {
        var next = new Analysis();
        next.setStatusId("1");
        when(analyses.buildAnalysis(source.getTest(), source.getSampleItem())).thenReturn(next);
        when(analyses.insert(next)).thenReturn("21");
        assertEquals("21", service.correct("10", "20", action, "7"));
        assertEquals("20", next.getAmendsAnalysisId());
        assertEquals("Incorrect specimen", next.getAmendmentReason());
        assertNull(next.getValidationDate());
        assertNull(next.getDeliveredDate());
        assertNull(next.getResultFile());
        assertEquals("1", next.getStatusId());
        var event = ArgumentCaptor.forClass(ResultLifecycleEvent.class);
        verify(dao).record(event.capture());
        assertEquals("SUPERSEDED", event.getValue().getKind());
        assertEquals("21", event.getValue().getReplacementAnalysisId());
        assertEquals(new java.sql.Date(1000), source.getValidationDate());
    }

 @Test public void duplicateAndEmptyActionsAreRejected(){
  when(dao.findEvent("20")).thenReturn(new ResultLifecycleEvent());assertThrows(IllegalStateException.class,()->service.voidResult("10","20",action,"7"));
  when(dao.findEvent("20")).thenReturn(null);when(dao.hasAmendment("20")).thenReturn(true);assertThrows(IllegalStateException.class,()->service.correct("10","20",action,"7"));
  when(dao.hasAmendment("20")).thenReturn(false);org.springframework.test.util.ReflectionTestUtils.setField(source,"validationDate",null);source.setDeliveredDate(null);
  assertThrows(IllegalStateException.class,()->service.voidResult("10","20",action,"7"));verify(dao,never()).record(any());
 }

    @Test
    public void undeliveredRecordedResultsCanBeVoided() {
        org.springframework.test.util.ReflectionTestUtils.setField(source, "validationDate", null);
        source.setDeliveredDate(null);
        when(dao.hasResults("20")).thenReturn(true);
        service.voidResult("10", "20", action, "7");
        assertEquals("99", source.getStatusId());
    }

 @Test public void historicalRowsAreReturnedWithActionsDisabled(){
  when(dao.findPatientResults("10")).thenReturn(List.of(source));var event=new ResultLifecycleEvent();event.setKind("VOID");event.setReason("Incorrect specimen");event.setActorId("7");event.setOccurredAt(new Timestamp(5000));when(dao.findEvent("20")).thenReturn(event);when(dao.actorName("7")).thenReturn("Historical operator");
  var row=service.records("10","7").get(0);assertFalse(row.canVoid());assertFalse(row.canCorrect());assertEquals("VOID",row.disposition());assertEquals("Historical operator",row.actorName());
 }

 @Test public void sampleCascadeCanClosePendingTestsWithoutResultVoidPermission(){
  when(permissions.getAuthorization("7","sample-management","void")).thenReturn(new AuthorizationDecision(true,AuthorizationSource.MODULE_PERMISSION,true,Set.of()));
  when(permissions.getAuthorization("7","results","void")).thenReturn(new AuthorizationDecision(false,AuthorizationSource.MODULE_PERMISSION,false,Set.of()));
  org.springframework.test.util.ReflectionTestUtils.setField(source,"validationDate",null);source.setDeliveredDate(null);
  service.voidForSample("10","20","Wrong specimen","7");assertEquals("99",source.getStatusId());verify(dao).record(any());
 }

 @Test public void sampleCascadePreservesAlreadyClosedResultHistory(){
  when(permissions.getAuthorization("7","sample-management","void")).thenReturn(new AuthorizationDecision(true,AuthorizationSource.MODULE_PERMISSION,true,Set.of()));
  when(dao.findEvent("20")).thenReturn(new ResultLifecycleEvent());source.setCancellationReason("Original reason");
  service.voidForSample("10","20","New specimen reason","7");assertEquals("Original reason",source.getCancellationReason());verify(dao,never()).record(any());verify(analyses,never()).update(any());
 }

 @Test public void sampleCascadeCannotAnnulActiveRecordedResultsWithoutTheirPermission(){
  when(permissions.getAuthorization("7","sample-management","void")).thenReturn(new AuthorizationDecision(true,AuthorizationSource.MODULE_PERMISSION,true,Set.of()));
  when(permissions.getAuthorization("7","results","void")).thenReturn(new AuthorizationDecision(false,AuthorizationSource.MODULE_PERMISSION,false,Set.of()));
  assertThrows(AccessDeniedException.class,()->service.voidForSample("10","20","Wrong specimen","7"));verify(dao,never()).record(any());
 }

 @Test public void sampleCascadeAuditsLegacyAmendmentsAsSuperseded(){
  when(permissions.getAuthorization("7","sample-management","void")).thenReturn(new AuthorizationDecision(true,AuthorizationSource.MODULE_PERMISSION,true,Set.of()));
  when(dao.hasAmendment("20")).thenReturn(true);
  service.voidForSample("10","20","Wrong specimen","7");
  var event=ArgumentCaptor.forClass(org.openelisglobal.audittrail.valueholder.AuditEvent.class);verify(audit).insert(event.capture());assertEquals("SUPERSEDED",event.getValue().getOldValue());assertEquals("VOID",event.getValue().getNewValue());
 }

    @Test public void orderCascadeUsesTheOrderPermissionAndStillRequiresResultAnnulment() {
        when(permissions.getAuthorization("7","sample-management","void")).thenReturn(new AuthorizationDecision(false,AuthorizationSource.MODULE_PERMISSION,false,Set.of()));
        when(permissions.getAuthorization("7","orders","void")).thenReturn(new AuthorizationDecision(true,AuthorizationSource.MODULE_PERMISSION,true,Set.of()));
        assertThrows(AccessDeniedException.class,()->service.voidForSample("10","20","reason","7"));
        when(permissions.getAuthorization("7","results","void")).thenReturn(new AuthorizationDecision(false,AuthorizationSource.MODULE_PERMISSION,false,Set.of()));
        assertThrows(AccessDeniedException.class,()->service.voidForOrder("10","20","reason","7"));
        when(permissions.getAuthorization("7","results","void")).thenReturn(new AuthorizationDecision(true,AuthorizationSource.MODULE_PERMISSION,true,Set.of()));
        service.voidForOrder("10","20","reason","7");
        verify(dao).record(any());
    }

    @Test public void valueRestrictionsDoNotRemoveTheExplicitAnnulmentPermission() {
        when(permissions.getRestrictedFieldTagKeys("7","patients")).thenReturn(Set.of("patient-history-result-values"));
        when(dao.findPatientResults("10")).thenReturn(List.of(source));
        var metadata=service.records("10","7").get(0);
        assertTrue(metadata.canVoid());assertFalse(metadata.canCorrect());
        assertThrows(AccessDeniedException.class,()->service.correct("10","20",action,"7"));
        service.voidResult("10","20",action,"7");
        verify(dao).record(any());
    }

    @Test public void restrictedValueMetadataDoesNotExposeFreeTextFromHistoricalReasons() {
        when(permissions.getRestrictedFieldTagKeys("7","patients")).thenReturn(Set.of("patient-history-result-values"));
        when(dao.findPatientResults("10")).thenReturn(List.of(source));
        var event=new ResultLifecycleEvent();event.setKind("VOID");event.setReason("Synthetic private result in reason");
        when(dao.findEvent("20")).thenReturn(event);
        var metadata=service.records("10","7").get(0);
        assertNull(metadata.reason());assertNull(metadata.actorName());assertFalse(metadata.canVoid());
    }
}
