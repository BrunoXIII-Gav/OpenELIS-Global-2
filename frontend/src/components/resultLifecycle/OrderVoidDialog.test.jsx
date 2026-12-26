import React from "react";
import { act, fireEvent, render, screen } from "@testing-library/react";
import { waitFor } from "@testing-library/dom";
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
const onVoided = jest.fn();
const mount = () =>
  render(
    <IntlProvider locale="en" messages={messages}>
      <SampleVoidDialog
        scope="order"
        patientId="10"
        record={{ sampleId: "3", accessionNumber: "SYNTHETIC-ORDER" }}
        onClose={jest.fn()}
        onVoided={onVoided}
      />
    </IntlProvider>,
  );
const submit = () => screen.getByRole("button", { name: /Annul order/ });
const confirm = () => {
  fireEvent.change(screen.getByLabelText("Reason (required)"), {
    target: { value: " Wrong order " },
  });
  fireEvent.click(screen.getByLabelText(messages["order.lifecycle.confirm"]));
};
beforeEach(() => {
  jest.clearAllMocks();
  preview = {
    fingerprint: "scope1",
    canVoid: true,
    blockers: [],
    samples: [
      {
        id: "11",
        sampleItemExternalId: "1.1",
        accessionNumber: "SYNTHETIC-ORDER",
      },
      {
        id: "12",
        sampleItemExternalId: "1.2",
        accessionNumber: "SYNTHETIC-ORDER",
      },
    ],
    tests: [
      {
        analysisId: "20",
        sampleItemId: "11",
        testName: "Delivered test",
        delivered: true,
        validated: true,
        recorded: true,
      },
    ],
  };
  getFromOpenElisServer.mockImplementation((url, callback) =>
    callback(preview),
  );
});
test("lists every specimen and delivered test before enabling whole-order annulment", () => {
  mount();
  expect(screen.getByText("1.1")).toBeTruthy();
  expect(screen.getByText("1.2")).toBeTruthy();
  expect(screen.getByText("Delivered")).toBeTruthy();
  expect(submit().disabled).toBe(true);
  fireEvent.change(screen.getByLabelText("Reason (required)"), {
    target: { value: "reason" },
  });
  expect(submit().disabled).toBe(true);
});
test("sends one confirmed order operation with the exact preview and trimmed reason", async () => {
  postToOpenElisServerFullResponse.mockImplementation((url, body, callback) =>
    callback({ ok: true }),
  );
  mount();
  confirm();
  await act(async () => fireEvent.click(submit()));
  expect(postToOpenElisServerFullResponse).toHaveBeenCalledWith(
    "/rest/patient-history/10/orders/lifecycle/3/void",
    JSON.stringify({
      reason: "Wrong order",
      confirmed: true,
      fingerprint: "scope1",
    }),
    expect.any(Function),
  );
  expect(onVoided).toHaveBeenCalledTimes(1);
});
test("a stale order requires refreshed scope and renewed confirmation", async () => {
  postToOpenElisServerFullResponse.mockImplementation((url, body, callback) =>
    callback({
      ok: false,
      json: async () => ({ error: "order.lifecycle.stalePreview" }),
    }),
  );
  mount();
  confirm();
  await act(async () => fireEvent.click(submit()));
  expect(submit().disabled).toBe(true);
  expect(
    screen.getByLabelText(messages["order.lifecycle.confirm"]).checked,
  ).toBe(false);
  preview = { ...preview, fingerprint: "scope2" };
  fireEvent.click(
    screen.getByRole("button", { name: messages["sample.lifecycle.refresh"] }),
  );
  await waitFor(() =>
    expect(screen.getByLabelText("Reason (required)").value).toBe(
      " Wrong order ",
    ),
  );
  expect(submit().disabled).toBe(true);
  fireEvent.click(screen.getByLabelText(messages["order.lifecycle.confirm"]));
  expect(submit().disabled).toBe(false);
});
test("does not submit when any scoped dependency or permission blocks the order", () => {
  preview = {
    ...preview,
    canVoid: false,
    blockers: ["sample.lifecycle.sharedData"],
  };
  mount();
  expect(submit().disabled).toBe(true);
  expect(postToOpenElisServerFullResponse).not.toHaveBeenCalled();
});
test("empty orders can be confirmed after an authorized empty preview", () => {
  preview = { ...preview, samples: [], tests: [] };
  mount();
  confirm();
  expect(submit().disabled).toBe(false);
});
