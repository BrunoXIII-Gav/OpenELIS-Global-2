package org.openelisglobal.testadditionalfield.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.openelisglobal.common.documentupload.TemporaryDocumentUploadPayload;
import org.openelisglobal.common.documentupload.TemporaryDocumentUploadService;
import org.openelisglobal.common.exception.LIMSRuntimeException;
import org.openelisglobal.common.service.UserFieldOptionResolver;
import org.openelisglobal.systemuser.service.SystemUserService;
import org.openelisglobal.test.beanItems.TestResultItem;
import org.openelisglobal.testadditionalfield.bean.AnalysisFieldSnapshot;
import org.openelisglobal.testadditionalfield.bean.TestAdditionalFieldOptionPayload;
import org.openelisglobal.testadditionalfield.bean.TestAdditionalFieldPayload;
import org.openelisglobal.testadditionalfield.dao.AnalysisAdditionalFieldValueDAO;
import org.openelisglobal.testadditionalfield.dao.TestAdditionalFieldDefinitionDAO;
import org.openelisglobal.testadditionalfield.dao.TestAdditionalFieldOptionDAO;
import org.openelisglobal.testadditionalfield.util.FieldVersion;
import org.openelisglobal.testadditionalfield.valueholder.AnalysisAdditionalFieldValue;
import org.openelisglobal.testadditionalfield.valueholder.TestAdditionalFieldDefinition;
import org.openelisglobal.testadditionalfield.valueholder.TestAdditionalFieldDefinition.FieldType;
import org.openelisglobal.testadditionalfield.valueholder.TestAdditionalFieldOption;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class TestAdditionalFieldServiceImpl implements TestAdditionalFieldService {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final Pattern FIELD_KEY_PATTERN = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_\\-]{1,79}$");
    private static final DateTimeFormatter DATE_TIME_MINUTES = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final DateTimeFormatter DATE_TIME_SECONDS = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final DateTimeFormatter DATE_TIME_WITH_SPACE_SECONDS = DateTimeFormatter
            .ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final Set<FieldType> OPTION_TYPES = Set.of(FieldType.SELECT, FieldType.RADIO, FieldType.MULTISELECT,
            FieldType.USER);
    private static final Set<FieldType> STATIC_OPTION_TYPES = Set.of(FieldType.SELECT, FieldType.RADIO,
            FieldType.MULTISELECT);
    private static final String ENTRY_SCOPE_OFFICIAL = "OFFICIAL";
    private static final String ENTRY_SCOPE_PRELIMINARY = "PRELIMINARY";
    private static final String DEFAULT_RESULT_BLOCK_NAME = "Official";
    private static final String DEFAULT_PRELIMINARY_BLOCK_NAME = "Preliminary";
    private static final String META_RESULT_BLOCK = "resultBlock";
    private static final String META_ENTRY_SCOPE = "entryScope";
    private static final String META_INCLUDE_IN_VALIDATION = "includeInValidation";
    private static final String META_TUBE_SELECTOR = "tubeSelector";
    private static final String META_TUBE_BLOCK = "tubeBlock";
    private static final String META_TUBE_QUANTITY_SOURCE = "tubeQuantitySource";
    private static final int DEFAULT_DOCUMENT_MAX_SIZE_MB = 10;
    private static final String DEFAULT_DOCUMENT_MIME_TYPE = "application/pdf";

    @Autowired
    private TestAdditionalFieldDefinitionDAO definitionDAO;

    @Autowired
    private TestAdditionalFieldOptionDAO optionDAO;

    @Autowired
    private AnalysisAdditionalFieldValueDAO valueDAO;

    @Autowired
    private SystemUserService systemUserService;

    @Autowired
    private UserFieldOptionResolver userFieldOptionResolver;

    @Autowired
    private TemporaryDocumentUploadService temporaryDocumentUploadService;

    @Autowired
    private TestDocumentFileService documentFiles;

    @Override
    @Transactional(readOnly = true)
    public List<TestAdditionalFieldPayload> getFieldsForTest(String testId, boolean includeInactive,
            boolean resolveUserOptions) {
        Integer numericTestId = parseNumericId(testId, "testId");
        List<TestAdditionalFieldDefinition> definitions = collapseDuplicateDefinitions(
                definitionDAO.findByTestId(numericTestId, includeInactive));
        if (definitions.isEmpty()) {
            return Collections.emptyList();
        }

        List<Integer> definitionIds = definitions.stream().map(TestAdditionalFieldDefinition::getId)
                .collect(Collectors.toList());
        List<TestAdditionalFieldOption> options = optionDAO.findByDefinitionIds(definitionIds, false);

        return mapDefinitionsToPayload(definitions, options, resolveUserOptions);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, List<TestAdditionalFieldPayload>> getActiveFieldsForTests(List<String> testIds) {
        Map<String, List<TestAdditionalFieldPayload>> result = new HashMap<>();
        if (testIds == null || testIds.isEmpty()) {
            return result;
        }

        List<Integer> numericIds = new ArrayList<>();
        for (String testId : new LinkedHashSet<>(testIds)) {
            if (StringUtils.isBlank(testId)) {
                continue;
            }
            Integer numericId = parseNumericId(testId, "testId");
            numericIds.add(numericId);
            result.put(testId, new ArrayList<>());
        }

        if (numericIds.isEmpty()) {
            return result;
        }

        List<TestAdditionalFieldDefinition> definitions = collapseDuplicateDefinitions(
                definitionDAO.findByTestIds(numericIds, true));
        if (definitions.isEmpty()) {
            return result;
        }

        List<Integer> definitionIds = definitions.stream().map(TestAdditionalFieldDefinition::getId)
                .collect(Collectors.toList());
        List<TestAdditionalFieldOption> options = optionDAO.findByDefinitionIds(definitionIds, false);

        Map<Integer, List<TestAdditionalFieldPayload>> byTestId = mapDefinitionsToPayload(definitions, options, true)
                .stream().collect(Collectors.groupingBy(payload -> Integer.valueOf(payload.getTestId())));

        for (Integer numericId : numericIds) {
            String key = String.valueOf(numericId);
            result.put(key, byTestId.getOrDefault(numericId, Collections.emptyList()));
        }

        return result;
    }

    @Override
    public void replaceFieldsForTest(String testId, List<TestAdditionalFieldPayload> payloads, String currentUserId) {
        Integer numericTestId = parseNumericId(testId, "testId");
        List<TestAdditionalFieldDefinition> existingDefinitions = definitionDAO.findByTestId(numericTestId, true);
        List<TestAdditionalFieldDefinition> canonicalDefinitions = collapseDuplicateDefinitions(existingDefinitions);

        Map<Integer, TestAdditionalFieldDefinition> existingById = existingDefinitions.stream()
                .collect(Collectors.toMap(TestAdditionalFieldDefinition::getId, d -> d));
        Map<String, TestAdditionalFieldDefinition> existingByFieldKey = canonicalDefinitions.stream().collect(Collectors
                .toMap(d -> StringUtils.trimToEmpty(d.getFieldKey()).toLowerCase(), d -> d, (left, right) -> left));

        Set<Integer> touchedDefinitionIds = new HashSet<>();
        Set<String> payloadFieldKeys = new HashSet<>();

        int fallbackSortOrder = 1;
        List<TestAdditionalFieldPayload> safePayloads = payloads == null ? Collections.emptyList() : payloads;
        List<TestAdditionalFieldPayload> ruleDefinitions = new ArrayList<>();
        for (TestAdditionalFieldPayload payload : safePayloads) {
            if (payload == null || StringUtils.isBlank(payload.getDisplayName()))
                continue;
            TestAdditionalFieldPayload ruleDefinition = new TestAdditionalFieldPayload();
            ruleDefinition.setFieldKey(normalizeFieldKey(payload.getFieldKey(), payload.getDisplayName()));
            ruleDefinition.setFieldType(payload.getFieldType());
            ruleDefinition.setActive(payload.getActive());
            ruleDefinition.setMetadataJson(payload.getMetadataJson());
            ruleDefinitions.add(ruleDefinition);
        }
        TestAdditionalFieldRules.validateDefinitions(ruleDefinitions);
        for (TestAdditionalFieldPayload payload : safePayloads) {
            if (payload == null || StringUtils.isBlank(payload.getDisplayName())) {
                continue;
            }

            String normalizedFieldKey = normalizeFieldKey(payload.getFieldKey(), payload.getDisplayName());
            validateFieldKey(normalizedFieldKey);
            if (!payloadFieldKeys.add(normalizedFieldKey)) {
                throw new IllegalArgumentException("Duplicate field key in payload: " + normalizedFieldKey);
            }

            TestAdditionalFieldDefinition definition = null;
            if (payload.getId() != null) {
                definition = existingById.get(payload.getId());
            }
            if (definition == null) {
                definition = existingByFieldKey.get(normalizedFieldKey.toLowerCase());
            }
            // Display names are labels and may repeat across independent fields.
            // Only the ID or key within this test identifies an existing definition.
            if (definition == null) {
                // Defensive DB lookup to avoid duplicate inserts when payload does
                // not carry IDs for existing fields in modify flow.
                definition = definitionDAO.findByTestIdAndFieldKey(numericTestId, normalizedFieldKey).orElse(null);
            }
            if (definition == null) {
                definition = new TestAdditionalFieldDefinition();
                definition.setTestId(numericTestId);
            }

            FieldType fieldType = parseFieldType(
                    StringUtils.defaultIfBlank(payload.getFieldType(), FieldType.TEXT.name()));
            boolean hasSavedValues = definition.getId() != null && hasSavedValues(definition.getId());
            if (hasSavedValues) {
                FieldType existingFieldType = parseFieldType(definition.getFieldType());
                if (fieldType != existingFieldType) {
                    throw new IllegalStateException(
                            "This field already has saved data and its type cannot be changed.");
                }
            }
            if (definition.getId() != null && payload.getOptions() != null && isStaticOptionFieldType(fieldType)) {
                validateOptionChanges(definition.getId(), payload.getOptions(), hasSavedValues);
            }
            definition.setFieldKey(normalizedFieldKey);
            definition.setDisplayName(payload.getDisplayName().trim());
            definition.setFieldType(fieldType.name());
            definition.setRequired(Boolean.TRUE.equals(payload.getRequired()));
            definition.setActive(payload.getActive() == null || payload.getActive());
            definition.setSortOrder(
                    payload.getSortOrder() == null ? fallbackSortOrder : Math.max(payload.getSortOrder(), 0));
            definition.setDefaultValue(StringUtils.defaultIfBlank(payload.getDefaultValue(), null));
            definition.setMaxLength(payload.getMaxLength());
            userFieldOptionResolver.validateConfiguration(definition.getFieldType(), payload.getMetadataJson(),
                    "results");
            definition.setMetadataJson(StringUtils.defaultIfBlank(payload.getMetadataJson(), null));
            definition.setSysUserId(currentUserId);

            if (definition.getId() == null) {
                try {
                    Integer createdId = definitionDAO.insert(definition);
                    definition.setId(createdId);
                } catch (RuntimeException insertFailure) {
                    // If insert fails due to unique(test_id, field_key),
                    // ensure the failed transient entity is evicted so it is not
                    // retried again on transaction flush.
                    definitionDAO.evict(definition);

                    // Defensive upsert fallback:
                    // if unique(test_id, field_key) already exists, use that row and update it.
                    Optional<TestAdditionalFieldDefinition> existingSameKey = definitionDAO
                            .findByTestIdAndFieldKey(numericTestId, normalizedFieldKey);
                    if (existingSameKey.isEmpty()) {
                        throw insertFailure;
                    }
                    definition = existingSameKey.get();
                    definition.setDisplayName(payload.getDisplayName().trim());
                    definition.setFieldType(fieldType.name());
                    definition.setRequired(Boolean.TRUE.equals(payload.getRequired()));
                    definition.setActive(payload.getActive() == null || payload.getActive());
                    definition.setSortOrder(
                            payload.getSortOrder() == null ? fallbackSortOrder : Math.max(payload.getSortOrder(), 0));
                    definition.setDefaultValue(StringUtils.defaultIfBlank(payload.getDefaultValue(), null));
                    definition.setMaxLength(payload.getMaxLength());
                    userFieldOptionResolver.validateConfiguration(definition.getFieldType(), payload.getMetadataJson(),
                            "results");
                    definition.setMetadataJson(StringUtils.defaultIfBlank(payload.getMetadataJson(), null));
                    definition.setSysUserId(currentUserId);
                    definitionDAO.update(definition);
                }
            } else {
                definitionDAO.update(definition);
            }

            if (isStaticOptionFieldType(fieldType) && payload.getOptions() != null) {
                upsertOptionsForDefinition(definition.getId(), payload.getOptions(), currentUserId);
            } else if (!isStaticOptionFieldType(fieldType)) {
                deactivateAllOptions(definition.getId(), currentUserId);
            }

            touchedDefinitionIds.add(definition.getId());
            fallbackSortOrder++;
        }

        for (TestAdditionalFieldDefinition existingDefinition : existingDefinitions) {
            if (!touchedDefinitionIds.contains(existingDefinition.getId())) {
                existingDefinition.setActive(false);
                existingDefinition.setSysUserId(currentUserId);
                definitionDAO.update(existingDefinition);
                deactivateAllOptions(existingDefinition.getId(), currentUserId);
            }
        }
    }

    @Override
    public void replaceFieldsForTests(List<String> testIds, List<TestAdditionalFieldPayload> payloads,
            String currentUserId) {
        if (testIds == null || testIds.isEmpty()) {
            return;
        }

        for (String testId : new LinkedHashSet<>(testIds)) {
            if (StringUtils.isBlank(testId)) {
                continue;
            }
            replaceFieldsForTest(testId, payloads, currentUserId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, String> getAnalysisValuesForFields(String analysisId,
            List<TestAdditionalFieldPayload> fieldDefinitions) {
        return getAnalysisFieldSnapshot(analysisId, fieldDefinitions).values();
    }

    @Override
    @Transactional(readOnly = true)
    public AnalysisFieldSnapshot getAnalysisFieldSnapshot(String analysisId,
            List<TestAdditionalFieldPayload> definitions) {
        Map<String, String> values = new HashMap<>();
        Map<String, String> versions = new HashMap<>();
        if (definitions != null && !definitions.isEmpty() && StringUtils.isNotBlank(analysisId)) {
            List<Integer> ids = definitions.stream().map(TestAdditionalFieldPayload::getId).toList();
            Map<Integer, AnalysisAdditionalFieldValue> rows = valueDAO
                    .findByAnalysisIdAndFieldDefinitionIds(parseNumericId(analysisId, "analysisId"), ids).stream()
                    .collect(Collectors.toMap(AnalysisAdditionalFieldValue::getFieldDefinitionId, v -> v));
            for (TestAdditionalFieldPayload definition : definitions) {
                AnalysisAdditionalFieldValue row = rows.get(definition.getId());
                if (row != null) {
                    values.put(definition.getFieldKey(), row.getFieldValue());
                }
                versions.put(definition.getFieldKey(), FieldVersion.of(row));
            }
        }
        return new AnalysisFieldSnapshot(values, versions);
    }

    @Override
    public void prepareConcurrentUpdates(List<TestResultItem> items) {
        List<String> ids = items.stream().map(TestResultItem::getAnalysisId).filter(StringUtils::isNotBlank).distinct()
                .sorted().toList();
        valueDAO.lockAnalyses(ids);
        List<String> testIds = items.stream().map(TestResultItem::getTestId).filter(StringUtils::isNotBlank).distinct()
                .toList();
        Map<String, List<TestAdditionalFieldPayload>> definitionsByTest = getActiveFieldsForTests(testIds);
        List<AdditionalFieldConflictException.Conflict> conflicts = new ArrayList<>();
        for (TestResultItem item : items) {
            List<TestAdditionalFieldPayload> definitions = definitionsByTest.getOrDefault(item.getTestId(), List.of());
            Map<String, TestAdditionalFieldPayload> byKey = definitions.stream()
                    .collect(Collectors.toMap(TestAdditionalFieldPayload::getFieldKey, d -> d));
            Map<String, String> submitted = item.getAdditionalFieldValues();
            if (!byKey.keySet().containsAll(submitted.keySet())) {
                throw new IllegalArgumentException("Unknown additional field key for test " + item.getTestId());
            }
            var current = getAnalysisFieldSnapshot(item.getAnalysisId(), definitions);
            Map<String, String> changes = new HashMap<>();
            for (Map.Entry<String, String> entry : submitted.entrySet()) {
                String key = entry.getKey();
                String expected = item.getAdditionalFieldVersions() == null ? null
                        : item.getAdditionalFieldVersions().get(key);
                if (expected == null) {
                    throw new AdditionalFieldConflictException("RESULT_FIELD_SNAPSHOT_REQUIRED", List.of());
                }
                // Full older clients may submit unchanged values. They must not
                // write them back over changes made since their own snapshot.
                if (FieldVersion.unchanged(expected, entry.getValue())) {
                    continue;
                }
                if (!expected.equals(current.versions().get(key))) {
                    conflicts.add(new AdditionalFieldConflictException.Conflict(item.getAnalysisId(), key,
                            byKey.get(key).getDisplayName(), current.values().get(key), current.versions().get(key)));
                }
                changes.put(key, entry.getValue());
            }
            Map<String, String> merged = new HashMap<>(current.values());
            merged.putAll(changes);
            item.setAdditionalFieldValues(merged);
            item.setAdditionalFieldChanges(changes);
            item.setAdditionalFieldDefinitions(definitions);
        }
        if (!conflicts.isEmpty()) {
            throw new AdditionalFieldConflictException("RESULT_FIELD_CONFLICT", conflicts);
        }
    }

    @Override
    public void validateAndPersistAnalysisValues(String testId, String analysisId, Map<String, String> fieldValues,
            String currentUserId, Map<String, List<TestAdditionalFieldPayload>> activeFieldsByTestCache,
            boolean enforceRequired) {
        List<TestAdditionalFieldPayload> fieldDefinitions = null;
        if (activeFieldsByTestCache != null) {
            fieldDefinitions = activeFieldsByTestCache.get(testId);
            if (fieldDefinitions == null && StringUtils.isNotBlank(testId)) {
                fieldDefinitions = activeFieldsByTestCache.get(String.valueOf(parseNumericId(testId, "testId")));
            }
        }

        if (fieldDefinitions == null) {
            fieldDefinitions = getFieldsForTest(testId, false, true);
        }

        if (fieldDefinitions == null || fieldDefinitions.isEmpty()) {
            if (fieldValues != null && !fieldValues.isEmpty()) {
                throw new IllegalArgumentException("Additional field definitions unavailable for test " + testId);
            }
            return;
        }
        if (fieldDefinitions.stream()
                .anyMatch(d -> !String.valueOf(parseNumericId(testId, "testId")).equals(d.getTestId()))) {
            throw new IllegalArgumentException("Additional field definition belongs to another test");
        }

        Integer analysisNumericId = parseNumericId(analysisId, "analysisId");
        Set<String> knownFieldKeys = fieldDefinitions.stream().map(TestAdditionalFieldPayload::getFieldKey)
                .filter(StringUtils::isNotBlank).collect(Collectors.toSet());

        if (fieldValues != null) {
            for (String providedKey : fieldValues.keySet()) {
                if (!knownFieldKeys.contains(providedKey)) {
                    throw new IllegalArgumentException(
                            "Unknown additional field key for test " + testId + ": " + providedKey);
                }
            }
        }

        Map<String, Optional<AnalysisAdditionalFieldValue>> existingValues = new HashMap<>();
        Map<String, String> conditionValues = new HashMap<>();
        for (TestAdditionalFieldPayload definition : fieldDefinitions) {
            Optional<AnalysisAdditionalFieldValue> saved = valueDAO
                    .findByAnalysisIdAndFieldDefinitionId(analysisNumericId, definition.getId());
            existingValues.put(definition.getFieldKey(), saved);
            saved.ifPresent(value -> conditionValues.put(definition.getFieldKey(), value.getFieldValue()));
        }
        if (fieldValues != null)
            conditionValues.putAll(fieldValues);
        Map<String, String> conditionContext = TestAdditionalFieldRules.context(fieldDefinitions, conditionValues);

        for (TestAdditionalFieldPayload fieldDefinition : fieldDefinitions) {
            Optional<AnalysisAdditionalFieldValue> existingValue = existingValues.get(fieldDefinition.getFieldKey());
            // Conditional hiding never clears historical answers, even on full-form saves.
            if (!TestAdditionalFieldRules.visible(fieldDefinition, conditionContext))
                continue;

            boolean keyProvided = fieldValues != null && fieldValues.containsKey(fieldDefinition.getFieldKey());
            String rawValue = keyProvided ? fieldValues.get(fieldDefinition.getFieldKey()) : null;
            String previousValue = existingValue.map(AnalysisAdditionalFieldValue::getFieldValue).orElse(null);
            String normalizedValue = "DOCUMENT".equals(fieldDefinition.getFieldType()) && keyProvided
                    ? normalizeDocumentChange(fieldDefinition, analysisNumericId, rawValue, previousValue,
                            currentUserId)
                    : normalizeAndValidateValue(fieldDefinition, rawValue, previousValue);

            if (!keyProvided && existingValue.isPresent()) {
                normalizedValue = StringUtils.trimToNull(existingValue.get().getFieldValue());
            }

            if (normalizedValue == null && StringUtils.isNotBlank(fieldDefinition.getDefaultValue())) {
                normalizedValue = normalizeAndValidateValue(fieldDefinition, fieldDefinition.getDefaultValue(), null);
            }

            userFieldOptionResolver.validateAssignment(fieldDefinition.getFieldType(),
                    fieldDefinition.getMetadataJson(), "results", testId, normalizedValue,
                    existingValue.map(AnalysisAdditionalFieldValue::getFieldValue).orElse(null));

            boolean fieldVisible = isFieldVisible(fieldDefinition, fieldDefinitions, conditionContext);
            if (normalizedValue == null) {
                if (fieldVisible && enforceRequired
                        && TestAdditionalFieldRules.required(fieldDefinition, conditionContext)) {
                    throw new LIMSRuntimeException("Additional field is required: "
                            + StringUtils.defaultString(fieldDefinition.getDisplayName()));
                }

                if (keyProvided && existingValue.isPresent()
                        && !java.util.Objects.equals("", existingValue.get().getFieldValue())) {
                    AnalysisAdditionalFieldValue existing = existingValue.get();
                    existing.setFieldValue("");
                    existing.setSysUserId(currentUserId);
                    valueDAO.update(existing);
                }
                continue;
            }

            if (existingValue.isPresent()
                    && java.util.Objects.equals(existingValue.get().getFieldValue(), normalizedValue)) {
                continue;
            }
            AnalysisAdditionalFieldValue valueEntity = existingValue.orElseGet(AnalysisAdditionalFieldValue::new);
            valueEntity.setAnalysisId(analysisNumericId);
            valueEntity.setFieldDefinitionId(fieldDefinition.getId());
            valueEntity.setFieldValue(normalizedValue);
            valueEntity.setSysUserId(currentUserId);

            if (valueEntity.getId() == null) {
                valueDAO.insert(valueEntity);
            } else {
                valueDAO.update(valueEntity);
            }
        }
    }

    @Override
    public TestAdditionalFieldPayload createField(TestAdditionalFieldPayload payload, String currentUserId) {
        validatePayloadRequiredValues(payload);
        Integer testNumericId = parseNumericId(payload.getTestId(), "testId");
        String normalizedFieldKey = normalizeFieldKey(payload.getFieldKey(), payload.getDisplayName());
        validateFieldKey(normalizedFieldKey);

        validateFieldConditions(testNumericId, normalizedFieldKey, payload);

        Optional<TestAdditionalFieldDefinition> existing = definitionDAO.findByTestIdAndFieldKey(testNumericId,
                normalizedFieldKey);
        if (existing.isPresent()) {
            throw new IllegalArgumentException("Field key already exists for selected test: " + normalizedFieldKey);
        }

        FieldType fieldType = parseFieldType(payload.getFieldType());
        TestAdditionalFieldDefinition definition = new TestAdditionalFieldDefinition();
        definition.setTestId(testNumericId);
        definition.setFieldKey(normalizedFieldKey);
        definition.setDisplayName(payload.getDisplayName().trim());
        definition.setFieldType(fieldType.name());
        definition.setRequired(Boolean.TRUE.equals(payload.getRequired()));
        definition.setActive(payload.getActive() == null || payload.getActive());
        definition.setSortOrder(
                payload.getSortOrder() == null ? getNextSortOrder(testNumericId) : Math.max(payload.getSortOrder(), 0));
        definition.setDefaultValue(StringUtils.defaultIfBlank(payload.getDefaultValue(), null));
        definition.setMaxLength(payload.getMaxLength());
        userFieldOptionResolver.validateConfiguration(definition.getFieldType(), payload.getMetadataJson(), "results");
        definition.setMetadataJson(StringUtils.defaultIfBlank(payload.getMetadataJson(), null));
        definition.setSysUserId(currentUserId);

        Integer definitionId = definitionDAO.insert(definition);
        saveOptionsForDefinition(definitionId, payload.getOptions(), fieldType, currentUserId);

        return getFieldById(definitionId, true);
    }

    @Override
    public TestAdditionalFieldPayload updateField(Integer fieldId, TestAdditionalFieldPayload payload,
            String currentUserId) {
        if (fieldId == null) {
            throw new IllegalArgumentException("fieldId is required");
        }

        TestAdditionalFieldDefinition definition = definitionDAO.get(fieldId)
                .orElseThrow(() -> new IllegalArgumentException("Field definition not found: " + fieldId));
        validateFieldConditions(definition.getTestId(), definition.getFieldKey(), payload);
        boolean hasSavedValues = hasSavedValues(fieldId);
        FieldType existingFieldType = parseFieldType(definition.getFieldType());
        FieldType requestedFieldType = payload.getFieldType() == null ? existingFieldType
                : parseFieldType(payload.getFieldType());

        if (hasSavedValues && requestedFieldType != existingFieldType) {
            throw new IllegalStateException("This field already has saved data and its type cannot be changed.");
        }
        if (payload.getOptions() != null && isStaticOptionFieldType(requestedFieldType)) {
            validateOptionChanges(fieldId, payload.getOptions(), hasSavedValues);
        }

        if (StringUtils.isNotBlank(payload.getDisplayName())) {
            definition.setDisplayName(payload.getDisplayName().trim());
        }

        if (payload.getFieldType() != null) {
            FieldType fieldType = parseFieldType(payload.getFieldType());
            definition.setFieldType(fieldType.name());

            if (!isStaticOptionFieldType(fieldType)) {
                deactivateAllOptions(fieldId, currentUserId);
            }
        }

        if (payload.getRequired() != null) {
            definition.setRequired(payload.getRequired());
        }
        if (payload.getActive() != null) {
            definition.setActive(payload.getActive());
        }
        if (payload.getSortOrder() != null) {
            definition.setSortOrder(Math.max(payload.getSortOrder(), 0));
        }
        if (payload.getDefaultValue() != null) {
            definition.setDefaultValue(StringUtils.defaultIfBlank(payload.getDefaultValue(), null));
        }
        if (payload.getMaxLength() != null) {
            definition.setMaxLength(payload.getMaxLength());
        }
        if (payload.getMetadataJson() != null) {
            userFieldOptionResolver.validateConfiguration(definition.getFieldType(), payload.getMetadataJson(),
                    "results");
            definition.setMetadataJson(StringUtils.defaultIfBlank(payload.getMetadataJson(), null));
        }

        definition.setSysUserId(currentUserId);
        definitionDAO.update(definition);

        if (payload.getOptions() != null && !payload.getOptions().isEmpty()
                && isStaticOptionFieldType(parseFieldType(definition.getFieldType()))) {
            upsertOptionsForDefinition(definition.getId(), payload.getOptions(), currentUserId);
        }

        return getFieldById(fieldId, true);
    }

    @Override
    public void deactivateField(Integer fieldId, String currentUserId) {
        if (fieldId == null) {
            throw new IllegalArgumentException("fieldId is required");
        }

        TestAdditionalFieldDefinition definition = definitionDAO.get(fieldId)
                .orElseThrow(() -> new IllegalArgumentException("Field definition not found: " + fieldId));
        definition.setActive(false);
        definition.setSysUserId(currentUserId);
        definitionDAO.update(definition);

        deactivateAllOptions(fieldId, currentUserId);
    }

    @Override
    public TestAdditionalFieldOptionPayload createOption(Integer fieldId, TestAdditionalFieldOptionPayload payload,
            String currentUserId) {
        if (fieldId == null) {
            throw new IllegalArgumentException("fieldId is required");
        }
        if (payload == null || StringUtils.isBlank(payload.getOptionLabel())) {
            throw new IllegalArgumentException("optionLabel is required");
        }

        TestAdditionalFieldDefinition definition = definitionDAO.get(fieldId)
                .orElseThrow(() -> new IllegalArgumentException("Field definition not found: " + fieldId));

        FieldType fieldType = parseFieldType(definition.getFieldType());
        if (!isStaticOptionFieldType(fieldType)) {
            throw new IllegalArgumentException("Options can only be added for SELECT, RADIO, or MULTISELECT fields");
        }

        String normalizedOptionKey = normalizeOptionKey(payload.getOptionKey(), payload.getOptionLabel());

        Optional<TestAdditionalFieldOption> duplicate = optionDAO.findByDefinitionIdAndOptionKey(fieldId,
                normalizedOptionKey);
        if (duplicate.isPresent()) {
            throw new IllegalArgumentException("Option key already exists for selected field: " + normalizedOptionKey);
        }

        TestAdditionalFieldOption option = new TestAdditionalFieldOption();
        option.setFieldDefinitionId(fieldId);
        option.setOptionKey(normalizedOptionKey);
        option.setOptionLabel(payload.getOptionLabel().trim());
        option.setSortOrder(payload.getSortOrder() == null ? getNextOptionSortOrder(fieldId) : payload.getSortOrder());
        option.setActive(payload.getActive() == null || payload.getActive());
        option.setSysUserId(currentUserId);

        Integer optionId = optionDAO.insert(option);
        return mapOptionToPayload(optionDAO.get(optionId).orElseThrow());
    }

    @Override
    public TestAdditionalFieldOptionPayload updateOption(Integer optionId, TestAdditionalFieldOptionPayload payload,
            String currentUserId) {
        if (optionId == null) {
            throw new IllegalArgumentException("optionId is required");
        }

        TestAdditionalFieldOption option = optionDAO.get(optionId)
                .orElseThrow(() -> new IllegalArgumentException("Option not found: " + optionId));

        if (payload != null && hasSavedValues(option.getFieldDefinitionId())) {
            validateSavedOptionIdentity(option, payload);
        }

        if (payload.getOptionKey() != null) {
            String normalizedOptionKey = normalizeOptionKey(payload.getOptionKey(), payload.getOptionLabel());
            Optional<TestAdditionalFieldOption> duplicate = optionDAO
                    .findByDefinitionIdAndOptionKey(option.getFieldDefinitionId(), normalizedOptionKey);
            if (duplicate.isPresent() && !duplicate.get().getId().equals(optionId)) {
                throw new IllegalArgumentException(
                        "Option key already exists for selected field: " + normalizedOptionKey);
            }
            option.setOptionKey(normalizedOptionKey);
        }

        if (StringUtils.isNotBlank(payload.getOptionLabel())) {
            option.setOptionLabel(payload.getOptionLabel().trim());
        }
        if (payload.getSortOrder() != null) {
            option.setSortOrder(Math.max(payload.getSortOrder(), 0));
        }
        if (payload.getActive() != null) {
            option.setActive(payload.getActive());
        }

        option.setSysUserId(currentUserId);
        optionDAO.update(option);

        return mapOptionToPayload(option);
    }

    @Override
    public void deactivateOption(Integer optionId, String currentUserId) {
        if (optionId == null) {
            throw new IllegalArgumentException("optionId is required");
        }

        TestAdditionalFieldOption option = optionDAO.get(optionId)
                .orElseThrow(() -> new IllegalArgumentException("Option not found: " + optionId));
        option.setActive(false);
        option.setSysUserId(currentUserId);
        optionDAO.update(option);
    }

    private List<TestAdditionalFieldPayload> mapDefinitionsToPayload(List<TestAdditionalFieldDefinition> definitions,
            List<TestAdditionalFieldOption> options, boolean resolveUserOptions) {

        Map<Integer, List<TestAdditionalFieldOptionPayload>> optionsByDefinitionId = new HashMap<>();
        for (TestAdditionalFieldOption option : options) {
            optionsByDefinitionId.computeIfAbsent(option.getFieldDefinitionId(), ignored -> new ArrayList<>())
                    .add(mapOptionToPayload(option));
        }

        List<TestAdditionalFieldPayload> payloads = new ArrayList<>();
        for (TestAdditionalFieldDefinition definition : definitions) {
            TestAdditionalFieldPayload payload = mapDefinitionToPayload(definition);
            List<TestAdditionalFieldOptionPayload> resolvedOptions = Collections.emptyList();
            if (resolveUserOptions && isUserFieldType(definition)) {
                resolvedOptions = resolveUserFieldOptions(definition.getFieldType(), definition.getMetadataJson(),
                        String.valueOf(definition.getTestId()));
            } else {
                resolvedOptions = optionsByDefinitionId.getOrDefault(definition.getId(), Collections.emptyList());
            }
            payload.setOptions(resolvedOptions);
            payloads.add(payload);
        }
        return payloads;
    }

    private TestAdditionalFieldPayload mapDefinitionToPayload(TestAdditionalFieldDefinition definition) {
        TestAdditionalFieldPayload payload = new TestAdditionalFieldPayload();
        payload.setId(definition.getId());
        payload.setTestId(String.valueOf(definition.getTestId()));
        payload.setFieldKey(definition.getFieldKey());
        payload.setDisplayName(definition.getDisplayName());
        payload.setFieldType(definition.getFieldType());
        payload.setRequired(definition.getRequired());
        payload.setActive(definition.getActive());
        payload.setSortOrder(definition.getSortOrder());
        payload.setDefaultValue(definition.getDefaultValue());
        payload.setMaxLength(definition.getMaxLength());
        payload.setMetadataJson(definition.getMetadataJson());
        payload.setHasSavedValues(hasSavedValues(definition.getId()));
        applyResultEntryMetadata(payload);
        return payload;
    }

    private List<TestAdditionalFieldDefinition> collapseDuplicateDefinitions(
            List<TestAdditionalFieldDefinition> definitions) {
        if (definitions == null || definitions.isEmpty()) {
            return Collections.emptyList();
        }

        List<TestAdditionalFieldDefinition> sortedDefinitions = new ArrayList<>(definitions);
        sortedDefinitions.sort(Comparator.comparing(TestAdditionalFieldDefinition::getLastupdated,
                Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(TestAdditionalFieldDefinition::getId, Comparator.nullsLast(Comparator.reverseOrder())));

        Map<String, TestAdditionalFieldDefinition> dedupedByFieldKey = new LinkedHashMap<>();
        for (TestAdditionalFieldDefinition definition : sortedDefinitions) {
            if (definition == null) {
                continue;
            }
            String dedupeKey = StringUtils.trimToEmpty(definition.getFieldKey()).toLowerCase(java.util.Locale.ROOT);
            if (StringUtils.isBlank(dedupeKey)) {
                dedupeKey = "id:" + definition.getId();
            }
            dedupeKey = definition.getTestId() + ":" + dedupeKey;
            dedupedByFieldKey.putIfAbsent(dedupeKey, definition);
        }

        List<TestAdditionalFieldDefinition> collapsedDefinitions = new ArrayList<>(dedupedByFieldKey.values());
        collapsedDefinitions.sort(Comparator
                .comparing(TestAdditionalFieldDefinition::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(TestAdditionalFieldDefinition::getId, Comparator.nullsLast(Comparator.naturalOrder())));
        return collapsedDefinitions;
    }

    private TestAdditionalFieldOptionPayload mapOptionToPayload(TestAdditionalFieldOption option) {
        TestAdditionalFieldOptionPayload payload = new TestAdditionalFieldOptionPayload();
        payload.setId(option.getId());
        payload.setOptionKey(option.getOptionKey());
        payload.setOptionLabel(option.getOptionLabel());
        payload.setSortOrder(option.getSortOrder());
        payload.setActive(option.getActive());
        return payload;
    }

    private TestAdditionalFieldPayload getFieldById(Integer fieldId, boolean includeInactiveOptions) {
        TestAdditionalFieldDefinition definition = definitionDAO.get(fieldId)
                .orElseThrow(() -> new IllegalArgumentException("Field definition not found: " + fieldId));
        TestAdditionalFieldPayload payload = mapDefinitionToPayload(definition);
        if (isUserFieldType(definition)) {
            payload.setOptions(resolveUserFieldOptions(definition.getFieldType(), definition.getMetadataJson(),
                    String.valueOf(definition.getTestId())));
            return payload;
        }
        List<TestAdditionalFieldOption> options = optionDAO.findByDefinitionId(fieldId, includeInactiveOptions);
        payload.setOptions(options.stream().map(this::mapOptionToPayload).collect(Collectors.toList()));
        return payload;
    }

    private void validatePayloadRequiredValues(TestAdditionalFieldPayload payload) {
        if (payload == null) {
            throw new IllegalArgumentException("Request payload is required");
        }
        if (StringUtils.isBlank(payload.getTestId())) {
            throw new IllegalArgumentException("testId is required");
        }
        if (StringUtils.isBlank(payload.getDisplayName())) {
            throw new IllegalArgumentException("displayName is required");
        }
        if (StringUtils.isBlank(payload.getFieldType())) {
            throw new IllegalArgumentException("fieldType is required");
        }
    }

    private Integer parseNumericId(String value, String fieldName) {
        if (StringUtils.isBlank(value)) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(fieldName + " must be numeric");
        }
    }

    private String normalizeFieldKey(String fieldKey, String displayName) {
        String source = StringUtils.isNotBlank(fieldKey) ? fieldKey : displayName;
        String normalized = StringUtils.defaultString(source).trim().toLowerCase().replaceAll("[^a-z0-9_\\-]", "_")
                .replaceAll("_+", "_");

        if (normalized.startsWith("_")) {
            normalized = normalized.substring(1);
        }
        if (normalized.length() > 80) {
            normalized = normalized.substring(0, 80);
        }
        return normalized;
    }

    private void validateFieldKey(String fieldKey) {
        if (StringUtils.isBlank(fieldKey)) {
            throw new IllegalArgumentException("fieldKey is required");
        }
        if (!FIELD_KEY_PATTERN.matcher(fieldKey).matches()) {
            throw new IllegalArgumentException(
                    "fieldKey must start with a letter and can contain letters, numbers, '-' and '_' only");
        }
    }

    private String normalizeOptionKey(String optionKey, String optionLabel) {
        String source = StringUtils.isNotBlank(optionKey) ? optionKey : optionLabel;
        String normalized = StringUtils.defaultString(source).trim().toLowerCase().replaceAll("[^a-z0-9_\\-]", "_")
                .replaceAll("_+", "_");

        if (normalized.startsWith("_")) {
            normalized = normalized.substring(1);
        }
        if (normalized.length() > 80) {
            normalized = normalized.substring(0, 80);
        }
        if (StringUtils.isBlank(normalized)) {
            throw new IllegalArgumentException("optionKey is required");
        }
        return normalized;
    }

    private FieldType parseFieldType(String fieldType) {
        if (StringUtils.isBlank(fieldType)) {
            throw new IllegalArgumentException("fieldType is required");
        }

        try {
            String normalizedFieldType = fieldType.trim().toUpperCase();
            if ("SYSTEM_USER_BIOLOGIST_SELECT".equals(normalizedFieldType)) {
                return FieldType.USER;
            }
            return FieldType.valueOf(normalizedFieldType);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unsupported fieldType: " + fieldType);
        }
    }

    private boolean isOptionFieldType(FieldType fieldType) {
        return OPTION_TYPES.contains(fieldType);
    }

    private boolean isStaticOptionFieldType(FieldType fieldType) {
        return STATIC_OPTION_TYPES.contains(fieldType);
    }

    private boolean hasSavedValues(Integer fieldId) {
        return fieldId != null && valueDAO.countByFieldDefinitionId(fieldId) > 0;
    }

    private boolean isUserFieldType(TestAdditionalFieldDefinition definition) {
        return definition != null && userFieldOptionResolver.isUserFieldType(definition.getFieldType());
    }

    private Integer getNextSortOrder(Integer testId) {
        List<TestAdditionalFieldDefinition> existing = definitionDAO.findByTestId(testId, true);
        return existing.stream().map(TestAdditionalFieldDefinition::getSortOrder).filter(value -> value != null)
                .max(Integer::compareTo).map(max -> max + 1).orElse(1);
    }

    private Integer getNextOptionSortOrder(Integer fieldId) {
        List<TestAdditionalFieldOption> existing = optionDAO.findByDefinitionId(fieldId, true);
        return existing.stream().map(TestAdditionalFieldOption::getSortOrder).filter(value -> value != null)
                .max(Integer::compareTo).map(max -> max + 1).orElse(1);
    }

    private void applyResultEntryMetadata(TestAdditionalFieldPayload payload) {
        String defaultScope = ENTRY_SCOPE_OFFICIAL;
        String defaultBlockName = DEFAULT_RESULT_BLOCK_NAME;
        Boolean defaultIncludeInValidation = Boolean.TRUE;

        String metadataJson = payload == null ? null : payload.getMetadataJson();
        if (StringUtils.isBlank(metadataJson)) {
            payload.setEntryScope(defaultScope);
            payload.setBlockName(defaultBlockName);
            payload.setIncludeInValidation(defaultIncludeInValidation);
            return;
        }

        try {
            JsonNode root = OBJECT_MAPPER.readTree(metadataJson);
            String entryScope = normalizeEntryScope(asText(root, META_ENTRY_SCOPE), defaultScope);
            boolean preliminary = ENTRY_SCOPE_PRELIMINARY.equals(entryScope);
            String blockName = StringUtils.trimToNull(asText(root, META_RESULT_BLOCK));
            if (blockName == null) {
                blockName = preliminary ? DEFAULT_PRELIMINARY_BLOCK_NAME : DEFAULT_RESULT_BLOCK_NAME;
            }

            Boolean includeInValidation = null;
            JsonNode includeNode = root.get(META_INCLUDE_IN_VALIDATION);
            if (includeNode != null && !includeNode.isNull()) {
                includeInValidation = includeNode.asBoolean();
            }
            if (includeInValidation == null) {
                includeInValidation = preliminary ? Boolean.FALSE : Boolean.TRUE;
            }

            payload.setEntryScope(entryScope);
            payload.setBlockName(blockName);
            payload.setIncludeInValidation(includeInValidation);
        } catch (Exception ignored) {
            payload.setEntryScope(defaultScope);
            payload.setBlockName(defaultBlockName);
            payload.setIncludeInValidation(defaultIncludeInValidation);
        }
    }

    private String normalizeEntryScope(String rawScope, String fallback) {
        String normalized = StringUtils.upperCase(StringUtils.trimToNull(rawScope));
        if (ENTRY_SCOPE_PRELIMINARY.equals(normalized)) {
            return ENTRY_SCOPE_PRELIMINARY;
        }
        if (ENTRY_SCOPE_OFFICIAL.equals(normalized)) {
            return ENTRY_SCOPE_OFFICIAL;
        }
        return fallback;
    }

    private String asText(JsonNode root, String key) {
        if (root == null || StringUtils.isBlank(key)) {
            return null;
        }
        JsonNode node = root.get(key);
        if (node == null || node.isNull()) {
            return null;
        }
        return node.asText();
    }

    private void saveOptionsForDefinition(Integer definitionId, List<TestAdditionalFieldOptionPayload> options,
            FieldType fieldType, String currentUserId) {
        if (!isStaticOptionFieldType(fieldType) || options == null || options.isEmpty()) {
            return;
        }

        int fallbackSortOrder = 1;
        Set<String> uniqueOptionKeys = new HashSet<>();
        for (TestAdditionalFieldOptionPayload optionPayload : options) {
            if (optionPayload == null || StringUtils.isBlank(optionPayload.getOptionLabel())) {
                continue;
            }

            String normalizedOptionKey = normalizeOptionKey(optionPayload.getOptionKey(),
                    optionPayload.getOptionLabel());
            if (!uniqueOptionKeys.add(normalizedOptionKey)) {
                throw new IllegalArgumentException("Duplicate option key in request payload: " + normalizedOptionKey);
            }

            TestAdditionalFieldOption option = new TestAdditionalFieldOption();
            option.setFieldDefinitionId(definitionId);
            option.setOptionKey(normalizedOptionKey);
            option.setOptionLabel(optionPayload.getOptionLabel().trim());
            option.setSortOrder(
                    optionPayload.getSortOrder() == null ? fallbackSortOrder : optionPayload.getSortOrder());
            option.setActive(optionPayload.getActive() == null || optionPayload.getActive());
            option.setSysUserId(currentUserId);
            optionDAO.insert(option);

            fallbackSortOrder++;
        }
    }

    private void upsertOptionsForDefinition(Integer definitionId, List<TestAdditionalFieldOptionPayload> options,
            String currentUserId) {
        List<TestAdditionalFieldOptionPayload> safeOptions = options == null ? Collections.emptyList() : options;
        Set<Integer> updatedOptionIds = new HashSet<>();
        Set<String> optionKeysInPayload = new HashSet<>();

        for (TestAdditionalFieldOptionPayload optionPayload : safeOptions) {
            if (optionPayload == null || StringUtils.isBlank(optionPayload.getOptionLabel())) {
                continue;
            }

            String normalizedOptionKey = normalizeOptionKey(optionPayload.getOptionKey(),
                    optionPayload.getOptionLabel());
            if (!optionKeysInPayload.add(normalizedOptionKey)) {
                throw new IllegalArgumentException("Duplicate option key in request payload: " + normalizedOptionKey);
            }

            if (optionPayload.getId() != null) {
                TestAdditionalFieldOption existing = optionDAO.get(optionPayload.getId()).orElseThrow(
                        () -> new IllegalArgumentException("Option not found for update: " + optionPayload.getId()));
                if (!definitionId.equals(existing.getFieldDefinitionId())) {
                    throw new IllegalArgumentException("Option does not belong to selected field: " + existing.getId());
                }

                existing.setOptionKey(normalizedOptionKey);
                existing.setOptionLabel(optionPayload.getOptionLabel().trim());
                if (optionPayload.getSortOrder() != null) {
                    existing.setSortOrder(optionPayload.getSortOrder());
                }
                if (optionPayload.getActive() != null) {
                    existing.setActive(optionPayload.getActive());
                }
                existing.setSysUserId(currentUserId);
                optionDAO.update(existing);
                updatedOptionIds.add(existing.getId());
                continue;
            }

            TestAdditionalFieldOptionPayload created = createOption(definitionId, optionPayload, currentUserId);
            updatedOptionIds.add(created.getId());
        }

        List<TestAdditionalFieldOption> existingOptions = optionDAO.findByDefinitionId(definitionId, true);
        for (TestAdditionalFieldOption existingOption : existingOptions) {
            if (!updatedOptionIds.contains(existingOption.getId())) {
                existingOption.setActive(false);
                existingOption.setSysUserId(currentUserId);
                optionDAO.update(existingOption);
            }
        }
    }

    private void validateOptionChanges(Integer fieldId, List<TestAdditionalFieldOptionPayload> options,
            boolean hasSavedValues) {
        Map<Integer, TestAdditionalFieldOption> existingById = optionDAO.findByDefinitionId(fieldId, true).stream()
                .collect(Collectors.toMap(TestAdditionalFieldOption::getId, option -> option));
        Set<Integer> requestedIds = new HashSet<>();
        Set<String> requestedKeys = new HashSet<>();
        for (TestAdditionalFieldOptionPayload payload : options) {
            if (payload == null || StringUtils.isBlank(payload.getOptionLabel())) {
                continue;
            }
            String key = normalizeOptionKey(payload.getOptionKey(), payload.getOptionLabel());
            if (!requestedKeys.add(key)) {
                throw new IllegalArgumentException("Duplicate option key in request payload: " + key);
            }
            if (payload.getId() != null) {
                TestAdditionalFieldOption existing = existingById.get(payload.getId());
                if (existing == null || !fieldId.equals(existing.getFieldDefinitionId())
                        || !requestedIds.add(payload.getId())) {
                    throw new IllegalArgumentException("Invalid option for selected field: " + payload.getId());
                }
                if (hasSavedValues) {
                    validateSavedOptionIdentity(existing, payload);
                }
            }
        }
        if (hasSavedValues && !requestedIds.containsAll(existingById.keySet())) {
            throw new IllegalStateException(
                    "This field already has saved data. Deactivate existing options instead of removing them.");
        }
    }

    private void validateSavedOptionIdentity(TestAdditionalFieldOption existing,
            TestAdditionalFieldOptionPayload payload) {
        boolean keyChanged = payload.getOptionKey() != null && !existing.getOptionKey()
                .equals(normalizeOptionKey(payload.getOptionKey(), payload.getOptionLabel()));
        boolean labelChanged = StringUtils.isNotBlank(payload.getOptionLabel())
                && !existing.getOptionLabel().equals(payload.getOptionLabel().trim());
        if (keyChanged || labelChanged) {
            throw new IllegalStateException(
                    "This field already has saved data and existing option keys and labels cannot be changed.");
        }
    }

    private void deactivateAllOptions(Integer definitionId, String currentUserId) {
        List<TestAdditionalFieldOption> existingOptions = optionDAO.findByDefinitionId(definitionId, true);
        for (TestAdditionalFieldOption option : existingOptions) {
            option.setActive(false);
            option.setSysUserId(currentUserId);
            optionDAO.update(option);
        }
    }

    private String normalizeAndValidateValue(TestAdditionalFieldPayload fieldDefinition, String rawValue,
            String existingValue) {
        String trimmedValue = StringUtils.trimToNull(rawValue);
        if (trimmedValue == null) {
            return null;
        }

        FieldType fieldType = parseFieldType(fieldDefinition.getFieldType());

        switch (fieldType) {
        case TEXT:
        case TEXTAREA:
            validateMaxLength(fieldDefinition, trimmedValue);
            return trimmedValue;
        case NUMBER:
            validateNumber(fieldDefinition, trimmedValue);
            return trimmedValue;
        case DATE:
            validateDate(trimmedValue);
            return trimmedValue;
        case TIME:
            validateTime(trimmedValue);
            return trimmedValue;
        case DATETIME:
            validateDateTime(trimmedValue);
            return trimmedValue;
        case BOOLEAN:
            validateBoolean(trimmedValue);
            return trimmedValue.toLowerCase();
        case SELECT:
        case RADIO:
            validateSingleOption(fieldDefinition, trimmedValue, existingValue);
            return trimmedValue;
        case USER:
            return trimmedValue;
        case MULTISELECT:
            return normalizeAndValidateMultiSelect(fieldDefinition, trimmedValue, existingValue);
        case DOCUMENT:
            return normalizeAndValidateDocument(fieldDefinition, trimmedValue);
        default:
            return trimmedValue;
        }
    }

    private String normalizeAndValidateDocument(TestAdditionalFieldPayload fieldDefinition, String rawJsonValue) {
        try {
            JsonNode root = OBJECT_MAPPER.readTree(rawJsonValue);
            String fileName = StringUtils.trimToNull(asText(root, "fileName"));
            String fileType = StringUtils.trimToNull(asText(root, "fileType"));
            String base64Content = StringUtils.trimToNull(asText(root, "base64Content"));

            if (fileName == null || base64Content == null) {
                throw new LIMSRuntimeException(
                        "Invalid document payload for field: " + fieldDefinition.getDisplayName());
            }

            byte[] contentBytes;
            try {
                contentBytes = Base64.getDecoder().decode(base64Content);
            } catch (IllegalArgumentException base64Error) {
                throw new LIMSRuntimeException(
                        "Invalid document payload for field: " + fieldDefinition.getDisplayName());
            }

            List<String> allowedMimeTypes = resolveDocumentAcceptedMimeTypes(fieldDefinition.getMetadataJson());
            if (StringUtils.isNotBlank(fileType) && !allowedMimeTypes.isEmpty()
                    && allowedMimeTypes.stream().noneMatch(mime -> StringUtils.equalsIgnoreCase(mime, fileType))) {
                throw new LIMSRuntimeException("Unsupported file type for field: " + fieldDefinition.getDisplayName());
            }

            int maxSizeMb = resolveDocumentMaxSizeMb(fieldDefinition.getMetadataJson());
            long maxBytes = maxSizeMb * 1024L * 1024L;
            if (contentBytes.length > maxBytes) {
                throw new LIMSRuntimeException("File exceeds max size for field: " + fieldDefinition.getDisplayName());
            }

            Map<String, String> normalized = new HashMap<>();
            normalized.put("fileName", fileName);
            normalized.put("fileType", StringUtils.defaultIfBlank(fileType,
                    allowedMimeTypes.isEmpty() ? DEFAULT_DOCUMENT_MIME_TYPE : allowedMimeTypes.get(0)));
            normalized.put("base64Content", base64Content);
            return OBJECT_MAPPER.writeValueAsString(normalized);
        } catch (LIMSRuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new LIMSRuntimeException("Invalid document payload for field: " + fieldDefinition.getDisplayName());
        }
    }

    private String normalizeDocumentChange(TestAdditionalFieldPayload field, Integer analysisId, String value,
            String existingValue, String userId) {
        if (StringUtils.isBlank(value)) {
            documentFiles.delete(analysisId, field.getId());
            return null;
        }
        try {
            JsonNode document = OBJECT_MAPPER.readTree(value);
            String token = StringUtils.trimToNull(asText(document, "uploadToken"));
            if (token != null)
                return documentFiles.persistUpload(field, analysisId, token, userId);
            if (document.hasNonNull("fileId")) {
                // A reference can only retain this field's own persisted attachment.
                if (StringUtils.isBlank(existingValue) || !document.equals(OBJECT_MAPPER.readTree(existingValue)))
                    throw new IllegalArgumentException("result.document.upload.invalidReference");
                return existingValue;
            }
            return normalizeAndValidateDocument(field, value);
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("result.document.upload.invalidReference", e);
        }
    }

    private List<String> resolveDocumentAcceptedMimeTypes(String metadataJson) {
        if (StringUtils.isBlank(metadataJson)) {
            return List.of(DEFAULT_DOCUMENT_MIME_TYPE);
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(metadataJson);
            JsonNode documentNode = root.path("document");
            if (!documentNode.path("accept").isArray()) {
                return List.of(DEFAULT_DOCUMENT_MIME_TYPE);
            }

            List<String> accepted = new ArrayList<>();
            for (JsonNode acceptNode : documentNode.path("accept")) {
                String value = StringUtils.trimToNull(acceptNode.asText());
                if (value != null) {
                    accepted.add(value);
                }
            }
            return accepted.isEmpty() ? List.of(DEFAULT_DOCUMENT_MIME_TYPE) : accepted;
        } catch (Exception e) {
            return List.of(DEFAULT_DOCUMENT_MIME_TYPE);
        }
    }

    private int resolveDocumentMaxSizeMb(String metadataJson) {
        if (StringUtils.isBlank(metadataJson)) {
            return DEFAULT_DOCUMENT_MAX_SIZE_MB;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(metadataJson);
            JsonNode documentNode = root.path("document");
            if (!documentNode.path("maxSizeMb").isNumber()) {
                return DEFAULT_DOCUMENT_MAX_SIZE_MB;
            }
            int maxSize = documentNode.path("maxSizeMb").asInt();
            return maxSize > 0 ? maxSize : DEFAULT_DOCUMENT_MAX_SIZE_MB;
        } catch (Exception e) {
            return DEFAULT_DOCUMENT_MAX_SIZE_MB;
        }
    }

    private void validateMaxLength(TestAdditionalFieldPayload fieldDefinition, String value) {
        Integer maxLength = fieldDefinition.getMaxLength();
        if (maxLength != null && maxLength > 0 && value.length() > maxLength) {
            throw new LIMSRuntimeException(
                    "Value exceeds maximum length for field: " + fieldDefinition.getDisplayName());
        }
    }

    private void validateNumber(TestAdditionalFieldPayload fieldDefinition, String value) {
        BigDecimal parsedValue;
        try {
            parsedValue = new BigDecimal(value);
        } catch (NumberFormatException e) {
            throw new LIMSRuntimeException("Invalid number for field: " + fieldDefinition.getDisplayName());
        }

        JsonNode selectorNode = readMetadataNode(fieldDefinition.getMetadataJson()).path(META_TUBE_SELECTOR);
        if (selectorNode.path("enabled").asBoolean(false)) {
            int minValue = selectorNode.path("min").isInt() ? selectorNode.path("min").asInt() : 1;
            int maxValue = selectorNode.path("max").isInt() ? selectorNode.path("max").asInt() : 2;
            if (parsedValue.scale() > 0 && parsedValue.stripTrailingZeros().scale() > 0) {
                throw new LIMSRuntimeException(
                        "Tube selector must be a whole number for field: " + fieldDefinition.getDisplayName());
            }
            int intValue = parsedValue.intValue();
            if (intValue < minValue || intValue > maxValue) {
                throw new LIMSRuntimeException(
                        "Tube selector is outside allowed range for field: " + fieldDefinition.getDisplayName());
            }
        }
    }

    private void validateFieldConditions(Integer testId, String fieldKey, TestAdditionalFieldPayload payload) {
        List<TestAdditionalFieldPayload> fields = new ArrayList<>();
        for (TestAdditionalFieldDefinition definition : definitionDAO.findByTestId(testId, true)) {
            if (definition.getFieldKey().equals(fieldKey))
                continue;
            TestAdditionalFieldPayload field = new TestAdditionalFieldPayload();
            field.setFieldKey(definition.getFieldKey());
            field.setFieldType(definition.getFieldType());
            field.setActive(definition.getActive());
            field.setMetadataJson(definition.getMetadataJson());
            fields.add(field);
        }
        TestAdditionalFieldDefinition existing = definitionDAO.findByTestIdAndFieldKey(testId, fieldKey).orElse(null);
        TestAdditionalFieldPayload changed = new TestAdditionalFieldPayload();
        changed.setFieldKey(fieldKey);
        changed.setFieldType(payload.getFieldType() != null ? payload.getFieldType()
                : existing == null ? null : existing.getFieldType());
        changed.setActive(
                payload.getActive() != null ? payload.getActive() : existing == null ? true : existing.getActive());
        changed.setMetadataJson(payload.getMetadataJson() != null ? payload.getMetadataJson()
                : existing == null ? null : existing.getMetadataJson());
        fields.add(changed);
        TestAdditionalFieldRules.validateDefinitions(fields);
    }

    private boolean isFieldVisible(TestAdditionalFieldPayload fieldDefinition,
            List<TestAdditionalFieldPayload> allFields, Map<String, String> currentValues) {
        if (fieldDefinition == null) {
            return false;
        }

        JsonNode metadataNode = readMetadataNode(fieldDefinition.getMetadataJson());
        JsonNode tubeBlockNode = metadataNode.path(META_TUBE_BLOCK);
        if (!tubeBlockNode.isObject() || !tubeBlockNode.path("enabled").asBoolean(false)) {
            return true;
        }

        Integer activationCount = tubeBlockNode.path("activationCount").isInt()
                ? tubeBlockNode.path("activationCount").asInt()
                : null;
        if (activationCount == null || activationCount.intValue() <= 0) {
            return true;
        }

        String selectorFieldKey = findTubeSelectorFieldKey(allFields);
        if (StringUtils.isBlank(selectorFieldKey)) {
            return true;
        }

        String rawSelectorValue = currentValues == null ? null : currentValues.get(selectorFieldKey);
        if (StringUtils.isBlank(rawSelectorValue)) {
            return false;
        }

        try {
            BigDecimal selectorValue = new BigDecimal(rawSelectorValue.trim());
            return selectorValue.intValue() >= activationCount.intValue();
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private String findTubeSelectorFieldKey(List<TestAdditionalFieldPayload> allFields) {
        if (allFields == null) {
            return null;
        }

        for (TestAdditionalFieldPayload field : allFields) {
            if (field == null || StringUtils.isBlank(field.getFieldKey())) {
                continue;
            }
            JsonNode metadataNode = readMetadataNode(field.getMetadataJson());
            if (metadataNode.path(META_TUBE_SELECTOR).path("enabled").asBoolean(false)) {
                return field.getFieldKey();
            }
        }
        return null;
    }

    private JsonNode readMetadataNode(String metadataJson) {
        if (StringUtils.isBlank(metadataJson)) {
            return OBJECT_MAPPER.createObjectNode();
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(metadataJson);
            return root != null && root.isObject() ? root : OBJECT_MAPPER.createObjectNode();
        } catch (Exception e) {
            return OBJECT_MAPPER.createObjectNode();
        }
    }

    private void validateDate(String value) {
        try {
            LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw new LIMSRuntimeException("Invalid date format. Expected yyyy-MM-dd");
        }
    }

    private void validateDateTime(String value) {
        List<DateTimeFormatter> acceptedFormats = List.of(DateTimeFormatter.ISO_LOCAL_DATE_TIME, DATE_TIME_SECONDS,
                DATE_TIME_MINUTES, DATE_TIME_WITH_SPACE_SECONDS);

        for (DateTimeFormatter acceptedFormat : acceptedFormats) {
            try {
                LocalDateTime.parse(value, acceptedFormat);
                return;
            } catch (DateTimeParseException e) {
                // try next format
            }
        }

        if (value.contains(" ")) {
            String replaced = value.replace(' ', 'T');
            for (DateTimeFormatter acceptedFormat : acceptedFormats) {
                try {
                    LocalDateTime.parse(replaced, acceptedFormat);
                    return;
                } catch (DateTimeParseException e) {
                    // try next format
                }
            }
        }

        throw new LIMSRuntimeException("Invalid datetime format. Expected yyyy-MM-ddTHH:mm or yyyy-MM-ddTHH:mm:ss");
    }

    private void validateTime(String value) {
        List<DateTimeFormatter> acceptedFormats = List.of(DateTimeFormatter.ofPattern("HH:mm"),
                DateTimeFormatter.ofPattern("HH:mm:ss"));
        for (DateTimeFormatter acceptedFormat : acceptedFormats) {
            try {
                LocalTime.parse(value, acceptedFormat);
                return;
            } catch (DateTimeParseException e) {
                // try next format
            }
        }
        throw new LIMSRuntimeException("Invalid time format. Expected HH:mm or HH:mm:ss");
    }

    private void validateBoolean(String value) {
        if (!("true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value))) {
            throw new LIMSRuntimeException("Invalid boolean value. Expected true or false");
        }
    }

    private void validateSingleOption(TestAdditionalFieldPayload fieldDefinition, String value, String existingValue) {
        // For USER fields, options are resolved dynamically from active system users
        // and are not stored in the database. Validating against the in-memory options
        // list is unreliable at save time (the list may be empty or the user may have
        // been deactivated between page load and save). Instead, we accept any
        // non-blank
        // value — the system-user ID is stored as-is and resolved at display time.
        if (userFieldOptionResolver.isUserFieldType(fieldDefinition.getFieldType())) {
            return;
        }

        Set<String> validOptions = fieldDefinition.getOptions().stream()
                .filter(option -> Boolean.TRUE.equals(option.getActive()))
                .map(TestAdditionalFieldOptionPayload::getOptionKey).collect(Collectors.toSet());

        if (!validOptions.contains(value) && !value.equals(StringUtils.trimToNull(existingValue))) {
            throw new LIMSRuntimeException("Invalid option selected for field: " + fieldDefinition.getDisplayName());
        }
    }

    private List<TestAdditionalFieldOptionPayload> resolveUserFieldOptions(String fieldType, String metadataJson,
            String testId) {
        List<TestAdditionalFieldOptionPayload> payloads = new ArrayList<>();
        List<UserFieldOptionResolver.ResolvedUserOption> resolvedOptions = userFieldOptionResolver
                .resolveUserOptions(fieldType, metadataJson, "results", testId);
        for (int i = 0; i < resolvedOptions.size(); i++) {
            UserFieldOptionResolver.ResolvedUserOption option = resolvedOptions.get(i);
            TestAdditionalFieldOptionPayload payload = new TestAdditionalFieldOptionPayload();
            payload.setOptionKey(option.optionKey());
            payload.setOptionLabel(option.label());
            payload.setSortOrder(i + 1);
            payload.setActive(true);
            payloads.add(payload);
        }
        return payloads;
    }

    private String normalizeAndValidateMultiSelect(TestAdditionalFieldPayload fieldDefinition, String value,
            String existingValue) {
        Set<String> validOptions = fieldDefinition.getOptions().stream()
                .filter(option -> Boolean.TRUE.equals(option.getActive()))
                .map(TestAdditionalFieldOptionPayload::getOptionKey).collect(Collectors.toSet());

        // Retired selections may be retained only on the record that already stored
        // them.
        for (String selection : StringUtils.defaultString(existingValue).split(",")) {
            if (StringUtils.isNotBlank(selection)) {
                validOptions.add(selection.trim());
            }
        }

        LinkedHashSet<String> normalizedOptions = new LinkedHashSet<>();
        for (String option : value.split(",")) {
            String trimmed = StringUtils.trimToNull(option);
            if (trimmed == null) {
                continue;
            }

            if (!validOptions.contains(trimmed)) {
                throw new LIMSRuntimeException(
                        "Invalid option selected for field: " + fieldDefinition.getDisplayName());
            }
            normalizedOptions.add(trimmed);
        }

        return normalizedOptions.isEmpty() ? null : String.join(",", normalizedOptions);
    }

    @Override
    @Transactional
    public TemporaryDocumentUploadPayload prepareDocumentUpload(String analysisId, String testId, String fieldKey,
            String fileName, String fileType, long fileSize, byte[] content) {
        if (StringUtils.isBlank(fieldKey)) {
            throw new IllegalArgumentException("fieldKey is required");
        }

        Integer numericTestId = parseNumericId(testId, "testId");
        TestAdditionalFieldDefinition definition = definitionDAO.findByTestIdAndFieldKey(numericTestId, fieldKey)
                .orElseThrow(() -> new IllegalArgumentException("Field definition not found for key: " + fieldKey));
        if (parseFieldType(definition.getFieldType()) != FieldType.DOCUMENT) {
            throw new IllegalArgumentException("Field is not a DOCUMENT field: " + fieldKey);
        }

        TemporaryDocumentUploadPayload temporaryPayload = new TemporaryDocumentUploadPayload();
        temporaryPayload.setContextKey(parseNumericId(analysisId, "analysisId") + ":" + definition.getId());
        temporaryPayload.setFileName(fileName);
        temporaryPayload.setFileType(fileType);
        temporaryPayload.setFileSize(fileSize);
        temporaryPayload.setContent(content);
        documentFiles.validate(mapDefinitionToPayload(definition), temporaryPayload);
        return temporaryDocumentUploadService.store("test-additional-field", temporaryPayload);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TemporaryDocumentUploadPayload> getTemporaryDocumentUpload(String uploadToken) {
        return temporaryDocumentUploadService.get("test-additional-field", uploadToken);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TemporaryDocumentUploadPayload> getAnalysisDocument(String analysisId, String fieldKey) {
        if (StringUtils.isBlank(analysisId) || StringUtils.isBlank(fieldKey)) {
            return Optional.empty();
        }
        Optional<AnalysisAdditionalFieldValue> saved = valueDAO
                .findDocumentByAnalysisIdAndFieldKey(parseNumericId(analysisId, "analysisId"), fieldKey);
        if (saved.isEmpty() || StringUtils.isBlank(saved.get().getFieldValue())) {
            return Optional.empty();
        }
        try {
            JsonNode document = OBJECT_MAPPER.readTree(saved.get().getFieldValue());
            if (document.hasNonNull("fileId"))
                return documentFiles.read(parseNumericId(analysisId, "analysisId"), saved.get().getFieldDefinitionId());
            String fileName = StringUtils.trimToNull(asText(document, "fileName"));
            String base64Content = StringUtils.trimToNull(asText(document, "base64Content"));
            if (fileName == null || base64Content == null) {
                return Optional.empty();
            }
            byte[] content = Base64.getDecoder().decode(base64Content);
            TemporaryDocumentUploadPayload payload = new TemporaryDocumentUploadPayload();
            payload.setFileName(fileName);
            payload.setFileType(
                    StringUtils.defaultIfBlank(asText(document, "fileType"), MediaType.APPLICATION_OCTET_STREAM_VALUE));
            payload.setFileSize((long) content.length);
            payload.setContent(content);
            return Optional.of(payload);
        } catch (java.io.IOException | IllegalArgumentException e) {
            throw new LIMSRuntimeException("Invalid saved document for analysis " + analysisId + ", field " + fieldKey,
                    e);
        }
    }
}
