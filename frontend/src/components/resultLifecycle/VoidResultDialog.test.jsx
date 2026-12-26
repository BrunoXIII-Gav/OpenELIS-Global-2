import React from "react";
import { act, fireEvent, render, screen } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import messages from "../../languages/en.json";
import VoidResultDialog from "./VoidResultDialog";
import { postToOpenElisServerFullResponse } from "../utils/Utils";
jest.mock("../utils/Utils", () => ({
  postToOpenElisServerFullResponse: jest.fn(),
}));
const onClose = jest.fn(),
  onVoided = jest.fn();
const show = () =>
  render(
    <IntlProvider locale="en" messages={messages}>
      <VoidResultDialog
        patientId="10"
        record={{ analysisId: "20", testName: "Glucose" }}
        onClose={onClose}
        onVoided={onVoided}
      />
    </IntlProvider>,
  );
const fill = () => {
  fireEvent.change(screen.getByLabelText("Reason (required)"), {
    target: { value: " Wrong specimen " },
  });
  fireEvent.click(
    screen.getByLabelText("I confirm this action and the reason entered."),
  );
};
beforeEach(() => jest.clearAllMocks());
test("requires reason and confirmation and posts only the annulment action", async () => {
  show();
  const submit = screen.getByRole("button", { name: /Annul result/ });
  expect(submit.disabled).toBe(true);
  fireEvent.change(screen.getByLabelText("Reason (required)"), {
    target: { value: " Wrong specimen " },
  });
  expect(submit.disabled).toBe(true);
  fireEvent.click(
    screen.getByLabelText("I confirm this action and the reason entered."),
  );
  postToOpenElisServerFullResponse.mockImplementation((url, body, callback) =>
    callback({ ok: true }),
  );
  await act(async () => fireEvent.click(submit));
  expect(postToOpenElisServerFullResponse).toHaveBeenCalledWith(
    "/rest/patient-history/10/results/lifecycle/20/void",
    JSON.stringify({ reason: "Wrong specimen", confirmed: true }),
    expect.any(Function),
  );
  expect(onVoided).toHaveBeenCalledTimes(1);
});
test("retains the reason on a rejected action", async () => {
  show();
  fill();
  postToOpenElisServerFullResponse.mockImplementation((url, body, callback) =>
    callback({
      ok: false,
      json: async () => ({ error: "result.lifecycle.alreadyClosed" }),
    }),
  );
  await act(async () =>
    fireEvent.click(screen.getByRole("button", { name: /Annul result/ })),
  );
  expect(
    screen.getByText("This result has already been closed or superseded."),
  ).toBeTruthy();
  expect(screen.getByLabelText("Reason (required)").value).toBe(
    " Wrong specimen ",
  );
  expect(onVoided).not.toHaveBeenCalled();
});
test("handles a network failure without claiming success", async () => {
  show();
  fill();
  postToOpenElisServerFullResponse.mockImplementation((url, body, callback) =>
    callback({ status: 0 }),
  );
  await act(async () =>
    fireEvent.click(screen.getByRole("button", { name: /Annul result/ })),
  );
  expect(onVoided).not.toHaveBeenCalled();
  expect(screen.getByRole("button", { name: /Annul result/ }).disabled).toBe(
    false,
  );
});
test("prevents duplicate submissions and closing while saving", async () => {
  show();
  fill();
  postToOpenElisServerFullResponse.mockImplementation(() => {});
  await act(async () =>
    fireEvent.click(screen.getByRole("button", { name: /Annul result/ })),
  );
  fireEvent.click(screen.getByRole("button", { name: /Annul result/ }));
  fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
  expect(postToOpenElisServerFullResponse).toHaveBeenCalledTimes(1);
  expect(onClose).not.toHaveBeenCalled();
});
