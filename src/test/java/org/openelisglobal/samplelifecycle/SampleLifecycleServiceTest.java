package org.openelisglobal.samplelifecycle;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.util.*;
import org.junit.*;
import org.mockito.ArgumentCaptor;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.audittrail.dao.AuditEventDAO;
import org.openelisglobal.authorization.service.ModuleAuthorizationService;
import org.openelisglobal.authorization.service.ModuleAuthorizationService.*;
import org.openelisglobal.common.services.IStatusService;
import org.openelisglobal.common.services.StatusService.SampleStatus;
import org.openelisglobal.patient.service.PatientAuthorizationService;
import org.openelisglobal.resultlifecycle.dao.ResultLifecycleDAO;
import org.openelisglobal.resultlifecycle.service.ResultLifecycleService;
import org.openelisglobal.resultlifecycle.valueholder.ResultLifecycleEvent;
import org.openelisglobal.sample.valueholder.Sample;
import org.openelisglobal.sampleitem.service.SampleItemService;
import org.openelisglobal.sampleitem.valueholder.SampleItem;
import org.openelisglobal.samplelifecycle.dao.SampleLifecycleDAO;
import org.openelisglobal.samplelifecycle.form.*;
import org.openelisglobal.samplelifecycle.service.SampleLifecycleServiceImpl;
import org.openelisglobal.samplelifecycle.valueholder.SampleLifecycleEvent;
import org.springframework.security.access.AccessDeniedException;

public class SampleLifecycleServiceTest {
    private SampleLifecycleDAO dao;
    private ResultLifecycleDAO resultDAO;
    private ResultLifecycleService results;
    private SampleItemService items;
    private ModuleAuthorizationService permissions;
    private PatientAuthorizationService patients;
    private IStatusService statuses;
    private AuditEventDAO audit;
    private SampleLifecycleServiceImpl service;
    private SampleItem root, child;
    private Analysis analysis;

    private AuthorizationDecision decision(boolean allowed, boolean all, Set<String> units) {
        return new AuthorizationDecision(allowed, AuthorizationSource.MODULE_PERMISSION, all, units);
    }

    @Before
    public void setup() {
        dao = mock(SampleLifecycleDAO.class);
        resultDAO = mock(ResultLifecycleDAO.class);
        results = mock(ResultLifecycleService.class);
        items = mock(SampleItemService.class);
        permissions = mock(ModuleAuthorizationService.class);
        patients = mock(PatientAuthorizationService.class);
        statuses = mock(IStatusService.class);
        audit = mock(AuditEventDAO.class);
        service = new SampleLifecycleServiceImpl(dao, resultDAO, results, items, permissions, patients, statuses, audit,
                mock(org.openelisglobal.sample.service.SampleCugService.class));
        var order = new Sample();
        order.setId("1");
        order.setAccessionNumber("SYNTHETIC");
        root = new SampleItem();
        root.setId("10");
        root.setCugCode("1.1");
        root.setSample(order);
        root.setStatusId("1");
        child = new SampleItem();
        child.setId("11");
        child.setSample(order);
        child.setCugCode("1.2");
        child.setParentSampleItem(root);
        analysis = new Analysis();
        analysis.setId("20");
        analysis.setSampleItem(root);
        analysis.setStatusId("1");
        var test = mock(org.openelisglobal.test.valueholder.Test.class);
        when(test.getLocalizedName()).thenReturn("Synthetic test");
        analysis.setTest(test);
        var unit = new org.openelisglobal.test.valueholder.TestSection();
        unit.setId("7");
        analysis.setTestSection(unit);
        when(dao.patientItems("25")).thenReturn(List.of(root));
        when(dao.patientItem(eq("25"), eq("10"), anyBoolean())).thenReturn(root);
        when(dao.patientItem(eq("25"), eq("11"), anyBoolean())).thenReturn(child);
        when(dao.analyses(anyCollection(), anyBoolean())).thenReturn(List.of(analysis));
        when(dao.resultVersions(anyCollection())).thenReturn(List.of("Result:1:v1"));
        when(patients.canAccessPatient("7", "25", "read")).thenReturn(true);
        when(permissions.getAuthorization(anyString(), anyString(), anyString()))
                .thenReturn(decision(true, true, Set.of()));
        when(statuses.getStatusID(SampleStatus.Canceled)).thenReturn("98");
        when(resultDAO.actorName("7")).thenReturn("Synthetic operator");
    }

    private SampleLifecycleAction action() {
        return new SampleLifecycleAction(" Wrong specimen ", true, service.preview("25", "10", "7").fingerprint());
    }

