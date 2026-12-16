import {
  resultConditionContext,
  isResultFieldVisible,
  isResultFieldRequired,
} from "./resultFieldRules";

const choice = { fieldKey: "result", fieldType: "SELECT", defaultValue: "no" };
const detail = {
  fieldKey: "detail",
  metadataJson: JSON.stringify({
    rules: {
      logic: "ALL",
      visibleWhen: [{ fieldKey: "result", operator: "equals", value: "yes" }],
      requiredWhen: [{ fieldKey: "result", operator: "equals", value: "yes" }],
    },
  }),
};

test("conditions use the current analysis values and its defaults", () => {
  const fields = [choice, detail];
  const positive = resultConditionContext(fields, { result: "YES" });
  const negative = resultConditionContext(fields, {});
  expect(isResultFieldVisible(detail, positive)).toBe(true);
  expect(isResultFieldRequired(detail, positive)).toBe(true);
  expect(isResultFieldVisible(detail, negative)).toBe(false);
  expect(isResultFieldRequired(detail, negative)).toBe(false);
});

test("hiding a required field preserves its historical answer", () => {
  const values = { result: "no", detail: "Previously entered" };
  const context = resultConditionContext([choice, detail], values);
  expect(isResultFieldRequired({ ...detail, required: true }, context)).toBe(
    false,
  );
  expect(values.detail).toBe("Previously entered");
});

test("fields without rules keep their existing behavior and false checkboxes work", () => {
  const checkbox = { fieldKey: "repeat", fieldType: "BOOLEAN" };
  const conditional = {
    ...detail,
    metadataJson: JSON.stringify({
      rules: { requiredWhen: [{ fieldKey: "repeat", operator: "isfalse" }] },
    }),
  };
  const context = resultConditionContext([checkbox, conditional]);
  expect(isResultFieldVisible(choice, context)).toBe(true);
  expect(isResultFieldRequired(conditional, context)).toBe(true);
  expect(isResultFieldVisible({ ...choice, active: false }, context)).toBe(
    false,
  );
});
