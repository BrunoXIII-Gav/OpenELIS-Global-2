import {
  getOrderFieldValue,
  isOrderFieldRequired,
  isOrderFieldVisible,
} from "./orderFieldRules";

export const getSampleFieldValue = getOrderFieldValue;
export const isSampleAdditionalFieldVisible = isOrderFieldVisible;
export const isSampleAdditionalFieldRequired = isOrderFieldRequired;

// Conditions are evaluated within one sample, never against a sibling sample.
export const buildSampleConditionContext = (fields = [], values = {}) => {
  const context = { ...values };
  fields.forEach((field) => {
    if (!field?.fieldKey || field.active === false) return;
    const value = getSampleFieldValue(field, values);
    context[field.fieldKey] =
      String(field.fieldType).toUpperCase() === "BOOLEAN" && value === ""
        ? "false"
        : value;
  });
  return context;
};
