package org.openelisglobal.testadditionalfield.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.openelisglobal.testadditionalfield.bean.TestAdditionalFieldPayload;

/**
 * Conditions use additional fields of one test and values of one analysis.
 */
public final class TestAdditionalFieldRules {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Set<String> OPERATORS = Set.of("equals", "notequals", "in", "notin", "hasvalue", "istrue",
            "isfalse");

    private TestAdditionalFieldRules() {
    }

    private static JsonNode rules(String metadata) {
        if (StringUtils.isBlank(metadata))
            return MAPPER.createObjectNode();
        try {
            JsonNode root = MAPPER.readTree(metadata);
            if (root == null || !root.isObject())
                throw new IllegalArgumentException();
            return root.path("rules");
        } catch (Exception e) {
            throw new IllegalArgumentException("test.additionalFields.conditions.invalid", e);
        }
    }

    public static boolean hasRules(TestAdditionalFieldPayload field) {
        JsonNode rules = rules(field.getMetadataJson());
        return rules.path("visibleWhen").size() > 0 || rules.path("requiredWhen").size() > 0;
    }

    public static void validate(String metadata, String fieldKey, Set<String> allowedKeys) {
        JsonNode rules = rules(metadata);
        if (rules.isMissingNode())
            return;
        if (!rules.isObject()
                || !Set.of("ALL", "ANY").contains(rules.path("logic").asText("ALL").toUpperCase(java.util.Locale.ROOT)))
            throw new IllegalArgumentException("test.additionalFields.conditions.invalid");
        for (String group : List.of("visibleWhen", "requiredWhen")) {
            JsonNode conditions = rules.path(group);
            if (conditions.isMissingNode())
                continue;
            if (!conditions.isArray())
                throw new IllegalArgumentException("test.additionalFields.conditions.invalid");
            for (JsonNode condition : conditions) {
                String key = condition.path("fieldKey").asText();
                String operator = condition.path("operator").asText("equals").toLowerCase(java.util.Locale.ROOT);
                if (!allowedKeys.contains(key) || key.equals(fieldKey) || !OPERATORS.contains(operator))
                    throw new IllegalArgumentException("test.additionalFields.conditions.invalid");
                if (Set.of("hasvalue", "istrue", "isfalse").contains(operator))
                    continue;
                if (Set.of("in", "notin").contains(operator)) {
                    JsonNode values = condition.path("values");
                    if (!values.isArray() || values.isEmpty())
                        throw new IllegalArgumentException("test.additionalFields.conditions.invalid");
                    for (JsonNode value : values)
                        if (StringUtils.isBlank(value.asText()))
                            throw new IllegalArgumentException("test.additionalFields.conditions.invalid");
                } else if (StringUtils.isBlank(condition.path("value").asText())) {
                    throw new IllegalArgumentException("test.additionalFields.conditions.invalid");
                }
            }
        }
    }

    public static void validateDefinitions(List<TestAdditionalFieldPayload> fields) {
        Set<String> keys = new HashSet<>();
        for (TestAdditionalFieldPayload field : fields)
            if (!Boolean.FALSE.equals(field.getActive()) && !"DOCUMENT".equals(field.getFieldType()))
                keys.add(field.getFieldKey());
        for (TestAdditionalFieldPayload field : fields)
            if (!Boolean.FALSE.equals(field.getActive()))
                validate(field.getMetadataJson(), field.getFieldKey(), keys);
    }

    public static Map<String, String> context(List<TestAdditionalFieldPayload> fields, Map<String, String> values) {
        Map<String, String> context = new HashMap<>();
        if (fields == null)
            return context;
        for (TestAdditionalFieldPayload field : fields) {
            if (field == null || Boolean.FALSE.equals(field.getActive()))
                continue;
            String value = values == null ? null : values.get(field.getFieldKey());
            if (value == null)
                value = StringUtils.defaultString(field.getDefaultValue());
            if ("BOOLEAN".equalsIgnoreCase(field.getFieldType()) && value.isEmpty())
                value = "false";
            context.put(field.getFieldKey(), value);
        }
        return context;
    }

    public static boolean visible(TestAdditionalFieldPayload field, Map<String, String> context) {
        JsonNode rules = rules(field.getMetadataJson());
        return !Boolean.FALSE.equals(field.getActive())
                && matches(rules.path("visibleWhen"), rules.path("logic").asText("ALL"), context);
    }

    public static boolean required(TestAdditionalFieldPayload field, Map<String, String> context) {
        JsonNode rules = rules(field.getMetadataJson());
        JsonNode conditions = rules.path("requiredWhen");
        return Boolean.TRUE.equals(field.getRequired()) || (conditions.isArray() && !conditions.isEmpty()
                && matches(conditions, rules.path("logic").asText("ALL"), context));
    }

    public static boolean complete(List<TestAdditionalFieldPayload> fields, Map<String, String> values) {
        Map<String, String> context = context(fields, values);
        return fields.stream().filter(field -> visible(field, context) && required(field, context))
                .allMatch(field -> StringUtils.isNotBlank(context.get(field.getFieldKey())));
    }

    private static boolean matches(JsonNode conditions, String logic, Map<String, String> context) {
        if (conditions.isMissingNode() || conditions.isNull() || (conditions.isArray() && conditions.isEmpty()))
            return true;
        if (!conditions.isArray())
            return false;
        boolean any = "ANY".equalsIgnoreCase(logic);
        for (JsonNode condition : conditions) {
            boolean match = matches(condition, context);
            if (any && match)
                return true;
            if (!any && !match)
                return false;
        }
        return !any;
    }

    private static boolean matches(JsonNode condition, Map<String, String> context) {
        if (!condition.isObject() || StringUtils.isBlank(condition.path("fieldKey").asText()))
            return false;
        String left = StringUtils.trimToEmpty(context.get(condition.path("fieldKey").asText()));
        String right = StringUtils.trimToEmpty(condition.path("value").asText());
        Set<String> values = new HashSet<>();
        if (condition.path("values").isArray())
            for (JsonNode value : condition.path("values"))
                if (StringUtils.isNotBlank(value.asText()))
                    values.add(value.asText().trim());
        if (values.isEmpty() && !right.isEmpty())
            values.add(right);
        switch (condition.path("operator").asText("equals").toLowerCase(java.util.Locale.ROOT)) {
        case "equals":
            return left.equalsIgnoreCase(right);
        case "notequals":
            return !left.equalsIgnoreCase(right);
        case "in":
            return values.stream().anyMatch(value -> value.equalsIgnoreCase(left));
        case "notin":
            return values.stream().noneMatch(value -> value.equalsIgnoreCase(left));
        case "hasvalue":
            return !left.isEmpty();
        case "istrue":
            return Set.of("true", "yes", "1").contains(left.toLowerCase(java.util.Locale.ROOT));
        case "isfalse":
            return Set.of("false", "no", "0").contains(left.toLowerCase(java.util.Locale.ROOT));
        default:
            return false;
        }
    }
}
