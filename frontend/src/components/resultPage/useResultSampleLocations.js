import { useCallback, useEffect, useMemo, useState } from "react";
import { getFromOpenElisServer } from "../utils/Utils";

// Keep requests inside this result set. Row IDs are reused by later searches.
export default function useResultSampleLocations(resultItems) {
  const identity = JSON.stringify(
    (resultItems || []).map((item) => [
      item.id,
      item.analysisId,
      item.sampleItemId,
    ]),
  );
  const scope = useMemo(() => ({ pending: new Map() }), [identity]);
  const [state, setState] = useState({ scope: null, locations: {} });
  const locations = state.scope === scope ? state.locations : {};
  const setLocations = useCallback(
    (update) => {
      setState((previous) => ({
        scope,
        locations: update(previous.scope === scope ? previous.locations : {}),
      }));
    },
    [scope],
  );

  useEffect(
    () => () => {
      scope.pending.forEach(({ controller }) => controller.abort());
      scope.pending.clear();
    },
    [scope],
  );

  const loadLocation = useCallback(
    (rowId, sampleItemId) => {
      if (!sampleItemId || locations[rowId]) return;
      const key = String(sampleItemId);
      const pending = scope.pending.get(key);
      if (pending) {
        pending.rowIds.add(rowId);
        return;
      }
      const controller = new AbortController();
      const rowIds = new Set([rowId]);
      scope.pending.set(key, { controller, rowIds });
      getFromOpenElisServer(
        `/rest/storage/sample-items/${encodeURIComponent(sampleItemId)}`,
        (response) => {
          if (controller.signal.aborted) return;
          scope.pending.delete(key);
          const location = {
            locationPath:
              response?.hierarchicalPath || response?.location || "",
            sampleItemId,
            sampleItemExternalId: response?.sampleItemExternalId || null,
            sampleAccessionNumber: response?.sampleAccessionNumber || "",
          };
          setLocations((previous) => {
            const next = { ...previous };
            rowIds.forEach((id) => {
              // Preserve any location assignment that completed during this read.
              if (!next[id]) next[id] = location;
            });
            return next;
          });
        },
        controller.signal,
      );
    },
    [locations, scope, setLocations],
  );

  return [locations, setLocations, loadLocation];
}

// Request after React commits the expanded row, never while rendering it.
export function ResultSampleLocationLoader({
  rowId,
  sampleItemId,
  loadLocation,
}) {
  useEffect(() => {
    loadLocation(rowId, sampleItemId);
  }, [rowId, sampleItemId, loadLocation]);
  return null;
}
