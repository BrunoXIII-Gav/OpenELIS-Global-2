import { getFromOpenElisServer } from "../utils/Utils";

// Parent IDs are already known: independent option lists need not wait for each
// other or for a timer. Cancellation prevents a former selection publishing.
export default function loadAddressHierarchyOptions(parents, onOptions) {
  const controller = new AbortController();
  parents.forEach(({ id, nextLevelIndex }) => {
    getFromOpenElisServer(
      `/rest/address-hierarchy/children?parentId=${id}`,
      (children) => {
        if (!controller.signal.aborted && Array.isArray(children))
          onOptions(nextLevelIndex, children);
      },
      controller.signal,
    );
  });
  return () => controller.abort();
}
