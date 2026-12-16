import React from "react";
import {
  Button,
  Column,
  Grid,
  Heading,
  Section,
  Select,
  SelectItem,
  TextInput,
  MultiSelect,
} from "@carbon/react";
import { FormattedMessage, useIntl } from "react-intl";
import { Add, Subtract } from "@carbon/icons-react";

const OPERATORS = [
  "equals",
  "notequals",
  "in",
  "notin",
  "hasvalue",
  "istrue",
  "isfalse",
];
const OPTIONAL_VALUE = new Set(["hasvalue", "istrue", "isfalse"]);
const MULTIPLE_VALUES = new Set(["in", "notin"]);

export const rulesFromMetadata = (metadata = {}) => ({
  rulesLogic: String(metadata.rules?.logic || "ALL").toUpperCase(),
  ...Object.fromEntries(
    ["visibleWhen", "requiredWhen"].map((group) => [
      group,
      (metadata.rules?.[group] || []).map((condition) => ({
        fieldKey: condition.fieldKey || "",
        operator: String(condition.operator || "equals").toLowerCase(),
        value: Array.isArray(condition.values)
          ? condition.values.join(", ")
          : String(condition.value ?? ""),
      })),
    ]),
  ),
});

export const rulesToMetadata = (value, allowedKeys) => {
  const rules = { logic: value.rulesLogic || "ALL" };
  for (const group of ["visibleWhen", "requiredWhen"]) {
    const conditions = (value[group] || []).map((condition) => {
      const fieldKey = String(condition.fieldKey || "").trim();
      const operator = String(condition.operator || "equals").toLowerCase();
      const raw = String(condition.value ?? "").trim();
      if (!allowedKeys.has(fieldKey) || !OPERATORS.includes(operator))
        throw new Error("order.additional.fields.rules.invalid");
      if (OPTIONAL_VALUE.has(operator)) return { fieldKey, operator };
      if (!raw) throw new Error("order.additional.fields.rules.invalid");
      if (MULTIPLE_VALUES.has(operator)) {
        const values = raw
          .split(",")
          .map((entry) => entry.trim())
          .filter(Boolean);
        if (!values.length)
          throw new Error("order.additional.fields.rules.invalid");
        return { fieldKey, operator, values };
      }
      return { fieldKey, operator, value: raw };
    });
    if (conditions.length) rules[group] = conditions;
  }
  return rules.visibleWhen || rules.requiredWhen ? rules : undefined;
};

