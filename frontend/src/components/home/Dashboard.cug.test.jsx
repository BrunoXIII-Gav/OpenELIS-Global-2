import { Router } from "react-router-dom";
import { createMemoryHistory } from "history";
import React from "react";
import { act, fireEvent, render, wait } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import HomeDashBoard from "./Dashboard";
import { NotificationContext } from "../layout/Layout";
import UserSessionDetailsContext from "../../UserSessionDetailsContext";
import { getFromOpenElisServer } from "../utils/Utils";
import messages from "../../languages/en.json";

jest.mock("../utils/Utils", () => ({
  getFromOpenElisServer: jest.fn(),
  hasRole: () => true,
}));

const panels = [
  [
    "dashboard.awaiting.sample.label",
    "/SampleManagement?accessionNumber=5415.1",
  ],
  ["dashboard.in.progress.label", "/ModifyOrder?accessionNumber=5415.1"],
  [
    "dashboard.awaiting.results.label",
    "/result?type=order&doRange=false&accessionNumber=5415.1",
  ],
  [
    "dashboard.validation.ready.label",
    "/validation?type=order&accessionNumber=5415.1",
  ],
  ["dashboard.complete.orders.label", null],
  [
    "dashboard.alternate.order.flow.label",
    "/ModifyOrder?accessionNumber=5415.1",
  ],
];
let rows;
let patientAccess;
let patientLoadFails;
const notifications = {
  addNotification: jest.fn(),
  setNotificationVisible: jest.fn(),
  notificationVisible: false,
};
const clipboard = Object.getOwnPropertyDescriptor(navigator, "clipboard");

beforeEach(() => {
  jest.clearAllMocks();
  patientAccess = false;
  patientLoadFails = false;
  rows = [
    {
      id: "1",
      priority: "ROUTINE",
      orderDate: "2026-10-29 10:00:00",
      labNumber: "LNG0000000000078",
      cugCode: "5415.1",
      patientId: "patient",
      testName: "Test",
      testSection: "1",
    },
  ];
  Object.defineProperty(navigator, "clipboard", {
    configurable: true,
    value: { writeText: jest.fn().mockResolvedValue() },
  });
  getFromOpenElisServer.mockImplementation((url, callback) => {
    if (url.endsWith("PATIENTS_WITHOUT_ORDERS/summary"))
      callback({ allowed: patientAccess, total: 101 });
    else if (url.includes("PATIENTS_WITHOUT_ORDERS?"))
      callback(
        patientLoadFails ? undefined : { displayItems: rows, totalItems: 101 },
      );
    else if (url.startsWith("/rest/user-test-sections"))
      callback([{ id: "1", value: "Unit" }]);
    else if (
      url.includes("visibility-config") ||
      url.includes("waiting-time-config")
    )
      callback({});
    else if (url.includes("/metrics?")) callback({});
    else callback({ displayItems: rows });
  });
});

test("patients without orders is the first tile and opens exactly two columns", async () => {
  patientAccess = true;
  rows = [{ id: "10", cugCode: "5425", lastModifiedBy: "registration-user" }];
  const view = openPanel("dashboard.patientsWithoutOrders.label");
  await wait(() => expect(view.getByText("5425")).toBeTruthy());
  const headers = view.container.querySelectorAll("thead th");
  expect(headers.length).toBe(2);
  expect(headers[0].textContent).toContain(
    messages["patient.cug.prefix.label"],
  );
  expect(headers[1].textContent).toContain(
    messages["dashboard.patientsWithoutOrders.user"],
  );
  expect(view.getByText("registration-user")).toBeTruthy();
  expect(
    view.queryByLabelText(messages["dashboard.filter.startDate"]),
  ).toBeNull();
  fireEvent.click(view.container.querySelector("#minimizeIcon"));
  expect(
    view.container.querySelector(".home-dashboard-container > .dashboard-tile")
      .textContent,
  ).toContain(messages["dashboard.patientsWithoutOrders.label"]);
  expect(
    view.container.querySelectorAll(
      ".home-dashboard-container > .dashboard-tile",
    )[1].textContent,
  ).toContain(messages["dashboard.in.progress.label"]);
});

