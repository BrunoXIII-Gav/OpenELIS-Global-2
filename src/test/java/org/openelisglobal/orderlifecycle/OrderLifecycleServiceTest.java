package org.openelisglobal.orderlifecycle;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.util.*;
import org.junit.*;
import org.mockito.ArgumentCaptor;
import org.openelisglobal.audittrail.dao.AuditEventDAO;
import org.openelisglobal.authorization.service.ModuleAuthorizationService;
import org.openelisglobal.orderlifecycle.dao.OrderLifecycleDAO;
import org.openelisglobal.orderlifecycle.form.*;
import org.openelisglobal.orderlifecycle.service.OrderLifecycleServiceImpl;
import org.openelisglobal.orderlifecycle.valueholder.OrderLifecycleEvent;
import org.openelisglobal.patient.service.PatientAuthorizationService;
import org.openelisglobal.resultlifecycle.dao.ResultLifecycleDAO;
import org.openelisglobal.sample.valueholder.Sample;
import org.openelisglobal.samplelifecycle.form.*;
import org.openelisglobal.samplelifecycle.service.SampleLifecycleService;
import org.springframework.security.access.AccessDeniedException;

public class OrderLifecycleServiceTest {
    private OrderLifecycleDAO dao;
    private SampleLifecycleService samples;
    private PatientAuthorizationService patients;
    private ModuleAuthorizationService permissions;
    private ResultLifecycleDAO actors;
    private AuditEventDAO audit;
    private OrderLifecycleServiceImpl service;
    private Sample order;
    private SampleCascadePreview impact;

    @Before
    public void setup() {
        dao = mock(OrderLifecycleDAO.class);
        samples = mock(SampleLifecycleService.class);
        patients = mock(PatientAuthorizationService.class);
        permissions = mock(ModuleAuthorizationService.class);
        actors = mock(ResultLifecycleDAO.class);
        audit = mock(AuditEventDAO.class);
        service = new OrderLifecycleServiceImpl(dao, samples, patients, permissions, actors, audit);
        order = new Sample();
        order.setId("3");
        order.setAccessionNumber("SYNTHETIC-ORDER");
        order.setLastupdated(new java.sql.Timestamp(1000));
        when(patients.canAccessPatient("7", "10", "read")).thenReturn(true);
        when(dao.patientOrder(eq("10"), eq("3"), anyBoolean())).thenReturn(order);
        impact = new SampleCascadePreview("3", "scope-v1", true, List.of(),
                List.of(new SampleCascadePreview.Sample("11", "1.1", "SYNTHETIC-ORDER"),
                        new SampleCascadePreview.Sample("12", "1.2", "SYNTHETIC-ORDER")),
                List.of(new SampleCascadePreview.Test("21", "11", "Test", true, true, true, false)));
        when(samples.previewOrder("10", "3", "7")).thenReturn(impact);
        when(actors.actorName("7")).thenReturn("Synthetic operator");
    }

    private OrderLifecycleAction action() {
        return new OrderLifecycleAction(" Wrong order ", true, service.preview("10", "3", "7").fingerprint());
    }

    @Test
    public void previewContainsAllSamplesAndDeliveredResults() {
        var p = service.preview("10", "3", "7");
        assertTrue(p.canVoid());
        assertEquals(2, p.samples().size());
        assertTrue(p.tests().get(0).delivered());
        assertEquals("SYNTHETIC-ORDER", p.accessionNumber());
    }

    @Test
    public void delegatesTheWholeScopeAndRecordsReasonAndSharedOperation() {
        service.voidOrder("10", "3", action(), "7");
        var saved = ArgumentCaptor.forClass(OrderLifecycleEvent.class);
        verify(dao).record(saved.capture());
        var e = saved.getValue();
        assertEquals("Wrong order", e.getReason());
        assertEquals("Synthetic operator", e.getActorName());
        verify(samples).voidOrder(eq("10"), eq("3"), eq(new SampleLifecycleAction("Wrong order", true, "scope-v1")),
                eq("7"), eq(e.getOperationId()));
        var a = ArgumentCaptor.forClass(org.openelisglobal.audittrail.valueholder.AuditEvent.class);
        verify(audit).insert(a.capture());
        assertEquals("orderDisposition", a.getValue().getField());
        assertEquals(e.getOperationId(), a.getValue().getOperationId());
    }