    @Test
    public void previewIncludesValidatedAndDeliveredResults() {
        org.springframework.test.util.ReflectionTestUtils.setField(analysis, "validationDate", new java.sql.Date(1000));
        analysis.setDeliveredDate(new java.sql.Date(2000));
        var preview = service.preview("25", "10", "7");
        assertTrue(preview.canVoid());
        assertTrue(preview.tests().get(0).recorded());
        assertTrue(preview.tests().get(0).validated());
        assertTrue(preview.tests().get(0).delivered());
        assertEquals("1.1", preview.samples().get(0).cugCode());
    }

 @Test public void cancelsRootAndDerivedSpecimensAndKeepsOneOperation(){
  when(dao.descendants(anyCollection())).thenReturn(List.of(child));service.voidSample("25","10",action(),"7");
  verify(results).voidForSample("25","20","Wrong specimen","7");assertTrue(root.isVoided());assertTrue(child.isVoided());assertEquals("98",root.getStatusId());assertEquals("Wrong specimen",child.getCancellationReason());
  var event=ArgumentCaptor.forClass(SampleLifecycleEvent.class);verify(dao,times(2)).record(event.capture());assertEquals(event.getAllValues().get(0).getOperationId(),event.getAllValues().get(1).getOperationId());assertEquals("Synthetic operator",event.getAllValues().get(0).getActorName());verify(audit,times(2)).insert(any());
 }

    @Test
    public void reasonAndConfirmationRequired() {
        assertThrows(IllegalArgumentException.class,
                () -> service.voidSample("25", "10", new SampleLifecycleAction(" ", true, "x"), "7"));
        assertThrows(IllegalArgumentException.class,
                () -> service.voidSample("25", "10", new SampleLifecycleAction("reason", false, "x"), "7"));
        verify(dao, never()).record(any());
    }

    @Test
    public void stalePreviewCannotChangeAnything() {
        var action = action();
        when(dao.resultVersions(anyCollection())).thenReturn(List.of("Result:1:v2"));
        assertThrows(IllegalStateException.class, () -> service.voidSample("25", "10", action, "7"));
        verify(results, never()).voidForSample(any(), any(), any(), any());
        verify(items, never()).update(any());
    }

 @Test public void activeRecordedResultsRequireTheirOwnPermission(){
  when(resultDAO.hasResults("20")).thenReturn(true);when(permissions.getAuthorization("7","results","void")).thenReturn(decision(false,false,Set.of()));var p=service.preview("25","10","7");assertFalse(p.canVoid());assertTrue(p.samples().isEmpty());assertTrue(p.tests().isEmpty());assertThrows(AccessDeniedException.class,()->service.voidSample("25","10",new SampleLifecycleAction("reason",true,"x"),"7"));
 }

 @Test public void alreadyAnnulledResultsNeedNoNewResultPermission(){
  when(resultDAO.hasResults("20")).thenReturn(true);when(resultDAO.findEvent("20")).thenReturn(new ResultLifecycleEvent());when(permissions.getAuthorization("7","results","void")).thenReturn(decision(false,false,Set.of()));assertTrue(service.preview("25","10","7").canVoid());
 }

 @Test public void laboratoryScopesAreEnforced(){
  when(permissions.getAuthorization("7","sample-management","void")).thenReturn(decision(true,false,Set.of("8")));assertFalse(service.preview("25","10","7").canVoid());verify(dao,never()).record(any());
 }

 @Test public void otherPatientAndOutsideClinicalDependenciesAreBlocked(){
  when(dao.descendants(anyCollection())).thenReturn(List.of(child));when(dao.patientItem(eq("25"),eq("11"),anyBoolean())).thenReturn(null);assertTrue(service.preview("25","10","7").blockers().contains("sample.lifecycle.sharedData"));
  when(dao.descendants(anyCollection())).thenReturn(List.of());when(dao.outsideDependencies(anyCollection(),anyCollection())).thenReturn(true);assertTrue(service.preview("25","10","7").blockers().contains("sample.lifecycle.sharedData"));
 }

 @Test public void samplesWithNoTestsCanBeAnnulledWithGlobalCancellationPermission(){
  when(dao.analyses(anyCollection(),anyBoolean())).thenReturn(List.of());service.voidSample("25","10",action(),"7");assertTrue(root.isVoided());verify(results,never()).voidForSample(any(),any(),any(),any());
 }

    @Test
    public void alreadyAnnulledSamplesCannotBeRepeated() {
        root.setVoided(true);
        var preview = service.preview("25", "10", "7");
        assertFalse(preview.canVoid());
        assertThrows(IllegalStateException.class, () -> service.voidSample("25", "10",
                new SampleLifecycleAction("reason", true, preview.fingerprint()), "7"));
        verify(items, never()).update(any());
    }

 @Test public void patientReadScopeCannotBeBypassedWithGlobalCancellationPermission(){
  when(permissions.getAuthorization("7","patients","read")).thenReturn(decision(true,false,Set.of("8")));
  assertTrue(service.records("25","7").isEmpty());assertFalse(service.preview("25","10","7").canVoid());
 }

