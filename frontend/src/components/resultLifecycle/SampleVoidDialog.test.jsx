import React from "react";
import { act, fireEvent, render, screen } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import messages from "../../languages/en.json";
import SampleVoidDialog from "./SampleVoidDialog";
import {
  getFromOpenElisServer,
  postToOpenElisServerFullResponse,
} from "../utils/Utils";
jest.mock("../utils/Utils", () => ({
  getFromOpenElisServer: jest.fn(),
  postToOpenElisServerFullResponse: jest.fn(),
}));
let preview;
const onClose = jest.fn(),
  onVoided = jest.fn();
const show = () =>
  render(
    <IntlProvider locale="en" messages={messages}>
      <SampleVoidDialog
        patientId="25"
        record={{ sampleItemId: "11", sampleItemExternalId: "1.1" }}
        onClose={onClose}
        onVoided={onVoided}
      />
    </IntlProvider>,
  );
const submit = () => screen.getByRole("button", { name: /Annul sample/ });
const fill = () => {
  fireEvent.change(screen.getByLabelText("Reason (required)"), {
    target: { value: " Wrong specimen " },
  });
  fireEvent.click(
    screen.getByLabelText(
      "I reviewed the affected samples and tests and confirm the annulment.",
    ),
  );
};
beforeEach(() => {
  jest.clearAllMocks();
  preview = {
    sampleItemId: "11",
    fingerprint: "current",
    canVoid: true,
    blockers: [],
    samples: [
      { id: "11", sampleItemExternalId: "1.1", accessionNumber: "SYNTHETIC" },
      { id: "12", sampleItemExternalId: "1.2", accessionNumber: "SYNTHETIC" },
    ],
    tests: [
      {
        analysisId: "20",
        testName: "Synthetic test",
        recorded: true,
        validated: true,
        delivered: true,
        alreadyClosed: false,
      },
    ],
  };
  getFromOpenElisServer.mockImplementation((path, callback) =>
    callback(preview),
  );
});
test("shows derived samples and delivered results before enabling confirmation", () => {
  show();
  expect(screen.getByText("1.2")).toBeTruthy();
  expect(screen.getByText("Delivered")).toBeTruthy();
  expect(submit().disabled).toBe(true);
  fireEvent.change(screen.getByLabelText("Reason (required)"), {
    target: { value: "reason" },
  });
  expect(submit().disabled).toBe(true);
});
test("submits reason, explicit confirmation and exact preview fingerprint", async () => {
  show();
  fill();
  postToOpenElisServerFullResponse.mockImplementation((path, body, callback) =>
    callback({ ok: true }),
  );
  await act(async () => fireEvent.click(submit()));
  expect(postToOpenElisServerFullResponse).toHaveBeenCalledWith(
    "/rest/patient-history/25/samples/lifecycle/11/void",
    JSON.stringify({
      reason: "Wrong specimen",
      confirmed: true,
      fingerprint: "current",
    }),
    expect.any(Function),
  );
  expect(onVoided).toHaveBeenCalledTimes(1);
});
test("a failed preview cannot submit", () => {
  preview = undefined;
  show();
  expect(submit().disabled).toBe(true);
  expect(screen.getByLabelText("Reason (required)").disabled).toBe(true);
  expect(postToOpenElisServerFullResponse).not.toHaveBeenCalled();
});
test("a permission or dependency blocker cannot submit", () => {
  preview = {
    ...preview,
    canVoid: false,
    fingerprint: "",
    samples: [],
    tests: [],
    blockers: ["sample.lifecycle.forbidden"],
  };
  show();
  expect(screen.getByText(messages["sample.lifecycle.forbidden"])).toBeTruthy();
  expect(submit().disabled).toBe(true);
});
test("a stale preview requires refresh and renewed confirmation while retaining the reason", async () => {
  show();
  fill();
  postToOpenElisServerFullResponse.mockImplementation((path, body, callback) =>
    callback({
      ok: false,
      json: async () => ({ error: "sample.lifecycle.stalePreview" }),
    }),
  );
  await act(async () => fireEvent.click(submit()));
  expect(submit().disabled).toBe(true);
  expect(screen.getByLabelText("Reason (required)").value).toBe(
    " Wrong specimen ",
  );
  preview = { ...preview, fingerprint: "fresh" };
  await act(async () =>
    fireEvent.click(screen.getByRole("button", { name: "Refresh preview" })),
  );
  expect(submit().disabled).toBe(true);
  fireEvent.click(
    screen.getByLabelText(
      "I reviewed the affected samples and tests and confirm the annulment.",
    ),
  );
  postToOpenElisServerFullResponse.mockImplementation((path, body, callback) =>
    callback({ ok: true }),
  );
  await act(async () => fireEvent.click(submit()));
  expect(
    JSON.parse(postToOpenElisServerFullResponse.mock.calls[1][1]).fingerprint,
  ).toBe("fresh");
});
test("network failure leaves the dialog available and claims no success", async () => {
  show();
  fill();
  postToOpenElisServerFullResponse.mockImplementation((path, body, callback) =>
    callback({ status: 0 }),
  );
  await act(async () => fireEvent.click(submit()));
  expect(onVoided).not.toHaveBeenCalled();
  expect(submit().disabled).toBe(false);
});
