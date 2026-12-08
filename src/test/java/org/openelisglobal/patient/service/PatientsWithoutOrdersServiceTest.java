package org.openelisglobal.patient.service;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.sql.Timestamp;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.openelisglobal.patient.dao.PatientsWithoutOrdersDAO;
import org.springframework.security.access.AccessDeniedException;

public class PatientsWithoutOrdersServiceTest {
    private PatientsWithoutOrdersDAO dao;
    private PatientAuthorizationService authorization;
    private PatientsWithoutOrdersServiceImpl service;

    @Before
    public void setup() {
        dao = mock(PatientsWithoutOrdersDAO.class);
        authorization = mock(PatientAuthorizationService.class);
        when(authorization.hasPermission("7", "read")).thenReturn(true);
        service = new PatientsWithoutOrdersServiceImpl(dao, authorization);
        when(dao.findPatients(0, 100)).thenReturn(List.of("10", "11"));
        when(dao.findIdentifiers(List.of("10", "11")))
                .thenReturn(List.<Object[]>of(new Object[] { "10", "5425" }, new Object[] { "11", "5426" }));
        when(dao.findUsernames(anyList()))
                .thenReturn(List.<Object[]>of(new Object[] { "1", "creator" }, new Object[] { "2", "registrar" }));
        when(dao.countPatients()).thenReturn(2L);
    }

    @Test
    public void latestPatientChangeWinsAndFirstRegistrationUsesCreator() {
        when(dao.findAuditActors(List.of("10", "11")))
                .thenReturn(List.<Object[]>of(actor("10", "editor", "2026-12-04 10:00:00"),
                        actor("10", "creator", "2026-12-01 10:00:00"),
                        actor("11", "registrar", "2026-12-01 11:00:00")));
        var page = service.getPatients("7", 1, 100);
        assertEquals(2, page.totalItems());
        assertEquals("5425", page.displayItems().get(0).patientId());
        assertEquals("editor", page.displayItems().get(0).lastModifiedBy());
        assertEquals("registrar", page.displayItems().get(1).lastModifiedBy());
    }

    @Test
    public void newerLegacyPersonChangesOverrideOlderPatientEvents() {
        when(dao.findAuditActors(List.of("10", "11")))
                .thenReturn(List.<Object[]>of(actor("10", "creator", "2026-12-01 10:00:00")));
        when(dao.findLegacyActors(List.of("10", "11")))
                .thenReturn(List.<Object[]>of(new Object[] { "10", "legacy-editor", Timestamp.valueOf("2026-12-03 10:00:00") }));
        var page = service.getPatients("7", 1, 100);
        assertEquals("legacy-editor", page.displayItems().get(0).lastModifiedBy());
        assertEquals("", page.displayItems().get(1).lastModifiedBy());
    }

    @Test
    public void missingHistoricalIdentifierAndActorDoNotInventData() {
        when(dao.findPatients(0, 100)).thenReturn(List.of("10"));
        when(dao.findIdentifiers(List.of("10"))).thenReturn(List.of());
        var row = service.getPatients("7", 1, 100).displayItems().get(0);
        assertEquals("", row.patientId());
        assertEquals("", row.lastModifiedBy());
    }

    @Test
    public void countAndListAreProtectedBeforeDatabaseAccess() {
        assertFalse(service.canView("8"));
        assertThrows(AccessDeniedException.class, () -> service.countPatients("8"));
        assertThrows(AccessDeniedException.class, () -> service.getPatients("8", 1, 100));
        verifyZeroInteractions(dao);
    }

    @Test
    public void pagingIsBoundedAndAppliesTheRequestedOffset() {
        when(dao.findPatients(20, 10)).thenReturn(List.of());
        assertTrue(service.getPatients("7", 3, 10).displayItems().isEmpty());
        verify(dao).findPatients(20, 10);
        assertThrows(IllegalArgumentException.class, () -> service.getPatients("7", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> service.getPatients("7", 1, 101));
        assertThrows(IllegalArgumentException.class, () -> service.getPatients("7", Integer.MAX_VALUE, 100));
    }

    private Object[] actor(String id, String user, String timestamp) {
        return new Object[] { id, null, user, Timestamp.valueOf(timestamp) };
    }
}