    @Test public void orderScopeGroupsIndependentSpecimensInOneOperation() {
        when(dao.patientItems("25")).thenReturn(List.of(root,child));
        var p=service.previewOrder("25","1","7");assertEquals(2,p.samples().size());
        service.voidOrder("25","1",new SampleLifecycleAction("Whole order",true,p.fingerprint()),"7","shared-order-op");
        var events=ArgumentCaptor.forClass(SampleLifecycleEvent.class);verify(dao,times(2)).record(events.capture());
        assertTrue(events.getAllValues().stream().allMatch(e->"shared-order-op".equals(e.getOperationId())));
        assertEquals(Set.of("10","11"),events.getAllValues().stream().map(SampleLifecycleEvent::getRootSampleItemId).collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    public void orderCannotPullAnAliquotFromAnotherOrder() {
        var other = new Sample();
        other.setId("2");
        child.setSample(other);
        when(dao.descendants(anyCollection())).thenReturn(List.of(child));
        var p = service.previewOrder("25", "1", "7");
        assertFalse(p.canVoid());
        assertTrue(p.blockers().contains("sample.lifecycle.sharedData"));
        assertTrue(p.samples().isEmpty());
    }

    @Test public void emptyOrderStillRequiresGlobalReadAndCancellationScope() {
        when(dao.patientItems("25")).thenReturn(List.of());
        assertTrue(service.previewOrder("25","1","7").canVoid());
        when(permissions.getAuthorization("7","orders","void")).thenReturn(decision(true,false,Set.of("7")));
        assertFalse(service.previewOrder("25","1","7").canVoid());
    }

    @Test public void samplePermissionCannotAnnulTheWholeOrder() {
        when(permissions.getAuthorization("7","orders","void")).thenReturn(decision(false,false,Set.of()));
        assertTrue(service.preview("25","10","7").canVoid());
        assertFalse(service.previewOrder("25","1","7").canVoid());
        assertThrows(AccessDeniedException.class,()->service.voidOrder("25","1",new SampleLifecycleAction("reason",true,"v"),"7","op"));
        verify(items,never()).update(any());
    }

    @Test public void orderPermissionCanCloseItsSpecimensWithoutTheStandaloneSamplePermission() {
        when(permissions.getAuthorization("7","sample-management","void")).thenReturn(decision(false,false,Set.of()));
        assertFalse(service.preview("25","10","7").canVoid());
        var preview=service.previewOrder("25","1","7");assertTrue(preview.canVoid());
        service.voidOrder("25","1",new SampleLifecycleAction("reason",true,preview.fingerprint()),"7","op");
        verify(results).voidForOrder("25","20","reason","7");
        verify(results,never()).voidForSample(anyString(),anyString(),anyString(),anyString());
    }

    @Test public void sampleMetadataAndExecutionRejectAnOmittedSamplePermission() {
        when(permissions.getAuthorization("7","sample-management","void")).thenReturn(decision(false,false,Set.of()));
        assertFalse(service.records("25","7").get(0).canVoid());
        assertThrows(AccessDeniedException.class,()->service.voidSample("25","10",new SampleLifecycleAction("reason",true,"v"),"7"));
        verify(dao,never()).record(any());
    }

    @Test public void restrictedResultValuesDoNotBlockSampleMetadataPreviewOrAnnulment() {
        when(permissions.getRestrictedFieldTagKeys("7","patients")).thenReturn(Set.of("patient-history-result-values"));
        when(resultDAO.hasResults("20")).thenReturn(true);
        when(permissions.getAuthorization("7","patients","read")).thenReturn(decision(true,false,Set.of("7")));
        when(permissions.getAuthorization("7","sample-management","void")).thenReturn(decision(true,false,Set.of("7")));
        when(permissions.getAuthorization("7","results","void")).thenReturn(decision(true,false,Set.of("7")));
        assertTrue(service.records("25","7").get(0).canVoid());
        var preview=service.preview("25","10","7");assertTrue(preview.canVoid());
        service.voidSample("25","10",new SampleLifecycleAction("reason",true,preview.fingerprint()),"7");
        verify(results).voidForSample("25","20","reason","7");
    }

    @Test public void restrictedSampleMetadataDoesNotExposeFreeTextFromHistoricalReasons() {
        when(permissions.getRestrictedFieldTagKeys("7","patients")).thenReturn(Set.of("patient-history-result-values"));
        root.setCancellationReason("Synthetic private result in reason");root.setVoided(true);
        var metadata=service.records("25","7").get(0);
        assertNull(metadata.reason());assertNull(metadata.actorName());assertFalse(metadata.canVoid());
    }
}
