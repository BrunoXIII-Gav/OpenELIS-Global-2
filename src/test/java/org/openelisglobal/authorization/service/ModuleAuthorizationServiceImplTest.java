package org.openelisglobal.authorization.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.openelisglobal.authorization.service.ModuleAuthorizationService.AuthorizationDecision;
import org.openelisglobal.authorization.service.ModuleAuthorizationService.AuthorizationSource;
import org.openelisglobal.authorization.valueholder.RoleFieldRestriction;
import org.openelisglobal.authorization.valueholder.RoleFieldTagRestriction;
import org.openelisglobal.authorization.valueholder.RoleModulePermission;
import org.openelisglobal.authorization.valueholder.RoleModulePermissionLabUnitScope;
import org.openelisglobal.common.constants.Constants;
import org.openelisglobal.common.constants.SystemPermission;
import org.openelisglobal.role.service.RoleService;
import org.openelisglobal.role.valueholder.Role;
import org.openelisglobal.security.service.AuthorizationCatalogService;
import org.openelisglobal.security.service.UserPermissionService;
import org.openelisglobal.userrole.service.UserRoleService;

@RunWith(MockitoJUnitRunner.class)
public class ModuleAuthorizationServiceImplTest {

    @Mock
    private AuthorizationCatalogService authorizationCatalogService;

    @Mock
    private RoleModulePermissionService roleModulePermissionService;

    @Mock
    private RoleFieldRestrictionService roleFieldRestrictionService;

    @Mock
    private RoleFieldTagRestrictionService roleFieldTagRestrictionService;

    @Mock
    private UserPermissionService userPermissionService;

    @Mock
    private UserRoleService userRoleService;

    @Mock
    private RoleService roleService;

    @InjectMocks
    private ModuleAuthorizationServiceImpl moduleAuthorizationService;

    @Before
    public void setUp() {
        when(authorizationCatalogService.isKnownPermission(anyString(), anyString())).thenReturn(true);
        when(userRoleService.getRoleIdsForUser("17")).thenReturn(List.of("12"));
    }

    @Test
    public void getAuthorization_usesExplicitPermissionAndLabUnitScope() {
        RoleModulePermission permission = permission("receive", false);
        RoleModulePermissionLabUnitScope scope = new RoleModulePermissionLabUnitScope();
        scope.setLabUnitId("neurogenetics");
        permission.addLabUnitScope(scope);
        when(roleModulePermissionService.getByRoleIdsAndModuleKey(List.of(12), "sample-management"))
                .thenReturn(List.of(permission));

        AuthorizationDecision decision = moduleAuthorizationService.getAuthorization("17", "sample-management",
                "receive");

        assertTrue(decision.allowed());
        assertEquals(AuthorizationSource.MODULE_PERMISSION, decision.source());
        assertTrue(decision.appliesToLabUnit("neurogenetics"));
        assertFalse(decision.appliesToLabUnit("chemistry"));
        verify(userPermissionService, never()).hasPermission("17", SystemPermission.SAMPLE_MANAGEMENT);
    }

    @Test
    public void getAuthorization_doesNotFallBackWhenModuleHasExplicitPermissions() {
        when(roleModulePermissionService.getByRoleIdsAndModuleKey(List.of(12), "sample-management"))
                .thenReturn(List.of(permission("update", true)));

        AuthorizationDecision decision = moduleAuthorizationService.getAuthorization("17", "sample-management",
                "receive");

        assertFalse(decision.allowed());
        assertEquals(AuthorizationSource.MODULE_PERMISSION, decision.source());
        verify(userPermissionService, never()).hasPermission("17", SystemPermission.SAMPLE_MANAGEMENT);
    }

    @Test
    public void getAuthorization_fallsBackToCurrentLegacyPermissionWithoutModulePermissions() {
        when(roleModulePermissionService.getByRoleIdsAndModuleKey(List.of(12), "sample-management"))
                .thenReturn(List.of());
        when(userPermissionService.hasPermission("17", SystemPermission.SAMPLE_MANAGEMENT)).thenReturn(true);

        AuthorizationDecision decision = moduleAuthorizationService.getAuthorization("17", "sample-management",
                "receive");

        assertTrue(decision.allowed());
        assertEquals(AuthorizationSource.LEGACY_PERMISSION, decision.source());
        verify(userPermissionService).hasPermission("17", SystemPermission.SAMPLE_MANAGEMENT);
    }

    @Test
    public void emptyCustomRoleDoesNotRecoverLegacySamplePermissions() {
        assignEmptyCustomRole("Vista Biologo Laboratorio");

        AuthorizationDecision decision = moduleAuthorizationService.getAuthorization("17", "sample-management",
                "receive");

        assertFalse(decision.allowed());
        assertEquals(AuthorizationSource.MODULE_PERMISSION, decision.source());
        verify(userPermissionService, never()).hasPermission("17", SystemPermission.SAMPLE_MANAGEMENT);
    }

