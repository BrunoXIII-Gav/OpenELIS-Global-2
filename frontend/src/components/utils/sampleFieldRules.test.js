import {
  buildSampleConditionContext,
  getSampleFieldValue,
  isSampleAdditionalFieldVisible,
  isSampleAdditionalFieldRequired,
} from "./sampleFieldRules";

const driver = {
  fieldKey: "procedure",
  fieldType: "SELECT",
  defaultValue: "routine",
};
const field = {
  fieldKey: "responsible",
  fieldType: "TEXT",
  required: false,
  metadataJson: JSON.stringify({
    rules: {
      visibleWhen: [
        { fieldKey: "procedure", operator: "equals", value: "lavage" },
      ],
      requiredWhen: [{ fieldKey: "urgent", operator: "istrue" }],
    },
  }),
};

test("conditions are local to each sample and update as its values change", () => {
  const fields = [driver, field];
  const blood = buildSampleConditionContext(fields, {
    procedure: "lavage",
    urgent: "true",
  });
  const serum = buildSampleConditionContext(fields, { procedure: "routine" });
  expect(isSampleAdditionalFieldVisible(field, blood)).toBe(true);
  expect(isSampleAdditionalFieldRequired(field, blood)).toBe(true);
  expect(isSampleAdditionalFieldVisible(field, serum)).toBe(false);
  expect(isSampleAdditionalFieldRequired(field, serum)).toBe(false);
  expect(
    isSampleAdditionalFieldVisible(
      field,
      buildSampleConditionContext(fields, { procedure: "routine" }),
    ),
  ).toBe(false);
});

test("defaults and an untouched checkbox provide the same initial condition context as orders", () => {
  const fields = [driver, { fieldKey: "urgent", fieldType: "BOOLEAN" }];
  expect(buildSampleConditionContext(fields)).toEqual({
    procedure: "routine",
    urgent: "false",
  });
  expect(getSampleFieldValue(driver, { procedure: "" })).toBe("");
});

test("ALL/ANY and unconditional required fields retain the existing rule semantics", () => {
  const rules = {
    visibleWhen: [
      { fieldKey: "one", operator: "istrue" },
      { fieldKey: "two", operator: "istrue" },
    ],
  };
  expect(
    isSampleAdditionalFieldVisible(
      {
        ...field,
        metadataJson: JSON.stringify({ rules: { ...rules, logic: "ALL" } }),
      },
      { one: "true" },
    ),
  ).toBe(false);
  expect(
    isSampleAdditionalFieldVisible(
      {
        ...field,
        metadataJson: JSON.stringify({ rules: { ...rules, logic: "ANY" } }),
      },
      { one: "true" },
    ),
  ).toBe(true);
  expect(
    isSampleAdditionalFieldVisible(
      { ...field, active: false },
      { procedure: "lavage" },
    ),
  ).toBe(false);
  expect(
    isSampleAdditionalFieldRequired({ ...field, required: true }, {}),
  ).toBe(true);
});