const FieldConditionsEditor = ({
  idPrefix,
  fields,
  value,
  onChange,
  compact = false,
}) => {
  const intl = useIntl();
  const update = (group, index, property, next) =>
    onChange({
      [group]: value[group].map((condition, i) =>
        i === index
          ? {
              ...condition,
              ...(compact && property === "fieldKey" ? { value: "" } : {}),
              [property]: next,
            }
          : condition,
      ),
    });
  return (
    <Section
      className="additional-field-config__rules"
      aria-labelledby={compact ? undefined : `${idPrefix}-title`}
      aria-label={
        compact
          ? intl.formatMessage({ id: "order.additional.fields.rules.title" })
          : undefined
      }
    >
      {!compact && (
        <Heading id={`${idPrefix}-title`}>
          <FormattedMessage id="order.additional.fields.rules.title" />
        </Heading>
      )}
      {!compact && (
        <p className="additional-field-config__rules-help">
          <FormattedMessage id="sample.additional.fields.rules.help" />
        </p>
      )}
      <Grid fullWidth className="additional-field-config__grid">
        <Column lg={6} md={4} sm={4}>
          <Select
            id={`${idPrefix}-logic`}
            labelText={intl.formatMessage({
              id: compact
                ? "test.additionalFields.conditions.logic"
                : "order.additional.fields.rules.logic",
            })}
            value={value.rulesLogic}
            onChange={(event) => onChange({ rulesLogic: event.target.value })}
          >
            {["ALL", "ANY"].map((logic) => (
              <SelectItem
                key={logic}
                value={logic}
                text={intl.formatMessage({
                  id: compact
                    ? `test.additionalFields.conditions.${logic.toLowerCase()}`
                    : `order.additional.fields.rules.logic.${logic.toLowerCase()}`,
                })}
              />
            ))}
          </Select>
        </Column>
      </Grid>
      {["visibleWhen", "requiredWhen"].map((group) => (
        <Section
          key={group}
          className="additional-field-config__condition-group"
          aria-labelledby={`${idPrefix}-${group}-title`}
        >
          <div className="additional-field-config__group-header">
            <Heading id={`${idPrefix}-${group}-title`}>
              <FormattedMessage
                id={
                  compact
                    ? `test.additionalFields.conditions.${group}`
                    : `order.additional.fields.rules.${group}`
                }
              />
            </Heading>
            <Button
              type="button"
              kind="ghost"
              size="sm"
              renderIcon={Add}
              id={`${idPrefix}-${group}-add`}
              onClick={() =>
                onChange({
                  [group]: [
                    ...value[group],
                    { fieldKey: "", operator: "equals", value: "" },
                  ],
                })
              }
            >
              <FormattedMessage id="order.additional.fields.rules.add" />
            </Button>
          </div>
          {!compact && !value[group].length && (
            <p className="additional-field-config__empty">
              <FormattedMessage id="order.additional.fields.rules.empty" />
            </p>
          )}
          {value[group].map((condition, index) => {
            const source = fields.find(
              (field) => field.fieldKey === condition.fieldKey,
            );
            const options = compact
              ? (source?.options || []).filter(
                  (option) => option.active !== false,
                )
              : [];
            const valueLabel = intl.formatMessage({
              id: MULTIPLE_VALUES.has(condition.operator)
                ? "order.additional.fields.rules.values"
                : "order.additional.fields.rules.value",
            });
            return (
              <Grid
                fullWidth
                className="additional-field-config__condition-row"
                key={`${group}-${index}`}
              >
                <Column
                  lg={OPTIONAL_VALUE.has(condition.operator) ? 10 : 6}
                  md={4}
                  sm={4}
                >
                  <Select
                    id={`${idPrefix}-${group}-field-${index}`}
                    value={condition.fieldKey}
                    labelText={intl.formatMessage({
                      id: "order.additional.fields.rules.field",
                    })}
                    onChange={(event) =>
                      update(group, index, "fieldKey", event.target.value)
                    }
                  >
                    <SelectItem value="" text="" />
                    {fields.map((field) => (
                      <SelectItem
                        key={field.fieldKey}
                        value={field.fieldKey}
                        text={
                          compact
                            ? field.displayName || field.fieldKey
                            : `${field.displayName || field.fieldKey} (${field.fieldKey})`
                        }
                      />
                    ))}
                  </Select>
                </Column>
                <Column lg={4} md={4} sm={4}>
                  <Select
                    id={`${idPrefix}-${group}-operator-${index}`}
                    value={condition.operator}
                    labelText={intl.formatMessage({
                      id: "order.additional.fields.rules.operator",
                    })}
                    onChange={(event) =>
                      update(group, index, "operator", event.target.value)
                    }
                  >
                    {OPERATORS.map((operator) => (
                      <SelectItem
                        key={operator}
                        value={operator}
                        text={intl.formatMessage({
                          id: `order.additional.fields.rules.operator.${operator}`,
                        })}
                      />
                    ))}
                  </Select>
                </Column>
                {!OPTIONAL_VALUE.has(condition.operator) && (
                  <Column lg={4} md={6} sm={4}>
                    {options.length > 0 &&
                    MULTIPLE_VALUES.has(condition.operator) ? (
                      <MultiSelect
                        id={`${idPrefix}-${group}-value-${index}`}
                        titleText={valueLabel}
                        label={valueLabel}
                        items={options}
                        itemToString={(option) =>
                          option?.optionLabel || option?.optionKey || ""
                        }
                        selectedItems={options.filter((option) =>
                          String(condition.value)
                            .split(",")
                            .map((item) => item.trim())
                            .includes(option.optionKey),
                        )}
                        onChange={({ selectedItems }) =>
                          update(
                            group,
                            index,
                            "value",
                            selectedItems
                              .map((option) => option.optionKey)
                              .join(", "),
                          )
                        }
                      />
                    ) : options.length > 0 ? (
                      <Select
                        id={`${idPrefix}-${group}-value-${index}`}
                        labelText={valueLabel}
                        value={condition.value}
                        onChange={(event) =>
                          update(group, index, "value", event.target.value)
                        }
                      >
                        <SelectItem value="" text="" />
                        {condition.value &&
                          !options.some(
                            (option) => option.optionKey === condition.value,
                          ) && (
                            <SelectItem
                              value={condition.value}
                              text={condition.value}
                            />
                          )}
                        {options.map((option) => (
                          <SelectItem
                            key={option.optionKey}
                            value={option.optionKey}
                            text={option.optionLabel || option.optionKey}
                          />
                        ))}
                      </Select>
                    ) : (
                      <TextInput
                        id={`${idPrefix}-${group}-value-${index}`}
                        value={condition.value}
                        labelText={intl.formatMessage({
                          id: MULTIPLE_VALUES.has(condition.operator)
                            ? "order.additional.fields.rules.values"
                            : "order.additional.fields.rules.value",
                        })}
                        onChange={(event) =>
                          update(group, index, "value", event.target.value)
                        }
                      />
                    )}
                  </Column>
                )}
                <Column
                  lg={2}
                  md={2}
                  sm={1}
                  className="additional-field-config__condition-remove"
                >
                  <Button
                    type="button"
                    kind="ghost"
                    size="sm"
                    renderIcon={Subtract}
                    id={`${idPrefix}-${group}-remove-${index}`}
                    onClick={() =>
                      onChange({
                        [group]: value[group].filter((_, i) => i !== index),
                      })
                    }
                  >
                    <FormattedMessage id="order.additional.fields.rules.remove" />
                  </Button>
                </Column>
              </Grid>
            );
          })}
        </Section>
      ))}
    </Section>
  );
};

export default FieldConditionsEditor;
