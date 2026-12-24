import { useEffect, useMemo, useState } from "react";
import { getFromOpenElisServer } from "../utils/Utils";

const endpoints = {
  rejectionReasons: "/rest/test-rejection-reasons",
  units: "/rest/displayList/UNIT_OF_MEASURE",
  unitAssignments: "/rest/sample-type-uoms/assignments",
  referralReasons: "/rest/referral-reasons",
  referralOrganizations: "/rest/referral-organizations",
  sampleTypes: "/rest/user-sample-types",
  fixedFields: "/rest/sample-additional-fields/fixed",
};

// Metadata belongs to this mounted wizard, never a global/session cache.
// Loading starts only when the samples step is first needed. Standalone
// consumers may supply the same data to their sample cards.
export default function useOrderEntryCatalogs(
  enabled = true,
  inherited,
  scopeKey,
) {
  const scope = useMemo(
    () => ({
      completed: new Set(),
      pending: new Set(),
      controller: new AbortController(),
    }),
    [scopeKey],
  );
  const [state, setState] = useState({ scope, data: {} });
  const data = state.scope === scope ? state.data : {};
  useEffect(() => () => scope.controller.abort(), [scope]);
  useEffect(() => {
    if (!enabled || inherited) return;
    const { controller, completed, pending } = scope;
    Object.entries(endpoints).forEach(([key, endpoint]) => {
      if (completed.has(key) || pending.has(key)) return;
      pending.add(key);
      getFromOpenElisServer(
        endpoint,
        (response) => {
          pending.delete(key);
          if (controller.signal.aborted) return;
          const valid =
            key === "unitAssignments"
              ? response &&
                typeof response === "object" &&
                !Array.isArray(response)
              : key === "units"
                ? Array.isArray(response) ||
                  Array.isArray(response?.existingUomList)
                : Array.isArray(response);
          if (valid) completed.add(key);
          // Failures remain retryable the next time the samples step opens.
          setState((previous) => ({
            scope,
            data: {
              ...(previous.scope === scope ? previous.data : {}),
              [key]: response,
            },
          }));
        },
        controller.signal,
      );
    });
  }, [enabled, inherited, scope]);
  return inherited || data;
}
