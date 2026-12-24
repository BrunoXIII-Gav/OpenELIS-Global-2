import React from "react";
import { render, act, fireEvent } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import { MemoryRouter } from "react-router-dom";
import ValidationPage from "./Index";
import { ConfigurationContext, NotificationContext } from "../layout/Layout";
import { getFromOpenElisServer, postToOpenElisServer } from "../utils/Utils";
import messages from "../../languages/en.json";
jest.mock("../layout/Layout", () => ({
  ConfigurationContext: require("react").createContext({}),
  NotificationContext: require("react").createContext({}),
}));
jest.mock("../utils/Utils", () => ({
  getFromOpenElisServer: jest.fn(),
  postToOpenElisServer: jest.fn(),
  Roles: { VALIDATION: "Validation" },
}));
const row = {
  analysisId: "501",
  accessionNumber: "TEST-1",
  testName: "Example (Blood)",
  result: "10",
  resultType: "N",
  isAccepted: true,
  validationDate: "2026-12-23",
  readOnly: false,
};
let data, permitted, notifications, oldFetch;
const queries = () =>
  getFromOpenElisServer.mock.calls.filter(([url]) =>
    url.startsWith("/rest/AccessionValidation?"),
  );
beforeEach(() => {
  jest.clearAllMocks();
  permitted = true;
  data = { currentUserIsMedicalValidator: true, resultList: [{ ...row }] };
  notifications = {
    addNotification: jest.fn(),
    setNotificationVisible: jest.fn(),
    notificationVisible: false,
  };
  window.history.replaceState(
    {},
    "",
    "/validation?type=order&accessionNumber=TEST-1",
  );
  oldFetch = global.fetch;
  global.fetch = jest.fn().mockResolvedValue({
    ok: true,
    blob: async () => new Blob(["pdf"], { type: "application/pdf" }),
  });
  window.URL.createObjectURL = jest.fn(() => "blob:test-preview");
  window.URL.revokeObjectURL = jest.fn();
  getFromOpenElisServer.mockImplementation((url, callback) => {
    if (url.startsWith("/rest/AccessionValidation?"))
      Promise.resolve().then(() =>
        callback(
          JSON.parse(
            JSON.stringify({
              ...data,
              ...(data.paging
                ? {
                    paging: {
                      ...data.paging,
                      currentPage:
                        new URL(url, "https://example.test").searchParams.get(
                          "page",
                        ) || 1,
                    },
                  }
                : {}),
            }),
          ),
        ),
      );
    else if (url === "/rest/professional-profile-permissions")
      callback({ hasValidationPermission: permitted });
    else callback([]);
  });
});
afterEach(() => {
  global.fetch = oldFetch;
  window.history.replaceState({}, "", "/");
});
const show = async () => {
  let view;
  await act(async () => {
    view = render(
      <IntlProvider locale="en" messages={messages}>
        <MemoryRouter>
          <ConfigurationContext.Provider
            value={{ configurationProperties: {} }}
          >
            <NotificationContext.Provider value={notifications}>
              <ValidationPage />
            </NotificationContext.Provider>
          </ConfigurationContext.Provider>
        </MemoryRouter>
      </IntlProvider>,
    );
  });
  return view;
};
const review = async (view) => {
  expect(view.getByTestId("Save-btn").disabled).toBe(true);
  await act(async () => {
    fireEvent.click(
      view.getByRole("button", { name: messages["validation.preview.button"] }),
    );
  });
  const confirmation = view.container.querySelector(
    "#preview-reviewed-confirmation",
  );
  expect(confirmation.disabled).toBe(false);
  fireEvent.click(confirmation);
  expect(view.getByTestId("Save-btn").disabled).toBe(false);
};
test("successful validation rereads the active query and resets medical preview confirmation", async () => {
  const view = await show();
  await review(view);
  const url = queries()[0][0];
  postToOpenElisServer.mockImplementation((endpoint, body, callback, ids) =>
    callback(200, ids),
  );
  await act(async () => {
    fireEvent.click(view.getByTestId("Save-btn"));
  });
  expect(postToOpenElisServer).toHaveBeenCalledTimes(1);
  expect(
    JSON.parse(postToOpenElisServer.mock.calls[0][1])
      .medicalValidationConfirmed,
  ).toBe(true);
  expect(queries()).toHaveLength(2);
  expect(queries()[1][0]).toBe(url);
  expect(view.getByTestId("Save-btn").disabled).toBe(true);
  expect(
    view.container.querySelector("#preview-reviewed-confirmation").checked,
  ).toBe(false);
  expect(
    getFromOpenElisServer.mock.calls.filter(
      ([url]) => url === "/rest/professional-profile-permissions",
    ),
  ).toHaveLength(2);
});
test.each([403, 409, 500])(
  "HTTP %s keeps the current query and does not announce a successful refresh",
  async (status) => {
    const view = await show();
    await review(view);
    postToOpenElisServer.mockImplementation((endpoint, body, callback, ids) =>
      callback(status, ids),
    );
    await act(async () => {
      fireEvent.click(view.getByTestId("Save-btn"));
    });
    expect(queries()).toHaveLength(1);
    expect(
      view.container.querySelector("#preview-reviewed-confirmation").checked,
    ).toBe(true);
  },
);
test.each(["permission", "profile", "locked", "date"])(
  "%s restriction continues to block saving",
  async (reason) => {
    if (reason === "permission") permitted = false;
    if (reason === "profile") data.currentUserIsMedicalValidator = false;
    if (reason === "locked") data.resultList[0].readOnly = true;
    if (reason === "date") data.resultList[0].validationDate = "";
    const view = await show();
    expect(view.getByTestId("Save-btn").disabled).toBe(true);
    await act(async () => {
      fireEvent.click(view.getByTestId("Save-btn"));
    });
    expect(postToOpenElisServer).not.toHaveBeenCalled();
  },
);
test("a failed search closes its loading indicator and reports an error", async () => {
  getFromOpenElisServer.mockImplementation((url, cb) =>
    cb(
      url.startsWith("/rest/AccessionValidation?")
        ? undefined
        : { hasValidationPermission: true },
    ),
  );
  const view = await show();
  expect(view.container.querySelector(".cds--loading-overlay")).toBeNull();
  expect(notifications.addNotification).toHaveBeenCalledWith(
    expect.objectContaining({
      kind: "error",
      message: messages["server.error.msg"],
    }),
  );
});

