package org.openelisglobal.testadditionalfield.service;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.Before;
import org.junit.Test;
import org.openelisglobal.common.exception.LIMSRuntimeException;
import org.openelisglobal.common.service.UserFieldOptionResolver;
import org.openelisglobal.testadditionalfield.bean.TestAdditionalFieldPayload;
import org.openelisglobal.testadditionalfield.dao.AnalysisAdditionalFieldValueDAO;
import org.openelisglobal.testadditionalfield.dao.TestAdditionalFieldDefinitionDAO;
import org.openelisglobal.testadditionalfield.dao.TestAdditionalFieldOptionDAO;
import org.openelisglobal.testadditionalfield.valueholder.AnalysisAdditionalFieldValue;
import org.springframework.test.util.ReflectionTestUtils;

public class TestAdditionalFieldRulesTest {
    private TestAdditionalFieldServiceImpl service;
    private AnalysisAdditionalFieldValueDAO values;
    private TestAdditionalFieldPayload trigger;
    private TestAdditionalFieldPayload detail;
    private List<TestAdditionalFieldPayload> fields;

    @Before
    public void setup() {
        service = new TestAdditionalFieldServiceImpl();
        values = mock(AnalysisAdditionalFieldValueDAO.class);
        ReflectionTestUtils.setField(service, "valueDAO", values);
        ReflectionTestUtils.setField(service, "definitionDAO", mock(TestAdditionalFieldDefinitionDAO.class));
        ReflectionTestUtils.setField(service, "optionDAO", mock(TestAdditionalFieldOptionDAO.class));
        ReflectionTestUtils.setField(service, "userFieldOptionResolver", mock(UserFieldOptionResolver.class));
        trigger = field(1, "selected", "BOOLEAN");
        detail = field(2, "detail", "TEXT");
        detail.setMetadataJson("{\"rules\":{\"visibleWhen\":[{\"fieldKey\":\"selected\",\"operator\":\"istrue\"}],"
                + "\"requiredWhen\":[{\"fieldKey\":\"selected\",\"operator\":\"istrue\"}]}}");
        fields = List.of(trigger, detail);
    }

    private TestAdditionalFieldPayload field(int id, String key, String type) {
        var field = new TestAdditionalFieldPayload();
        field.setId(id);
        field.setTestId("2");
        field.setFieldKey(key);
        field.setDisplayName(key);
        field.setFieldType(type);
        field.setRequired(false);
        field.setActive(true);
        return field;
    }

    @Test
    public void conditionsUseDefaultsAndKeepAnalysesIndependent() {
        var unchecked = TestAdditionalFieldRules.context(fields, Map.of());
        assertEquals("false", unchecked.get("selected"));
        assertFalse(TestAdditionalFieldRules.visible(detail, unchecked));
        var checked = TestAdditionalFieldRules.context(fields, Map.of("selected", "true"));
        assertTrue(TestAdditionalFieldRules.visible(detail, checked));
        assertTrue(TestAdditionalFieldRules.required(detail, checked));
        assertFalse(TestAdditionalFieldRules.visible(detail, unchecked));
        trigger.setDefaultValue("true");
        assertTrue(TestAdditionalFieldRules.visible(detail, TestAdditionalFieldRules.context(fields, Map.of())));
    }

    @Test
    public void completionUsesConditionalRequirementsAndIgnoresHiddenRequiredFields() {
        detail.setRequired(true);
        assertTrue(TestAdditionalFieldRules.complete(fields, Map.of("selected", "false")));
        assertFalse(TestAdditionalFieldRules.complete(fields, Map.of("selected", "true")));
        assertTrue(TestAdditionalFieldRules.complete(fields, Map.of("selected", "true", "detail", "Ready")));
        detail.setActive(false);
        assertTrue(TestAdditionalFieldRules.complete(fields, Map.of("selected", "true")));
    }

    @Test
    public void allAndAnyUseTheSameOperatorsAsOrderConditions() {
        detail.setMetadataJson(
                "{\"rules\":{\"logic\":\"ANY\",\"visibleWhen\":[{\"fieldKey\":\"selected\",\"operator\":\"isfalse\"},"
                        + "{\"fieldKey\":\"procedure\",\"operator\":\"in\",\"values\":[\"lavage\",\"aspirate\"]}]}}");
        assertTrue(TestAdditionalFieldRules.visible(detail, Map.of("selected", "true", "procedure", " LAVAGE ")));
        detail.setMetadataJson(detail.getMetadataJson().replace("ANY", "ALL"));
        assertFalse(TestAdditionalFieldRules.visible(detail, Map.of("selected", "true", "procedure", "lavage")));
        assertTrue(TestAdditionalFieldRules.visible(detail, Map.of("selected", "false", "procedure", "lavage")));
    }

