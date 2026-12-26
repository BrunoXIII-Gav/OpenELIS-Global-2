import React from "react";
import { act, render, screen } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import messages from "../../languages/es.json";
import DeletionFollowUp from "./DeletionFollowUp";
import { lifecycleGet } from "./lifecycleApi";
jest.mock("./lifecycleApi", () => ({
  lifecycleGet: jest.fn(),
  lifecyclePost: jest.fn(),
}));
beforeEach(() => jest.clearAllMocks());
test("external-copy follow-up retains its purpose without request, approval or execution controls", async () => {
  lifecycleGet.mockImplementation((path) =>
    Promise.resolve(
      path === "/access"
        ? { deletePatient: true, followUpDeletions: true }
        : [
            {
              id: "receipt",
              targetId: "30",
              reason: "Synthetic reason",
              status: "EXTERNAL_PENDING",
              canResolve: true,
              canApprove: true,
              canExecute: true,
            },
          ],
    ),
  );
  await act(async () => {
    render(
      <IntlProvider locale="es" messages={messages}>
        <DeletionFollowUp />
      </IntlProvider>,
    );
  });
  expect(lifecycleGet).toHaveBeenCalledWith("/follow-up", {
    suppressAccessDeniedDialog: true,
  });
  expect(
    screen
      .getAllByText(messages["record.lifecycle.externalFollowUp"])
      .some((element) => element.tagName === "H3"),
  ).toBe(true);
  expect(screen.queryByRole("button", { name: "Aprobar" })).toBeNull();
  expect(
    screen.queryByRole("button", { name: "Ejecutar supresión" }),
  ).toBeNull();
});
test("retired approval permission cannot load the follow-up records", async () => {
  lifecycleGet.mockResolvedValue({ approveSuppression: true });
  await act(async () => {
    render(
      <IntlProvider locale="es" messages={messages}>
        <DeletionFollowUp />
      </IntlProvider>,
    );
  });
  expect(lifecycleGet).not.toHaveBeenCalledWith("/follow-up", {
    suppressAccessDeniedDialog: true,
  });
});

test("a scoped deletion role does not query the global follow-up or provoke a page access denial", async () => {
  lifecycleGet.mockImplementation((path) =>
    path === "/access"
      ? Promise.resolve({ deletePatient: true, followUpDeletions: false })
      : Promise.reject(new Error("record.lifecycle.forbidden")),
  );
  await act(async () => {
    render(
      <IntlProvider locale="es" messages={messages}>
        <DeletionFollowUp />
      </IntlProvider>,
    );
  });
  expect(lifecycleGet).toHaveBeenCalledTimes(1);
  expect(lifecycleGet).toHaveBeenCalledWith("/access");
  expect(
    screen.queryByText(messages["record.lifecycle.externalFollowUp"]),
  ).toBeNull();
});