    @Test
    public void emptyAdministratorCustomRoleDoesNotGrantImplicitOperations() {
        assignEmptyCustomRole("administrador");

        AuthorizationDecision decision = moduleAuthorizationService.getAuthorization("17", "results", "enter");

        assertFalse(decision.allowed());
        assertEquals(AuthorizationSource.MODULE_PERMISSION, decision.source());
        verify(userPermissionService, never()).hasPermission("17", SystemPermission.RESULTS);
    }

    @Test
    public void anotherAssignedRoleCanStillGrantAnExplicitAction() {
        when(userRoleService.getRoleIdsForUser("17")).thenReturn(List.of("12", "14"));
        RoleModulePermission granted = permission("update", true);
        granted.setRoleId(14);
        when(roleModulePermissionService.getByRoleIdsAndModuleKey(List.of(12, 14), "sample-management"))
                .thenReturn(List.of(granted));

        assertTrue(moduleAuthorizationService.hasPermission("17", "sample-management", "update"));
        assertFalse(moduleAuthorizationService.hasPermission("17", "sample-management", "receive"));
    }

    @Test
    public void permissionsInAnotherModuleCannotRestoreAnOmittedModule() {
        when(roleModulePermissionService.getByRoleId(12)).thenReturn(List.of(permission("read", true)));

        AuthorizationDecision decision = moduleAuthorizationService.getAuthorization("17", "results", "enter");

        assertFalse(decision.allowed());
        assertEquals(AuthorizationSource.MODULE_PERMISSION, decision.source());
        verify(userPermissionService, never()).hasPermission("17", SystemPermission.RESULTS);
    }

    @Test
    public void builtInAdministratorWithoutCustomRolesKeepsLegacyAccess() {
        Role group = new Role();
        group.setId("84");
        Role administrator = new Role();
        administrator.setId("12");
        administrator.setGroupingParent("1");
        administrator.setName(Constants.ROLE_GLOBAL_ADMIN);
        when(roleService.getRoleByName(Constants.CUSTOM_ROLES_GROUP)).thenReturn(group);
        when(roleService.getRoleById("12")).thenReturn(administrator);
        when(userPermissionService.hasPermission("17", SystemPermission.RESULTS)).thenReturn(true);
        AuthorizationDecision decision = moduleAuthorizationService.getAuthorization("17", "results", "enter");
        assertTrue(decision.allowed());
        assertEquals(AuthorizationSource.LEGACY_PERMISSION, decision.source());
    }

    @Test
    public void reopeningCanBeGrantedExplicitlyForOneLabUnitWithoutAdministration() {
        RoleModulePermission grant = permission("reopen-delivery", false);
        grant.setModuleKey("validation");
        RoleModulePermissionLabUnitScope scope = new RoleModulePermissionLabUnitScope();
        scope.setLabUnitId("56");
        grant.addLabUnitScope(scope);
        when(roleModulePermissionService.getByRoleIdsAndModuleKey(List.of(12), "validation"))
                .thenReturn(List.of(grant));

        AuthorizationDecision decision = moduleAuthorizationService.getAuthorization("17", "validation",
                "reopen-delivery");

        assertTrue(decision.allowed());
        assertTrue(decision.appliesToLabUnit("56"));
        assertFalse(decision.appliesToLabUnit("57"));
        assertFalse(moduleAuthorizationService.hasPermission("17", "validation", "deliver"));
        assertFalse(moduleAuthorizationService.hasPermission("17", "validation", "validate"));
        verify(userPermissionService, never()).hasPermission("17", SystemPermission.ADMINISTRATION);
    }

    @Test
    public void explicitValidationDoesNotGrantReopeningImplicitly() {
        RoleModulePermission grant = permission("validate", true);
        grant.setModuleKey("validation");
        when(roleModulePermissionService.getByRoleIdsAndModuleKey(List.of(12), "validation"))
                .thenReturn(List.of(grant));
        assertFalse(moduleAuthorizationService.hasPermission("17", "validation", "reopen-delivery"));
        verify(userPermissionService, never()).hasPermission("17", SystemPermission.ADMINISTRATION);
    }

    @Test
    public void legacyValidationAloneDoesNotGrantReopening() {
        assertFalse(moduleAuthorizationService.hasPermission("17", "validation", "reopen-delivery"));
        verify(userPermissionService).hasPermission("17", SystemPermission.ADMINISTRATION);
        verify(userPermissionService, never()).hasPermission("17", SystemPermission.VALIDATION);
    }

    @Test
    public void legacyAdministratorsKeepReopeningWithoutBroadeningLegacyValidators() {
        when(userPermissionService.hasPermission("17", SystemPermission.ADMINISTRATION)).thenReturn(true);
        assertTrue(moduleAuthorizationService.hasPermission("17", "validation", "reopen-delivery"));
    }