test("saving from the second server page rereads that page rather than the initial URL", async () => {
  data.paging = { totalPages: 2, currentPage: 1 };
  const view = await show();
  await act(async () => {
    fireEvent.click(view.container.querySelector("#loadnextresults"));
  });
  expect(queries().at(-1)[0]).toContain("&page=2");
  const pageUrl = queries().at(-1)[0];
  await review(view);
  postToOpenElisServer.mockImplementation((_endpoint, _body, callback, ids) =>
    callback(200, ids),
  );
  await act(async () => {
    fireEvent.click(view.getByTestId("Save-btn"));
  });
  expect(queries().at(-1)[0]).toBe(pageUrl);
});

test("an old validation search cannot overwrite the newest results", async () => {
  getFromOpenElisServer.mockImplementation((url, callback) => {
    if (!url.startsWith("/rest/AccessionValidation?"))
      callback(
        url.includes("professional-profile")
          ? { hasValidationPermission: true }
          : [],
      );
  });
  const view = await show();
  const old = queries()[0];
  await act(async () => {
    fireEvent.change(view.container.querySelector("#accessionNumber"), {
      target: { value: "TEST-2" },
    });
  });
  await act(async () => {
    fireEvent.submit(view.container.querySelector("form"));
  });
  const latest = queries().at(-1);
  expect(latest[0]).toContain("accessionNumber=TEST-2");
  act(() =>
    latest[1]({
      ...data,
      resultList: [{ ...row, testName: "Current (Blood)" }],
    }),
  );
  act(() =>
    old[1]({ ...data, resultList: [{ ...row, testName: "Obsolete (Blood)" }] }),
  );
  expect(old[2].aborted).toBe(true);
  expect(view.container.textContent).toContain("Current");
  expect(view.container.textContent).not.toContain("Obsolete");
});
