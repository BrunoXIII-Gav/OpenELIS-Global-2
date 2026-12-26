import React from "react";
import { act, fireEvent, render, screen } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import messages from "../../languages/en.json";
import RecordLifecycleActions from "./RecordLifecycleActions";
import { lifecycleGet, lifecyclePost } from "./lifecycleApi";
jest.mock("./lifecycleApi", () => ({
  lifecycleGet: jest.fn(),
  lifecyclePost: jest.fn(),
}));
const show = () =>
  render(
    <IntlProvider locale="en" messages={messages}>
      <RecordLifecycleActions targetType="patient" targetId="30" />
    </IntlProvider>,
  );
beforeEach(() => {
  jest.clearAllMocks();
  lifecyclePost.mockResolvedValue({});
});
test("does not expose destructive actions without permissions", async () => {
  lifecycleGet.mockResolvedValue({});
  await act(async () => {
    show();
  });
  expect(screen.queryByText("Delete record")).toBeNull();
  expect(lifecyclePost).not.toHaveBeenCalled();
});
test("clinical deletion is direct and still requires a reason and explicit confirmation", async () => {
  lifecycleGet.mockImplementation((path) =>
    Promise.resolve(
      path === "/access"
        ? { deletePatient: true }
        : {
            counts: { Patient: 1, Result: 2 },
            blockers: [],
            clinicalData: true,
            externalTasks: ["FHIR Patient/synthetic-patient"],
            canDelete: true,
            fingerprint: "current",
          },
    ),
  );
  await act(async () => {
    show();
  });
  await act(async () => {
    fireEvent.click(
      screen
        .getAllByText("Delete record")
        .find((element) => element.tagName === "BUTTON"),
    );
  });
  const submit = screen.getByText("Confirm").closest("button");
  expect(
    screen.queryByText(messages["record.lifecycle.externalCopiesReview"]),
  ).toBeNull();
  expect(screen.queryByText("FHIR Patient/synthetic-patient")).toBeNull();
  expect(submit.disabled).toBe(true);
  fireEvent.change(screen.getByLabelText("Reason (required)"), {
    target: { value: "Erroneous registration" },
  });
  fireEvent.click(
    screen.getByLabelText("I reviewed the scope and confirm this operation."),
  );
  await act(async () => {
    fireEvent.click(submit);
  });
  expect(lifecyclePost).toHaveBeenCalledWith("/patient/30/delete", {
    reason: "Erroneous registration",
    confirmed: true,
    fingerprint: "current",
  });
  expect(screen.getByText("Operation completed.")).toBeTruthy();
});
test("a failed preview never enables deletion", async () => {
  lifecycleGet.mockImplementation((path) =>
    path === "/access"
      ? Promise.resolve({ deletePatient: true })
      : Promise.reject(new Error("record.lifecycle.unavailable")),
  );
  await act(async () => {
    show();
  });
  await act(async () => {
    fireEvent.click(
      screen
        .getAllByText("Delete record")
        .find((element) => element.tagName === "BUTTON"),
    );
  });
  expect(screen.getByText("Confirm").closest("button").disabled).toBe(true);
  expect(lifecyclePost).not.toHaveBeenCalled();
});

test("retired request and approval grants never expose direct deletion", async () => {
  lifecycleGet.mockResolvedValue({
    suppressPatient: true,
    approveSuppression: true,
  });
  await act(async () => {
    show();
  });
  expect(screen.queryByText("Delete record")).toBeNull();
  expect(lifecyclePost).not.toHaveBeenCalled();
});

const showUserDeactivation = async (preview) => {
  lifecycleGet.mockImplementation((path) =>
    Promise.resolve(path === "/access" ? { deactivateUser: true } : preview),
  );
  await act(async () => {
    render(
      <IntlProvider locale="en" messages={messages}>
        <RecordLifecycleActions targetType="user" targetId="20" />
      </IntlProvider>,
    );
  });
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Deactivate user" }));
  });
  fireEvent.change(screen.getByLabelText("Reason (required)"), {
    target: { value: "Account no longer needed" },
  });
  fireEvent.click(
    screen.getByLabelText("I reviewed the scope and confirm this operation."),
  );
};

test("explains the protected-account restriction when deactivation is blocked", async () => {
  await showUserDeactivation({
    canDeactivate: false,
    blockers: ["record.lifecycle.protectedUser"],
  });
  expect(
    screen.getByText(messages["record.lifecycle.protectedUser"]),
  ).toBeTruthy();
  expect(screen.getByText("Confirm").closest("button").disabled).toBe(true);
  expect(lifecyclePost).not.toHaveBeenCalled();
});

test("explains a deactivation permission denial instead of silently disabling confirmation", async () => {
  await showUserDeactivation({ canDeactivate: false, blockers: [] });
  expect(screen.getByText(messages["record.lifecycle.forbidden"])).toBeTruthy();
  expect(screen.getByText("Confirm").closest("button").disabled).toBe(true);
  expect(lifecyclePost).not.toHaveBeenCalled();
});

test("activity prevents deletion but an authorized user can still deactivate the account", async () => {
  await showUserDeactivation({
    canDeactivate: true,
    canDelete: false,
    blockers: ["record.lifecycle.activityFound"],
    fingerprint: "history",
  });
  expect(
    screen.queryByText(messages["record.lifecycle.irreversible"]),
  ).toBeNull();
  const submit = screen.getByText("Confirm").closest("button");
  expect(submit.disabled).toBe(false);
  await act(async () => {
    fireEvent.click(submit);
  });
  expect(lifecyclePost).toHaveBeenCalledWith("/user/20/deactivate", {
    reason: "Account no longer needed",
    confirmed: true,
    fingerprint: "history",
  });
});
