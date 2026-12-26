import type { IntlShape } from "react-intl";

type StatusKind = "order" | "sample" | "result";

// Legacy history responses contain display text rather than a translation key.
// Match only known system statuses; preserve configured laboratory values.
const statusMessages: Record<string, string> = {
  entered: "status.sample.entered",
  "test entered": "status.sample.notStarted",
  "all tests have been run on this sample": "status.sample.finished",
  "all tests have been run for this sample": "status.sample.finished",
  "all tests have been run for this order": "status.sample.finished",
  "no tests have been run for this sample": "status.sample.notStarted",
  "no tests have been run on this sample": "status.sample.notStarted",
  "no tests have been run for this order": "status.sample.notStarted",
  "some tests have been run on this sample": "status.sample.started",
  "some tests have been run for this sample": "status.sample.started",
  "some tests have been run for this order": "status.sample.started",
  "testing started": "status.sample.started",
  "testing finished": "status.sample.finished",
  "not started": "status.test.notStarted",
  notstarted: "status.test.notStarted",
  "in progress": "status.test.started",
  inprogress: "status.test.started",
  "started but not finished": "status.test.started",
  "results final": "status.test.valid",
  finalized: "status.test.valid",
  finalised: "status.test.valid",
  completed: "status.test.valid",
  "accepted by technician": "status.test.tech.accepted",
  "technical acceptance": "status.test.tech.accepted",
  "not accepted by technician": "status.test.tech.rejected",
  "technical rejected": "status.test.tech.rejected",
  "not accepted by biologist": "status.test.biologist.reject",
  "biologist rejected": "status.test.biologist.reject",
  "sample rejected": "status.sample.rejected",
  samplerejected: "status.sample.rejected",
  disposed: "status.sample.disposed",
  realized: "status.sample.realized",
  "non conforming order": "status.order.nonConforming",
  "non conforming sample": "status.sample.nonConforming",
};

const formatKnownMessage = (
  intl: IntlShape,
  id: string | undefined,
  raw: string,
) => (id && intl.messages[id] ? intl.formatMessage({ id }) : raw || "-");

export const historyStatus = (
  intl: IntlShape,
  value: string | null | undefined,
  kind: StatusKind,
) => {
  const raw = String(value || "").trim();
  const normalized = raw.toLowerCase().replace(/[-_\s]+/g, " ");
  let id = statusMessages[normalized];
  if (normalized === "finished") {
    id = kind === "order" ? "status.sample.finished" : "status.test.valid";
  } else if (normalized === "started") {
    id = kind === "order" ? "status.sample.started" : "status.test.started";
  } else if (["canceled", "cancelled"].includes(normalized)) {
    id = kind === "result" ? "status.test.canceled" : "status.sample.cancelled";
  } else if (["nonconforming", "non conforming"].includes(normalized)) {
    id =
      kind === "order"
        ? "status.order.nonConforming"
        : "status.sample.nonConforming";
  } else if (raw.startsWith("status.")) {
    id = raw;
  }
  return formatKnownMessage(intl, id, raw);
};

export const historyPriority = (
  intl: IntlShape,
  value: string | null | undefined,
) => {
  const raw = String(value || "").trim();
  const code = raw.toUpperCase().replace(/[\s-]+/g, "_");
  return formatKnownMessage(intl, `config.display.value.${code}`, raw);
};
