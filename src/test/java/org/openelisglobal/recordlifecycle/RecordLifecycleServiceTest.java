package org.openelisglobal.recordlifecycle;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.util.*;
import org.junit.Before;
import org.junit.Test;
import org.openelisglobal.audittrail.dao.AuditEventDAO;
import org.openelisglobal.authorization.service.ModuleAuthorizationService;
import org.openelisglobal.common.constants.SystemPermission;
import org.openelisglobal.login.service.LoginUserService;
import org.openelisglobal.recordlifecycle.dao.*;
import org.openelisglobal.recordlifecycle.form.*;
import org.openelisglobal.recordlifecycle.service.RecordLifecycleServiceImpl;
import org.openelisglobal.recordlifecycle.valueholder.RecordDeletionRequest;
import org.openelisglobal.security.service.UserPermissionService;
import org.openelisglobal.systemuser.service.SystemUserService;
import org.openelisglobal.systemuser.valueholder.SystemUser;
import org.springframework.security.access.AccessDeniedException;

public class RecordLifecycleServiceTest {
    private RecordLifecycleDAO dao;
    private ModuleAuthorizationService permissions;
    private UserPermissionService legacy;
    private SystemUserService users;
    private RecordLifecycleServiceImpl service;
    private DeletionScope scope;

    @Before
    public void setup() {
        dao = mock(RecordLifecycleDAO.class);
        permissions = mock(ModuleAuthorizationService.class);
        legacy = mock(UserPermissionService.class);
        users = mock(SystemUserService.class);
        service = new RecordLifecycleServiceImpl(dao, permissions, legacy, users, mock(LoginUserService.class),
                mock(AuditEventDAO.class));
        for (String id : List.of("10", "11", "12", "20")) {
            SystemUser user = new SystemUser();
            user.setId(id);
            user.setLoginName("user" + id);
            user.setIsActive("Y");
            when(users.getUserById(id)).thenReturn(user);
        }
        when(legacy.hasPermission("10", SystemPermission.GLOBAL_ADMIN)).thenReturn(true);
        when(legacy.hasPermission("11", SystemPermission.GLOBAL_ADMIN)).thenReturn(true);
        when(permissions.getAuthorization(anyString(), anyString(), anyString()))
                .thenReturn(new ModuleAuthorizationService.AuthorizationDecision(false,
                        ModuleAuthorizationService.AuthorizationSource.MODULE_PERMISSION, false, Set.of()));
        scope = new DeletionScope();
        scope.fingerprint = "current";
        scope.ids.put("Patient", List.of("30"));
        when(dao.patientScope("30", false)).thenReturn(scope);
        when(dao.patientScope("30", true)).thenReturn(scope);
        when(dao.userScope("20", true)).thenReturn(scope);
    }

    private LifecycleAction action(String reason) {
        return new LifecycleAction(reason, "current", true);
    }

    @Test
    public void unusedUserCanBeDeletedButAnyHistoryPreventsIt() {
        service.execute("user", "20", action("Created by mistake"), "10");
        verify(dao).deleteUnusedUser("20", "10");
        scope.blockers.add("History.sysUserId");
        assertThrows(IllegalStateException.class, () -> service.execute("user", "20", action("reason"), "10"));
        verify(dao, times(1)).deleteUnusedUser("20", "10");
    }

    @Test
    public void aConcurrentlyDeletedUserReturnsNotFoundWithoutWriting() {
        assertEquals("record.lifecycle.notFound",
                assertThrows(IllegalArgumentException.class, () -> service.deactivate("999", "reason", "10"))
                        .getMessage());
        verify(dao, never()).deactivateUser(anyString(), anyString());
    }

    @Test
    public void protectedAdministratorCannotBeDeactivatedAndPreviewExplainsWhy() {
        when(dao.userScope("20", false)).thenReturn(scope);
        when(legacy.hasPermission("20", SystemPermission.GLOBAL_ADMIN)).thenReturn(true);
        var preview = service.preview("user", "20", "10");
        assertFalse(preview.canDeactivate());
        assertTrue(preview.blockers().contains("record.lifecycle.protectedUser"));
        assertEquals("record.lifecycle.protectedUser",
                assertThrows(IllegalStateException.class, () -> service.deactivate("20", "reason", "10"))
                        .getMessage());
        verify(dao, never()).deactivateUser(anyString(), anyString());
    }

    @Test
    public void existingActivityDoesNotPreventDeactivationOfAnOrdinaryUser() {
        scope.blockers.add("History.sysUserId");
        when(dao.userScope("20", false)).thenReturn(scope);
        var preview = service.preview("user", "20", "10");
        assertTrue(preview.blockers().contains("record.lifecycle.activityFound"));
        assertTrue(preview.canDeactivate());
        service.deactivate("20", "Account no longer needed", "10");
        verify(dao).deactivateUser("20", "10");
        verify(dao, never()).deleteUnusedUser(anyString(), anyString());
    }

    @Test
    public void editingPermissionNeverGrantsDeletion() {
        assertThrows(AccessDeniedException.class, () -> service.execute("patient", "30", action("reason"), "12"));
        verify(dao, never()).patientScope(anyString(), anyBoolean());
    }

