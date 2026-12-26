import { useEffect, useState } from "react";
import { getFromOpenElisServer } from "../utils/Utils";

export type ResultLifecycleRecord = {
  analysisId: string;
  testName: string;
  disposition: "CURRENT" | "VOID" | "SUPERSEDED";
  reason?: string;
  actorName?: string;
  occurredAt?: string;
  replacementAnalysisId?: string;
  canVoid: boolean;
};

export default function useResultLifecycle(
  patientId: string,
  revision: number,
  enabled: boolean,
) {
  const [records, setRecords] = useState<Record<string, ResultLifecycleRecord>>(
    {},
  );
  const [unavailable, setUnavailable] = useState(false);
  useEffect(() => {
    let current = true;
    const controller = new AbortController();
    setRecords({});
    setUnavailable(false);
    if (enabled) {
      getFromOpenElisServer(
        `/rest/patient-history/${encodeURIComponent(patientId)}/results/lifecycle`,
        (body) => {
          if (!current) return;
          if (Array.isArray(body)) {
            setRecords(
              Object.fromEntries(
                body.map((row) => [String(row.analysisId), row]),
              ),
            );
          } else {
            setUnavailable(true);
          }
        },
        controller.signal,
      );
    }
    return () => {
      current = false;
      controller.abort();
    };
  }, [patientId, revision, enabled]);
  return { records, unavailable };
}
