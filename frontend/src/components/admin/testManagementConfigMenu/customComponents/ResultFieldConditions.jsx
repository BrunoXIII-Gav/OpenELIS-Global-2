import React from "react";
import { Checkbox } from "@carbon/react";
import { useIntl } from "react-intl";
import FieldConditionsEditor, {
  rulesFromMetadata,
} from "./FieldConditionsEditor";
import { resultFieldMetadata } from "../../../utils/resultFieldRules";

export default function ResultFieldConditions({
  field,
  fields,
  idPrefix,
  disabled,
  onChange,
}) {
  const intl = useIntl();
  const metadata = resultFieldMetadata(field);
  const enabled = Boolean(metadata.rules);
  const draft = rulesFromMetadata(metadata);
  const save = (next) => onChange(JSON.stringify(next));
  const update = (patch) => {
    const value = { ...draft, ...patch };
    const rules = { logic: value.rulesLogic };
    for (const group of ["visibleWhen", "requiredWhen"]) {
      rules[group] = value[group].map(({ fieldKey, operator, value: raw }) =>
        ["in", "notin"].includes(operator)
          ? {
              fieldKey,
              operator,
              values: String(raw)
                .split(",")
                .map((item) => item.trim())
                .filter(Boolean),
            }
          : { fieldKey, operator, value: raw },
      );
    }
    save({ ...metadata, rules });
  };
  return (
    <fieldset
      className="test-additional-fields__conditions"
      disabled={disabled}
    >
      <Checkbox
        id={`${idPrefix}-enabled`}
        labelText={intl.formatMessage({
          id: "test.additionalFields.conditions.enable",
        })}
        checked={enabled}
        onChange={(_, { checked }) => {
          const next = { ...metadata };
          if (checked)
            next.rules = { logic: "ALL", visibleWhen: [], requiredWhen: [] };
          else delete next.rules;
          save(next);
        }}
      />
      {enabled && (
        <FieldConditionsEditor
          compact
          idPrefix={idPrefix}
          fields={fields}
          value={draft}
          onChange={update}
        />
      )}
    </fieldset>
  );
}