test("patients without orders requests the next server page", async () => {
  patientAccess = true;
  rows = [{ id: "10", cugCode: "5425", lastModifiedBy: "creator" }];
  const view = openPanel("dashboard.patientsWithoutOrders.label");
  await wait(() => expect(view.getByText("creator")).toBeTruthy());
  rows = [{ id: "11", cugCode: "5426", lastModifiedBy: "editor" }];
  fireEvent.click(
    view.getByRole("button", { name: messages["pagination.forward"] }),
  );
  await wait(() => expect(view.getByText("editor")).toBeTruthy());
  expect(getFromOpenElisServer).toHaveBeenCalledWith(
    "/rest/home-dashboard/PATIENTS_WITHOUT_ORDERS?page=2&pageSize=100",
    expect.any(Function),
  );
  expect(view.queryByText("5425")).toBeNull();
});

test("patients without orders is hidden without patient read access", () => {
  const view = openPanel("dashboard.in.progress.label");
  expect(
    view.queryByText(messages["dashboard.patientsWithoutOrders.label"]),
  ).toBeNull();
  expect(
    getFromOpenElisServer.mock.calls.some(([url]) =>
      url.includes("PATIENTS_WITHOUT_ORDERS?"),
    ),
  ).toBe(false);
});

test("a failed patient request shows an error and retry instead of silently reporting zero patients", async () => {
  patientAccess = true;
  patientLoadFails = true;
  const view = openPanel("dashboard.patientsWithoutOrders.label");
  await wait(() =>
    expect(
      view.getByText(messages["dashboard.patientsWithoutOrders.loadError"]),
    ).toBeTruthy(),
  );
  expect(view.getByText("101")).toBeTruthy();
  expect(view.container.querySelector(".cds--pagination")).toBeNull();
  patientLoadFails = false;
  rows = [{ id: "10", cugCode: "5425", lastModifiedBy: "registrar" }];
  fireEvent.click(
    view.getByRole("button", {
      name: messages["dashboard.patientsWithoutOrders.retry"],
    }),
  );
  await wait(() => expect(view.getByText("5425")).toBeTruthy());
  expect(
    view.queryByText(messages["dashboard.patientsWithoutOrders.loadError"]),
  ).toBeNull();
});

afterAll(() => {
  if (clipboard) Object.defineProperty(navigator, "clipboard", clipboard);
  else delete navigator.clipboard;
});

const openPanel = (title) => {
  const history = createMemoryHistory({ initialEntries: ["/"] });
  const view = render(
    <Router history={history}>
      <IntlProvider locale="en" messages={messages}>
        <UserSessionDetailsContext.Provider value={{ userSessionDetails: {} }}>
          <NotificationContext.Provider value={notifications}>
            <HomeDashBoard />
          </NotificationContext.Provider>
        </UserSessionDetailsContext.Provider>
      </IntlProvider>
    </Router>,
  );
  fireEvent.click(view.getByText(messages[title]));
  return { ...view, history };
};

test.each(panels)(
  "%s displays and copies only CUG, retaining its destination",
  async (title, href) => {
    const view = openPanel(title);
    await wait(() => expect(view.getByText("5415.1")).toBeTruthy());
    const header = view.container.querySelector("thead");
    expect(header.textContent).toContain("CUG");
    expect(header.textContent).not.toContain(messages["eorder.labNumber"]);
    expect(view.queryByText("LNG0000000000078")).toBeNull();
    const code = view.getByText("5415.1");
    if (href) expect(code.closest("a").getAttribute("href")).toBe(href);
    else expect(code.closest("a")).toBeNull();
    fireEvent.click(view.getByRole("button", { name: "Copy CUG 5415.1" }));
    await wait(() =>
      expect(navigator.clipboard.writeText).toHaveBeenCalledWith("5415.1"),
    );
  },
);

test("each CUG in a multiple-sample order has its own copy button and link", async () => {
  rows[0].cugCode = "5415.1, 5415.2";
  const view = openPanel("dashboard.in.progress.label");
  await wait(() => expect(view.getByText("5415.2")).toBeTruthy());
  expect(view.container.querySelectorAll("tbody tr").length).toBe(1);
  fireEvent.click(view.getByRole("button", { name: "Copy CUG 5415.2" }));
  await wait(() =>
    expect(navigator.clipboard.writeText).toHaveBeenCalledWith("5415.2"),
  );
  expect(view.getByText("5415.2").closest("a").getAttribute("href")).toBe(
    "/ModifyOrder?accessionNumber=5415.2",
  );
});

