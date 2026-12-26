import { useEffect, useState } from "react";
import { getFromOpenElisServer } from "../utils/Utils";
export type SampleLifecycleRecord = {
  sampleItemId: string;
  sampleItemExternalId: string;
  annulled: boolean;
  reason?: string;
  actorName?: string;
  occurredAt?: string;
  canVoid: boolean;
};
export default function useSampleLifecycle(
  patientId: string,
  revision: number,
  enabled: boolean,
) {
  const [records, setRecords] = useState<Record<string, SampleLifecycleRecord>>(
      {},
    ),
    [unavailable, setUnavailable] = useState(false);
  useEffect(() => {
    let current = true;
    const controller = new AbortController();
    setRecords({});
    setUnavailable(false);
    if (enabled)
      getFromOpenElisServer(
        `/rest/patient-history/${encodeURIComponent(patientId)}/samples/lifecycle`,
        (body) => {
          if (!current) return;
          if (Array.isArray(body))
            setRecords(
              Object.fromEntries(
                body.map((row) => [String(row.sampleItemId), row]),
              ),
            );
          else setUnavailable(true);
        },
        controller.signal,
      );
    return () => {
      current = false;
      controller.abort();
    };
  }, [patientId, revision, enabled]);
  return { records, unavailable };
}