    @Test
    public void metadataRejectsUnknownOtherTestFieldsSelfReferencesAndUnsupportedOperators() {
        TestAdditionalFieldRules.validate(detail.getMetadataJson(), "detail", Set.of("selected", "detail"));
        assertThrows(IllegalArgumentException.class,
                () -> TestAdditionalFieldRules.validate(detail.getMetadataJson(), "detail", Set.of("detail")));
        assertThrows(IllegalArgumentException.class,
                () -> TestAdditionalFieldRules.validate(detail.getMetadataJson(), "selected", Set.of("selected")));
        assertThrows(IllegalArgumentException.class, () -> TestAdditionalFieldRules
                .validate(detail.getMetadataJson().replace("istrue", "script"), "detail", Set.of("selected")));
        assertThrows(IllegalArgumentException.class, () -> TestAdditionalFieldRules
                .validate("{\"rules\":{\"visibleWhen\":true}}", "detail", Set.of("selected")));
        TestAdditionalFieldRules.validate("{\"userDisplayMode\":\"BOTH\",\"tubeLabel\":{\"enabled\":true}}", "detail",
                Set.of());
    }

    @Test
    public void backendRejectsMissingConditionalValue() {
        assertThrows(LIMSRuntimeException.class, () -> service.validateAndPersistAnalysisValues("2", "8",
                Map.of("selected", "true"), "12", Map.of("2", fields), true));
    }

    @Test
    public void emptyPayloadCannotBypassAConditionWithACheckedDefault() {
        trigger.setDefaultValue("true");
        assertThrows(LIMSRuntimeException.class,
                () -> service.validateAndPersistAnalysisValues("2", "8", Map.of(), "12", Map.of("2", fields), true));
    }

    @Test
    public void emptyPayloadStillAllowsDeferringUnconditionalFields() {
        var deferred = field(3, "deferred", "TEXT");
        deferred.setRequired(true);
        service.validateAndPersistAnalysisValues("2", "8", Map.of(), "12",
                Map.of("2", List.of(trigger, detail, deferred)), false);
        assertFalse(TestAdditionalFieldRules.complete(List.of(trigger, detail, deferred), Map.of()));
    }

    @Test
    public void partialPatchEvaluatesAgainstPreviouslySavedTrigger() {
        var saved = new AnalysisAdditionalFieldValue();
        saved.setFieldValue("true");
        when(values.findByAnalysisIdAndFieldDefinitionId(8, 1)).thenReturn(Optional.of(saved));
        assertThrows(LIMSRuntimeException.class, () -> service.validateAndPersistAnalysisValues("2", "8",
                Map.of("detail", ""), "12", Map.of("2", fields), true));
    }

    @Test
    public void hiddenValuesAreNotValidatedDeletedOrOverwritten() {
        detail.setFieldType("NUMBER");
        detail.setRequired(true);
        var saved = new AnalysisAdditionalFieldValue();
        saved.setId(10);
        saved.setFieldValue("historical value");
        when(values.findByAnalysisIdAndFieldDefinitionId(8, 2)).thenReturn(Optional.of(saved));
        service.validateAndPersistAnalysisValues("2", "8", Map.of("selected", "false", "detail", "invalid number"),
                "12", Map.of("2", fields), true);
        assertEquals("historical value", saved.getFieldValue());
        verify(values, never()).delete(any());
        verify(values, never()).update(any());
    }

    @Test
    public void resultEntryCanSaveAPartialDraftWithoutAdvancingCompletion() {
        service.validateAndPersistAnalysisValues("2", "8", Map.of("selected", "true"), "12", Map.of("2", fields),
                false);
        assertFalse(TestAdditionalFieldRules.complete(fields, Map.of("selected", "true")));
    }

    @Test
    public void resultCompletionCombinesConditionsWithTubeActivation() {
        var controller = mock(org.openelisglobal.result.controller.rest.LogbookResultsRestController.class,
                CALLS_REAL_METHODS);
        var item = new org.openelisglobal.test.beanItems.TestResultItem();
        var tubes = field(3, "tubes", "NUMBER");
        tubes.setMetadataJson("{\"tubeSelector\":{\"enabled\":true}}");
        detail.setMetadataJson(detail.getMetadataJson().replace("{\"rules\":",
                "{\"tubeBlock\":{\"enabled\":true,\"activationCount\":2},\"rules\":"));
        item.setAdditionalFieldDefinitions(List.of(trigger, detail, tubes));
        item.setAdditionalFieldValues(Map.of("selected", "false", "tubes", "2"));
        assertEquals(true, ReflectionTestUtils.invokeMethod(controller, "hasCompleteAdditionalResultFields", item));
        item.setAdditionalFieldValues(Map.of("selected", "true", "tubes", "1"));
        assertEquals(true, ReflectionTestUtils.invokeMethod(controller, "hasCompleteAdditionalResultFields", item));
        item.setAdditionalFieldValues(Map.of("selected", "true", "tubes", "2"));
        assertEquals(false, ReflectionTestUtils.invokeMethod(controller, "hasCompleteAdditionalResultFields", item));
        item.setAdditionalFieldValues(Map.of("selected", "true", "tubes", "2", "detail", "Ready"));
        assertEquals(true, ReflectionTestUtils.invokeMethod(controller, "hasCompleteAdditionalResultFields", item));
    }
}
