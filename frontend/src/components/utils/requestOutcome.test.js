import { requestSucceeded } from "./requestOutcome";
it.each([
  undefined,
  null,
  false,
  { error: "Network unavailable" },
  { status: 403 },
  { statusCode: 409 },
  { status: "500" },
  { ok: false },
  { success: false },
])("does not discard inputs for a failed callback response %j", (body) =>
  expect(requestSucceeded(body)).toBe(false),
);
it.each([true, {}, { success: true }, { status: 201 }])(
  "accepts successful legacy response shapes %j",
  (body) => expect(requestSucceeded(body)).toBe(true),
);