    @Test
    public void configuredAdministrationAloneCannotGrantReopening() {
        RoleModulePermission grant = permission("manage", true);
        grant.setModuleKey("administration");
        when(roleModulePermissionService.getByRoleId(12)).thenReturn(List.of(grant));

        assertFalse(moduleAuthorizationService.hasPermission("17", "validation", "reopen-delivery"));
        verify(userPermissionService, never()).hasPermission("17", SystemPermission.ADMINISTRATION);
    }

    @Test
    public void sampleAnnulmentDoesNotGrantOrderAnnulmentOrResultAnnulment() {
        var grant = permission("void", false);
        var scope = new RoleModulePermissionLabUnitScope();
        scope.setLabUnitId("56");
        grant.addLabUnitScope(scope);
        when(roleModulePermissionService.getByRoleIdsAndModuleKey(List.of(12), "sample-management"))
                .thenReturn(List.of(grant));
        when(roleModulePermissionService.getByRoleId(12)).thenReturn(List.of(grant));
        assertTrue(
                moduleAuthorizationService.getAuthorization("17", "sample-management", "void").appliesToLabUnit("56"));
        assertFalse(moduleAuthorizationService.hasPermission("17", "orders", "void"));
        assertFalse(moduleAuthorizationService.hasPermission("17", "results", "void"));
    }

    @Test
    public void orderAnnulmentDoesNotRequireOrGrantSampleAnnulment() {
        var grant = permission("void", true);
        grant.setModuleKey("orders");
        when(roleModulePermissionService.getByRoleIdsAndModuleKey(List.of(12), "orders")).thenReturn(List.of(grant));
        when(roleModulePermissionService.getByRoleId(12)).thenReturn(List.of(grant));
        assertTrue(moduleAuthorizationService.hasPermission("17", "orders", "void"));
        assertFalse(moduleAuthorizationService.hasPermission("17", "sample-management", "void"));
        assertFalse(moduleAuthorizationService.hasPermission("17", "results", "void"));
    }

    @Test public void legacyOrderEditingDoesNotGrantEitherCascadeAnnulment() {
        when(userPermissionService.hasPermission("17",SystemPermission.ORDER_EDIT)).thenReturn(true);
        assertTrue(moduleAuthorizationService.hasPermission("17","orders","update"));
        assertFalse(moduleAuthorizationService.hasPermission("17","orders","void"));
        assertFalse(moduleAuthorizationService.hasPermission("17","sample-management","void"));
    }

    private void assignEmptyCustomRole(String name) {
        Role group = new Role();
        group.setId("84");
        Role assigned = new Role();
        assigned.setId("12");
        assigned.setName(name);
        assigned.setGroupingParent("84");
        when(roleService.getRoleByName(Constants.CUSTOM_ROLES_GROUP)).thenReturn(group);
        when(roleService.getRoleById("12")).thenReturn(assigned);
    }

    @Test
    public void getRestrictedFieldGroupKeys_returnsRestrictionsFromAssignedRoles() {
        RoleFieldRestriction restriction = new RoleFieldRestriction();
        restriction.setRoleId(12);
        restriction.setModuleKey("sample-management");
        restriction.setFieldGroupKey("patient-identity");
        when(userPermissionService.hasPermission("17", SystemPermission.GLOBAL_ADMIN)).thenReturn(false);
        when(roleFieldRestrictionService.getByRoleIdsAndModuleKey(List.of(12), "sample-management"))
                .thenReturn(List.of(restriction));

        assertTrue(moduleAuthorizationService.getRestrictedFieldGroupKeys("17", "sample-management")
                .contains("patient-identity"));
    }

    @Test
    public void getRestrictedFieldTagKeys_returnsRestrictionsFromAssignedRoles() {
        RoleFieldTagRestriction restriction = new RoleFieldTagRestriction();
        restriction.setRoleId(12);
        restriction.setModuleKey("sample-management");
        restriction.setFieldTagKey("quantity");
        when(userPermissionService.hasPermission("17", SystemPermission.GLOBAL_ADMIN)).thenReturn(false);
        when(roleFieldTagRestrictionService.getByRoleIdsAndModuleKey(List.of(12), "sample-management"))
                .thenReturn(List.of(restriction));

        assertTrue(
                moduleAuthorizationService.getRestrictedFieldTagKeys("17", "sample-management").contains("quantity"));
    }

    private RoleModulePermission permission(String actionKey, boolean allLabUnits) {
        RoleModulePermission permission = new RoleModulePermission();
        permission.setRoleId(12);
        permission.setModuleKey("sample-management");
        permission.setActionKey(actionKey);
        permission.setAllLabUnits(allLabUnits);
        return permission;
    }
}
