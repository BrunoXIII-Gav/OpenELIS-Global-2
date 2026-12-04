package org.openelisglobal.sample.service;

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
import org.openelisglobal.sample.bean.SampleTypeAdditionalFieldPayload;
import org.openelisglobal.sample.dao.SampleItemAdditionalFieldValueDAO;
import org.openelisglobal.sample.dao.SampleTypeAdditionalFieldDefinitionDAO;
import org.openelisglobal.sample.dao.SampleTypeAdditionalFieldOptionDAO;
import org.openelisglobal.sample.valueholder.SampleItemAdditionalFieldValue;
import org.springframework.test.util.ReflectionTestUtils;

public class SampleAdditionalFieldRulesTest {
    private SampleTypeAdditionalFieldServiceImpl service;
    private SampleItemAdditionalFieldValueDAO values;
    private SampleTypeAdditionalFieldPayload trigger;
    private SampleTypeAdditionalFieldPayload detail;
    private List<SampleTypeAdditionalFieldPayload> fields;

    @Before
    public void setup() {
        service = new SampleTypeAdditionalFieldServiceImpl();
        values = mock(SampleItemAdditionalFieldValueDAO.class);
        ReflectionTestUtils.setField(service, "valueDAO", values);
        ReflectionTestUtils.setField(service, "definitionDAO", mock(SampleTypeAdditionalFieldDefinitionDAO.class));
        ReflectionTestUtils.setField(service, "optionDAO", mock(SampleTypeAdditionalFieldOptionDAO.class));
        ReflectionTestUtils.setField(service, "userFieldOptionResolver", mock(UserFieldOptionResolver.class));
        trigger = field(1, "selected", "BOOLEAN");
        detail = field(2, "detail", "TEXT");
        detail.setMetadataJson("{\"rules\":{\"visibleWhen\":[{\"fieldKey\":\"selected\",\"operator\":\"istrue\"}],"
                + "\"requiredWhen\":[{\"fieldKey\":\"selected\",\"operator\":\"istrue\"}]}}");
        fields = List.of(trigger, detail);
    }

    private SampleTypeAdditionalFieldPayload field(int id, String key, String type) {
        var field = new SampleTypeAdditionalFieldPayload();
        field.setId(id);
        field.setSampleTypeId("2");
        field.setFieldKey(key);
        field.setDisplayName(key);
        field.setFieldType(type);
        field.setRequired(false);
        field.setActive(true);
        return field;
    }

    @Test
    public void conditionsUseDefaultsAndKeepSamplesIndependent() {
        var unchecked = SampleAdditionalFieldRules.context(fields, Map.of());
        assertEquals("false", unchecked.get("selected"));
        assertFalse(SampleAdditionalFieldRules.visible(detail, unchecked));
        var checked = SampleAdditionalFieldRules.context(fields, Map.of("selected", "true"));
        assertTrue(SampleAdditionalFieldRules.visible(detail, checked));
        assertTrue(SampleAdditionalFieldRules.required(detail, checked));
        assertFalse(SampleAdditionalFieldRules.visible(detail, unchecked));
        trigger.setDefaultValue("true");
        assertTrue(SampleAdditionalFieldRules.visible(detail, SampleAdditionalFieldRules.context(fields, Map.of())));
    }

    @Test
    public void completionUsesConditionalRequirementsAndIgnoresHiddenRequiredFields() {
        detail.setRequired(true);
        assertTrue(SampleAdditionalFieldRules.complete(fields, Map.of("selected", "false")));
        assertFalse(SampleAdditionalFieldRules.complete(fields, Map.of("selected", "true")));
        assertTrue(SampleAdditionalFieldRules.complete(fields, Map.of("selected", "true", "detail", "Ready")));
        detail.setActive(false);
        assertTrue(SampleAdditionalFieldRules.complete(fields, Map.of("selected", "true")));
    }