    @Test
    public void blankReasonSelfDeletionAndStalePreviewAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.execute("user", "20", action(" "), "10"));
        assertThrows(IllegalStateException.class, () -> service.deactivate("10", "reason", "10"));
        assertThrows(IllegalStateException.class,
                () -> service.execute("patient", "30", new LifecycleAction("reason", "stale", true), "10"));
        verify(dao, never()).purgePatient(anyString(), any(), any());
    }

    @Test
    public void clinicalPatientIsDeletedDirectlyByAnAuthorizedRoleWithoutApproval() {
        scope.clinicalData = true;
        when(permissions.getAuthorization("12", "patients", "delete"))
                .thenReturn(new ModuleAuthorizationService.AuthorizationDecision(true,
                        ModuleAuthorizationService.AuthorizationSource.MODULE_PERMISSION, true, Set.of()));
        service.execute("patient", "30", action("Wrong clinical record"), "12");
        var receipt = org.mockito.ArgumentCaptor.forClass(RecordDeletionRequest.class);
        verify(dao).purgePatient(eq("30"), same(scope), receipt.capture());
        assertEquals("DIRECT", receipt.getValue().getExecutionMode());
        assertTrue(receipt.getValue().isClinicalData());
        assertNull(receipt.getValue().getApprovedBy());
        assertEquals("12", receipt.getValue().getRequestedBy());
    }

    @Test
    public void oldApprovalOrSuppressionPermissionDoesNotGrantDirectDeletion() {
        when(permissions.getAuthorization("12","patients","suppress")).thenReturn(new ModuleAuthorizationService.AuthorizationDecision(true,ModuleAuthorizationService.AuthorizationSource.MODULE_PERMISSION,true,Set.of()));
        when(permissions.getAuthorization("12","patients","approve-suppression")).thenReturn(new ModuleAuthorizationService.AuthorizationDecision(true,ModuleAuthorizationService.AuthorizationSource.MODULE_PERMISSION,true,Set.of()));
        assertThrows(AccessDeniedException.class,()->service.execute("patient","30",action("reason"),"12"));
        assertFalse(service.access("12").get("deletePatient"));
        assertFalse(service.access("12").containsKey("approveSuppression"));
        verify(dao,never()).purgePatient(anyString(),any(),any());
    }

    @Test
    public void directDeletionStillRequiresConfirmation() {
        assertThrows(IllegalArgumentException.class,
                () -> service.execute("patient", "30", new LifecycleAction("reason", "current", false), "10"));
        verify(dao, never()).purgePatient(anyString(), any(), any());
    }

    @Test
    public void emptyPatientIsPhysicallyDeletedWithExternalCopiesStillPending() {
        scope.externalTasks.add("record.lifecycle.externalCopiesReview");
        var result = service.execute("patient", "30", action("Erroneous registration"), "10");
        assertEquals("EXTERNAL_PENDING", result.get("status"));
        verify(dao).purgePatient(eq("30"), same(scope), any());
    }

    @Test
    public void restrictedLabPermissionCannotDeleteAnEntirePatient() {
        scope.labUnitIds.add("2");
        when(permissions.getAuthorization("12", "patients", "delete"))
                .thenReturn(new ModuleAuthorizationService.AuthorizationDecision(true,
                        ModuleAuthorizationService.AuthorizationSource.MODULE_PERMISSION, false, Set.of("1")));
        assertThrows(AccessDeniedException.class, () -> service.execute("patient", "30", action("reason"), "12"));
    }

    @Test
    public void scopedDeletionRoleCanDeleteWhenEveryAffectedUnitMatches() {
        scope.labUnitIds.add("1");
        scope.clinicalData = true;
        when(permissions.getAuthorization("12", "patients", "delete"))
                .thenReturn(new ModuleAuthorizationService.AuthorizationDecision(true,
                        ModuleAuthorizationService.AuthorizationSource.MODULE_PERMISSION, false, Set.of("1")));
        assertTrue(service.preview("patient", "30", "12").canDelete());
        service.execute("patient", "30", action("reason"), "12");
        verify(dao).purgePatient(eq("30"), same(scope), any());
    }

    @Test
    public void clinicalPatientOutsideTheRoleScopeIsNotExposedInPreview() {
        scope.labUnitIds.add("2");
        scope.clinicalData = true;
        when(permissions.getAuthorization("12", "patients", "delete"))
                .thenReturn(new ModuleAuthorizationService.AuthorizationDecision(true,
                        ModuleAuthorizationService.AuthorizationSource.MODULE_PERMISSION, false, Set.of("1")));
        assertThrows(AccessDeniedException.class, () -> service.preview("patient", "30", "12"));
    }

    @Test
    public void externalCopyFollowUpDoesNotRestoreAnyApprovalOperation() {
        var receipt = new RecordDeletionRequest();
        receipt.setId("receipt");
        receipt.setTargetId("30");
        receipt.setStatus("EXTERNAL_PENDING");
        receipt.setExternalTasks("[]");
        receipt.setManifest("{}");
        when(dao.externalFollowUpRecords()).thenReturn(List.of(receipt));
        var entry = service.externalFollowUp("10").get(0);
        assertFalse(entry.containsKey("canApprove"));
        assertFalse(entry.containsKey("canExecute"));
        assertEquals(true, entry.get("canResolve"));
    }

    @Test public void scopedPatientDeletionDoesNotGrantExternalFollowUpAccess() {
        when(permissions.getAuthorization("12","patients","delete")).thenReturn(new ModuleAuthorizationService.AuthorizationDecision(true,ModuleAuthorizationService.AuthorizationSource.MODULE_PERMISSION,false,Set.of("1")));
        assertTrue(service.access("12").get("deletePatient"));
        assertFalse(service.access("12").get("followUpDeletions"));
        assertTrue(service.access("10").get("followUpDeletions"));
        assertThrows(AccessDeniedException.class,()->service.externalFollowUp("12"));
        verify(dao,never()).externalFollowUpRecords();
    }
}
