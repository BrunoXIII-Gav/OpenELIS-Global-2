import { useCallback, useEffect, useRef } from "react";
import { getFromOpenElisServer } from "../utils/Utils";

// One independent read channel per hook instance; writes and access checks keep
// their own lifetimes. An aborted callback must never publish stale data.
export default function useLatestRead() {
  const pending = useRef(null);
  const cancel = useCallback(() => pending.current?.abort(), []);
  useEffect(() => cancel, [cancel]);
  const read = useCallback((endpoint, callback) => {
    pending.current?.abort();
    const controller = new AbortController();
    pending.current = controller;
    getFromOpenElisServer(
      endpoint,
      (response) => {
        if (!controller.signal.aborted) callback(response);
      },
      controller.signal,
    );
  }, []);
  return { read, cancel };
}