test("orders without CUG do not show a laboratory number or an empty copy button", async () => {
  rows[0].cugCode = "";
  const view = openPanel("dashboard.complete.orders.label");
  await wait(() =>
    expect(view.container.querySelector("tbody tr")).toBeTruthy(),
  );
  expect(view.queryByText("LNG0000000000078")).toBeNull();
  expect(view.queryByRole("button", { name: /Copy CUG/ })).toBeNull();
});

test("clipboard rejection shows a translated error", async () => {
  navigator.clipboard.writeText.mockRejectedValue(new Error("denied"));
  const view = openPanel("dashboard.in.progress.label");
  await act(async () =>
    fireEvent.click(view.getByRole("button", { name: "Copy CUG 5415.1" })),
  );
  expect(notifications.addNotification).toHaveBeenCalledWith(
    expect.objectContaining({
      message: messages["instructions.copy.cug.error"],
    }),
  );
});

test("copies the selected CUG when the Clipboard API is unavailable", async () => {
  Object.defineProperty(navigator, "clipboard", {
    configurable: true,
    value: undefined,
  });
  const previousCommand = document.execCommand;
  const command = jest.fn(() => {
    expect(document.activeElement.value).toBe("5415.1");
    return true;
  });
  document.execCommand = command;
  try {
    const view = openPanel("dashboard.in.progress.label");
    await act(async () =>
      fireEvent.click(view.getByRole("button", { name: "Copy CUG 5415.1" })),
    );
    expect(command).toHaveBeenCalledWith("copy");
    expect(document.querySelector("textarea")).toBeNull();
  } finally {
    document.execCommand = previousCommand;
  }
});

test("a pending repeat retains its CUG, result-entry link and copy action", async () => {
  rows[0].repeatRequested = true;
  const view = openPanel("dashboard.awaiting.results.label");
  await wait(() =>
    expect(view.getByText(messages["analysis.repeat.pending"])).toBeTruthy(),
  );
  const code = view.getByText("5415.1");
  expect(code.closest("a").getAttribute("href")).toBe(
    "/result?type=order&doRange=false&accessionNumber=5415.1",
  );
  expect(view.queryByText("LNG0000000000078")).toBeNull();
  fireEvent.click(view.getByRole("button", { name: "Copy CUG 5415.1" }));
  await wait(() =>
    expect(navigator.clipboard.writeText).toHaveBeenCalledWith("5415.1"),
  );
});

test.each(panels.filter(([, href]) => href))(
  "%s opens its CUG destination inside React without replacing the document",
  async (title, href) => {
    const view = openPanel(title);
    await wait(() => expect(view.getByText("5415.1")).toBeTruthy());
    const link = view.getByText("5415.1").closest("a");
    expect(fireEvent.click(link)).toBe(false);
    expect(view.history.location.pathname + view.history.location.search).toBe(
      href,
    );
    expect(navigator.clipboard.writeText).not.toHaveBeenCalled();
  },
);

test.each([
  { ctrlKey: true },
  { metaKey: true },
  { shiftKey: true },
  { button: 1 },
])("CUG links preserve modified clicks %j", async (options) => {
  const view = openPanel("dashboard.in.progress.label");
  await wait(() => expect(view.getByText("5415.1")).toBeTruthy());
  expect(fireEvent.click(view.getByText("5415.1").closest("a"), options)).toBe(
    true,
  );
  expect(view.history.location.pathname).toBe("/");
});

test("each sample code retains its own destination and copying does not navigate", async () => {
  rows[0].cugCode = "5415.1, 5415.2";
  const view = openPanel("dashboard.awaiting.results.label");
  await wait(() => expect(view.getByText("5415.2")).toBeTruthy());
  fireEvent.click(view.getByRole("button", { name: "Copy CUG 5415.2" }));
  await wait(() =>
    expect(navigator.clipboard.writeText).toHaveBeenCalledWith("5415.2"),
  );
  expect(view.history.location.pathname).toBe("/");
  expect(fireEvent.click(view.getByText("5415.2").closest("a"))).toBe(false);
  expect(view.history.location.pathname + view.history.location.search).toBe(
    "/result?type=order&doRange=false&accessionNumber=5415.2",
  );
});