    @Test
    public void requiresReasonAndExplicitConfirmation() {
        assertThrows(IllegalArgumentException.class,
                () -> service.voidOrder("10", "3", new OrderLifecycleAction(" ", true, "v"), "7"));
        assertThrows(IllegalArgumentException.class,
                () -> service.voidOrder("10", "3", new OrderLifecycleAction("reason", false, "v"), "7"));
        verify(dao, never()).record(any());
    }

    @Test
    public void rejectsStaleOrderVersion() {
        var action = action();
        order.setLastupdated(new java.sql.Timestamp(2000));
        var e = assertThrows(IllegalStateException.class, () -> service.voidOrder("10", "3", action, "7"));
        assertEquals("order.lifecycle.stalePreview", e.getMessage());
        verify(samples, never()).voidOrder(anyString(), anyString(), any(), anyString(), anyString());
    }

    @Test
    public void rejectsChangedSpecimensOrResults() {
        var action = action();
        when(samples.previewOrder("10", "3", "7")).thenReturn(
                new SampleCascadePreview("3", "scope-v2", true, List.of(), impact.samples(), impact.tests()));
        assertThrows(IllegalStateException.class, () -> service.voidOrder("10", "3", action, "7"));
        verify(dao, never()).record(any());
    }

 @Test public void aSingleForbiddenLabUnitBlocksTheWholeOrder(){when(samples.previewOrder("10","3","7")).thenReturn(new SampleCascadePreview("3","",false,List.of("sample.lifecycle.forbidden"),List.of(),List.of()));assertThrows(AccessDeniedException.class,()->service.voidOrder("10","3",new OrderLifecycleAction("reason",true,"v"),"7"));verify(dao,never()).record(any());}

 @Test public void crossOrderDependencyBlocksAnnulment(){when(samples.previewOrder("10","3","7")).thenReturn(new SampleCascadePreview("3","",false,List.of("sample.lifecycle.sharedData"),List.of(),List.of()));assertThrows(IllegalStateException.class,()->service.voidOrder("10","3",new OrderLifecycleAction("reason",true,"v"),"7"));verify(audit,never()).insert(any());}

 @Test public void wrongPatientDoesNotRevealTheOrder(){when(dao.patientOrder("10","3",false)).thenReturn(null);assertThrows(IllegalArgumentException.class,()->service.preview("10","3","7"));}

 @Test public void alreadyAnnulledOrderCannotRunTwice(){when(dao.event("3")).thenReturn(new OrderLifecycleEvent());assertThrows(IllegalStateException.class,()->service.preview("10","3","7"));}

 @Test public void restrictedHistoryDoesNotExposeThePreview(){when(permissions.getRestrictedFieldTagKeys("7","patients")).thenReturn(Set.of("patient-history-orders"));assertThrows(AccessDeniedException.class,()->service.preview("10","3","7"));verify(samples,never()).previewOrder(anyString(),anyString(),anyString());}

 @Test public void emptyOrderCanBeClosedWhenTheSharedEnginePermitsIt(){when(samples.previewOrder("10","3","7")).thenReturn(new SampleCascadePreview("3","empty",true,List.of(),List.of(),List.of()));service.voidOrder("10","3",action(),"7");verify(dao).record(any());}

 @Test public void specializedReportsCannotBeSilentlyLeftActive() {
  when(dao.hasSpecializedData("3")).thenReturn(true);
  var preview=service.preview("10","3","7");assertFalse(preview.canVoid());
  assertEquals(List.of("order.lifecycle.specializedData"),preview.blockers());
  assertThrows(IllegalStateException.class,()->service.voidOrder("10","3",new OrderLifecycleAction("reason",true,"v"),"7"));
  verify(samples,never()).voidOrder(anyString(),anyString(),any(),anyString(),anyString());
 }

    @Test public void hidingClinicalResultValuesDoesNotBlockTheOrderAction() {
        when(permissions.getRestrictedFieldTagKeys("7","patients")).thenReturn(Set.of("patient-history-result-values"));
        assertTrue(service.preview("10","3","7").canVoid());
        service.voidOrder("10","3",action(),"7");
        verify(dao).record(any());
    }
}
