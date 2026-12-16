import { evaluateConditions } from "./fieldConditions";

export const resultFieldMetadata = (field) => {
  try {
    return JSON.parse(field?.metadataJson || "{}") || {};
  } catch (_error) {
    return {};
  }
};

export const resultConditionContext = (fields = [], values = {}) => {
  const context = {};
  (Array.isArray(fields) ? fields : []).forEach((field) => {
    if (!field?.fieldKey || field.active === false) return;
    const value = values?.[field.fieldKey] ?? field.defaultValue ?? "";
    context[field.fieldKey] =
      field.fieldType === "BOOLEAN" && value === "" ? "false" : value;
  });
  return context;
};

export const isResultFieldVisible = (field, context) => {
  if (!field || field.active === false) return false;
  const rules = resultFieldMetadata(field).rules || {};
  return evaluateConditions(rules.visibleWhen, rules.logic, context);
};

export const isResultFieldRequired = (field, context) => {
  if (!isResultFieldVisible(field, context)) return false;
  const rules = resultFieldMetadata(field).rules || {};
  return (
    field.required === true ||
    (Array.isArray(rules.requiredWhen) &&
      rules.requiredWhen.length > 0 &&
      evaluateConditions(rules.requiredWhen, rules.logic, context))
  );
};