    @Test
    public void allAndAnyUseTheSameOperatorsAsOrderConditions() {
        detail.setMetadataJson(
                "{\"rules\":{\"logic\":\"ANY\",\"visibleWhen\":[{\"fieldKey\":\"selected\",\"operator\":\"isfalse\"},"
                        + "{\"fieldKey\":\"procedure\",\"operator\":\"in\",\"values\":[\"lavage\",\"aspirate\"]}]}}");
        assertTrue(SampleAdditionalFieldRules.visible(detail, Map.of("selected", "true", "procedure", " LAVAGE ")));
        detail.setMetadataJson(detail.getMetadataJson().replace("ANY", "ALL"));
        assertFalse(SampleAdditionalFieldRules.visible(detail, Map.of("selected", "true", "procedure", "lavage")));
        assertTrue(SampleAdditionalFieldRules.visible(detail, Map.of("selected", "false", "procedure", "lavage")));
    }

    @Test
    public void metadataRejectsUnknownOtherSampleFieldsSelfReferencesAndUnsupportedOperators() {
        SampleAdditionalFieldRules.validate(detail.getMetadataJson(), "detail", Set.of("selected", "detail"));
        assertThrows(IllegalArgumentException.class,
                () -> SampleAdditionalFieldRules.validate(detail.getMetadataJson(), "detail", Set.of("detail")));
        assertThrows(IllegalArgumentException.class,
                () -> SampleAdditionalFieldRules.validate(detail.getMetadataJson(), "selected", Set.of("selected")));
        assertThrows(IllegalArgumentException.class, () -> SampleAdditionalFieldRules
                .validate(detail.getMetadataJson().replace("istrue", "script"), "detail", Set.of("selected")));
        assertThrows(IllegalArgumentException.class, () -> SampleAdditionalFieldRules
                .validate("{\"rules\":{\"visibleWhen\":true}}", "detail", Set.of("selected")));
        SampleAdditionalFieldRules.validate("{\"userDisplayMode\":\"BOTH\",\"tubeLabel\":{\"enabled\":true}}", "detail",
                Set.of());
    }

    @Test
    public void backendRejectsMissingConditionalValue() {
        assertThrows(LIMSRuntimeException.class, () -> service.validateAndPersistSampleItemValues("2", "8",
                Map.of("selected", "true"), "12", Map.of("2", fields)));
    }

    @Test
    public void emptyPayloadCannotBypassAConditionWithACheckedDefault() {
        trigger.setDefaultValue("true");
        assertThrows(LIMSRuntimeException.class,
                () -> service.validateAndPersistSampleItemValues("2", "8", Map.of(), "12", Map.of("2", fields)));
    }

    @Test
    public void emptyPayloadStillAllowsDeferringUnconditionalFields() {
        var deferred = field(3, "deferred", "TEXT");
        deferred.setRequired(true);
        service.validateAndPersistSampleItemValues("2", "8", Map.of(), "12",
                Map.of("2", List.of(trigger, detail, deferred)));
        assertFalse(SampleAdditionalFieldRules.complete(List.of(trigger, detail, deferred), Map.of()));
    }

    @Test
    public void partialPatchEvaluatesAgainstPreviouslySavedTrigger() {
        var saved = new SampleItemAdditionalFieldValue();
        saved.setFieldValue("true");
        when(values.findBySampleItemIdAndFieldDefinitionId(8, 1)).thenReturn(Optional.of(saved));
        assertThrows(LIMSRuntimeException.class, () -> service.validateAndPersistSampleItemValues("2", "8",
                Map.of("detail", ""), "12", Map.of("2", fields)));
    }

    @Test
    public void hiddenValuesAreNotValidatedDeletedOrOverwritten() {
        detail.setFieldType("NUMBER");
        detail.setRequired(true);
        var saved = new SampleItemAdditionalFieldValue();
        saved.setId(10);
        saved.setFieldValue("historical value");
        when(values.findBySampleItemIdAndFieldDefinitionId(8, 2)).thenReturn(Optional.of(saved));
        service.validateAndPersistSampleItemValues("2", "8", Map.of("selected", "false", "detail", "invalid number"),
                "12", Map.of("2", fields));
        assertEquals("historical value", saved.getFieldValue());
        verify(values, never()).delete(any());
        verify(values, never()).update(any());
    }

    @Test
    public void receptionCanStillSaveIncompleteSampleDataButCompletionIsFalse() {
        service.validateAndPersistSampleItemValues("2", "8", Map.of("selected", "true"), "12", Map.of("2", fields),
                false);
        assertFalse(SampleAdditionalFieldRules.complete(fields, Map.of("selected", "true")));
    }
}
