package org.openelisglobal.security.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;
import org.openelisglobal.security.service.AuthorizationCatalogService.AuthorizationCatalog;
import org.openelisglobal.security.service.AuthorizationCatalogService.AuthorizationModule;

public class AuthorizationCatalogServiceTest {
    @Test
    public void patientValidationGroupAndFieldsAreConfigurable() {
        assertTrue(authorizationCatalogService.isKnownFieldGroup("patients", "patient-validations"));
        for (String tag : List.of("patient-history-validations", "patient-validation-validator",
                "patient-validation-date", "patient-validation-report"))
            assertTrue(authorizationCatalogService.isKnownFieldTag("patients", tag));
    }

    private final AuthorizationCatalogService authorizationCatalogService = new AuthorizationCatalogService();

    @Test
    public void getCatalog_includesThePrimaryAuthorizationModules() {
        AuthorizationCatalog catalog = authorizationCatalogService.getCatalog();

        assertEquals(List.of("sample-management", "orders", "patients", "results", "validation", "storage",
                "administration"), catalog.modules().stream().map(AuthorizationModule::key).toList());
    }

    @Test
    public void getCatalog_definesSampleManagementActionsAndFieldGroups() {
        AuthorizationModule sampleManagement = authorizationCatalogService.getCatalog().modules().stream()
                .filter(module -> "sample-management".equals(module.key())).findFirst().orElseThrow();

        assertEquals(List.of("read", "receive", "update", "void", "aliquot", "print", "export"),
                sampleManagement.actions().stream().map(action -> action.key()).toList());
        assertEquals(
                List.of("patient-identity", "patient-demographics", "reception", "collection", "clinical-data",
                        "tests-and-results"),
                sampleManagement.fieldGroups().stream().map(fieldGroup -> fieldGroup.key()).toList());
    }

    @Test
    public void getCatalog_definesValidationAsOneFinalOperation() {
        AuthorizationModule validation = authorizationCatalogService.getCatalog().modules().stream()
                .filter(module -> "validation".equals(module.key())).findFirst().orElseThrow();

        // Registering the delivery to the patient follows validation in the same
        // module; it is a separate action so roles grant it explicitly.
        assertEquals(List.of("read", "validate", "revoke", "deliver", "reopen-delivery"),
                validation.actions().stream().map(action -> action.key()).toList());
        assertTrue(authorizationCatalogService.isKnownPermission("validation", "deliver"));
        assertTrue(authorizationCatalogService.isKnownPermission("validation", "reopen-delivery"));
        assertFalse(authorizationCatalogService.isKnownPermission("administration", "reopen-delivery"));
        assertFalse(authorizationCatalogService.isKnownPermission("validation", "sign"));
    }

    @Test
    public void deletionAndAnnulmentHaveIndependentPermissionsWithoutApprovalActions() {
        assertTrue(authorizationCatalogService.isKnownPermission("patients", "delete"));
        assertFalse(authorizationCatalogService.isKnownPermission("patients", "suppress"));
        assertFalse(authorizationCatalogService.isKnownPermission("patients", "approve-suppression"));
        assertTrue(authorizationCatalogService.isKnownPermission("sample-management", "void"));
        assertTrue(authorizationCatalogService.isKnownPermission("orders", "void"));
        assertTrue(authorizationCatalogService.isKnownPermission("results", "void"));
        for (var module : authorizationCatalogService.getCatalog().modules()) {
            if (module.key().equals("sample-management") || module.key().equals("orders"))
                assertEquals(
                        module.key().equals("orders") ? "authorization.action.void-order"
                                : "authorization.action.void-sample",
                        module.actions().stream().filter(a -> a.key().equals("void")).findFirst().orElseThrow()
                                .labelKey());
        }
    }

    @Test
    public void getCatalog_doesNotExposeProfessionalProfilesAsAuthorization() {
        AuthorizationCatalog catalog = authorizationCatalogService.getCatalog();

        assertTrue(catalog.professionalProfileFlows().isEmpty());
    }
}
