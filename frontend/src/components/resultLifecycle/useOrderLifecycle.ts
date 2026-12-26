import { useEffect, useState } from "react";
import { getFromOpenElisServer } from "../utils/Utils";
export type OrderLifecycleRecord = {
  sampleId: string;
  accessionNumber: string;
  canVoid: boolean;
};
export default function useOrderLifecycle(
  patientId: string,
  revision: number,
  enabled: boolean,
) {
  const [records, setRecords] = useState<Record<string, OrderLifecycleRecord>>(
    {},
  );
  const [unavailable, setUnavailable] = useState(false);
  useEffect(() => {
    const controller = new AbortController();
    setRecords({});
    setUnavailable(false);
    if (enabled)
      getFromOpenElisServer(
        `/rest/patient-history/${encodeURIComponent(patientId)}/orders/lifecycle`,
        (body) => {
          if (controller.signal.aborted) return;
          if (Array.isArray(body))
            setRecords(
              Object.fromEntries(
                body.map((row) => [String(row.sampleId), row]),
              ),
            );
          else setUnavailable(true);
        },
        controller.signal,
      );
    return () => controller.abort();
  }, [patientId, revision, enabled]);
  return { records, unavailable };
}
