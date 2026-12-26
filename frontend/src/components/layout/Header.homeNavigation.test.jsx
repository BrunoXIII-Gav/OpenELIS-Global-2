import { emitAccessDeniedEvent } from "../security/accessDenied";
import React from "react";
import { act, cleanup, fireEvent, render, wait } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import { Router, Route, Switch } from "react-router-dom";
import { createMemoryHistory } from "history";
import OEHeader from "./Header";
import Home from "../Home";
import SecureRoute from "../security/SecureRoute";
import UserSessionDetailsContext from "../../UserSessionDetailsContext";
import { ConfigurationContext, NotificationContext } from "./Layout";
import { getFromOpenElisServer } from "../utils/Utils";
import messages from "../../languages/en.json";

jest.mock("./Layout", () => ({
  ConfigurationContext: require("react").createContext({}),
  NotificationContext: require("react").createContext({}),
}));
jest.mock("../utils/Utils", () => ({
  ...jest.requireActual("../utils/Utils"),
  getFromOpenElisServer: jest.fn(),
}));
jest.mock("../notifications/SlideOverNotifications", () => () => null);
jest.mock("react-idle-timer", () => ({
  useIdleTimer: () => ({ activate: jest.fn() }),
}));
jest.mock("../security/accessDenied", () => ({
  emitAccessDeniedEvent: jest.fn(),
}));

const modes = { CLOSE: "close", SHOW: "show", LOCK: "lock" };
const allowed = {
  ok: true,
  status: 200,
  json: async () => ({ allowed: true }),
};
let originalFetch;
let originalScroll;
let metricReads;
beforeEach(() => {
  originalFetch = global.fetch;
  originalScroll = window.scrollTo;
  global.fetch = jest.fn().mockResolvedValue(allowed);
  window.scrollTo = jest.fn();
  metricReads = 0;
  jest.clearAllMocks();
  getFromOpenElisServer.mockImplementation((url, callback) => {
    if (url.includes("/home-dashboard/metrics?"))
      callback({ ordersInProgress: ++metricReads * 11 });
    else if (url.endsWith("/summary")) callback({ allowed: false, total: 0 });
    else if (url === "/rest/site-branding") callback({ showHeaderLogo: false });
    else if (
      url.includes("visibility-config") ||
      url.includes("waiting-time-config")
    )
      callback({});
    else callback([]);
  });
});
afterEach(() => {
  cleanup();
  global.fetch = originalFetch;
  window.scrollTo = originalScroll;
});
const show = () => {
  const history = createMemoryHistory({
    initialEntries: ["/SampleManagement"],
  });
  const view = render(
    <IntlProvider locale="en" messages={messages}>
      <Router history={history}>
        <UserSessionDetailsContext.Provider
          value={{
            userSessionDetails: {
              authenticated: true,
              loginMethod: "SAML",
              roles: [],
            },
            isCheckingLogin: () => false,
            errorLoadingSessionDetails: false,
            logout: jest.fn(),
          }}
        >
          <ConfigurationContext.Provider
            value={{
              configurationProperties: {
                BANNER_TEXT: "Laboratory",
                releaseNumber: "3.2.1.3",
              },
            }}
          >
            <NotificationContext.Provider
              value={{
                addNotification: jest.fn(),
                setNotificationVisible: jest.fn(),
                notificationVisible: false,
              }}
            >
              <OEHeader
                mode="close"
                isExpanded={false}
                toggleSideNav={jest.fn()}
                setMode={jest.fn()}
                SIDENAV_MODES={modes}
                onChangeLanguage={jest.fn()}
              />
              <Switch>
                <SecureRoute path="/" exact component={Home} role="" />
                <SecureRoute
                  path="/ModifyOrder"
                  exact
                  component={() => <span>Order destination</span>}
                  role=""
                />
                <Route path="/SampleManagement">
                  <span>Samples</span>
                </Route>
              </Switch>
            </NotificationContext.Provider>
          </ConfigurationContext.Provider>
        </UserSessionDetailsContext.Provider>
      </Router>
    </IntlProvider>,
  );
  return {
    ...view,
    history,
    link: view.container.querySelector("#mainHeader a[href='/']"),
  };
};

test("header returns home inside React and rereads the dashboard even when already home", async () => {
  const view = show();
  expect(view.link.textContent).toContain("Laboratory");
  expect(view.link.textContent).toContain("3.2.1.3");
  expect(fireEvent.click(view.link)).toBe(false);
  expect(view.history.location.pathname).toBe("/");
  await wait(() => expect(view.getByText("11")).toBeTruthy());
  const firstLocation = view.history.location.key;
  expect(fireEvent.click(view.link)).toBe(false);
  expect(view.history.location.key).not.toBe(firstLocation);
  await wait(() => expect(view.getByText("22")).toBeTruthy());
  expect(metricReads).toBe(2);
  expect(
    getFromOpenElisServer.mock.calls.filter(([url]) => url === "/rest/menu"),
  ).toHaveLength(1);
  expect(global.fetch).toHaveBeenCalledTimes(2);
});

test("the dashboard still waits for its route authorization before loading data", async () => {
  let resolveAccess;
  global.fetch.mockImplementation(
    () =>
      new Promise((resolve) => {
        resolveAccess = resolve;
      }),
  );
  const view = show();
  fireEvent.click(view.link);
  expect(view.history.location.pathname).toBe("/");
  expect(metricReads).toBe(0);
  await act(async () => {
    resolveAccess(allowed);
  });
  await wait(() => expect(view.getByText("11")).toBeTruthy());
});

test.each([
  { ctrlKey: true },
  { metaKey: true },
  { shiftKey: true },
  { button: 1 },
])("header preserves browser behavior for modified clicks %j", (options) => {
  const view = show();
  expect(fireEvent.click(view.link, options)).toBe(true);
  expect(view.history.location.pathname).toBe("/SampleManagement");
  expect(metricReads).toBe(0);
});

test.each([true, false])(
  "a dashboard code waits for its destination's access check (allowed=%s)",
  async (granted) => {
    const normal = getFromOpenElisServer.getMockImplementation();
    getFromOpenElisServer.mockImplementation((url, callback) => {
      if (url.startsWith("/rest/home-dashboard/ORDERS_IN_PROGRESS"))
        callback({
          displayItems: [
            {
              id: "test-order",
              labNumber: "LNG0000000009001",
              testSection: "1",
            },
          ],
        });
      else if (url.startsWith("/rest/user-test-sections/"))
        callback([{ id: "1", value: "Unit" }]);
      else normal(url, callback);
    });
    const view = show();
    fireEvent.click(view.link);
    await wait(() => expect(view.getByText("11")).toBeTruthy());
    fireEvent.click(view.getByText(messages["dashboard.in.progress.label"]));
    await wait(() => expect(view.getByText("LNG0000000009001")).toBeTruthy());
    let resolveAccess;
    global.fetch.mockImplementation(
      () =>
        new Promise((resolve) => {
          resolveAccess = resolve;
        }),
    );
    expect(
      fireEvent.click(view.getByText("LNG0000000009001").closest("a")),
    ).toBe(false);
    expect(view.history.location.pathname + view.history.location.search).toBe(
      "/ModifyOrder?accessionNumber=LNG0000000009001",
    );
    expect(view.queryByText("Order destination")).toBeNull();
    expect(global.fetch.mock.calls.at(-1)[0]).toContain(
      "/rest/module-access?url=" +
        encodeURIComponent("/ModifyOrder?accessionNumber=LNG0000000009001"),
    );
    await act(async () => {
      resolveAccess({
        ok: true,
        status: 200,
        json: async () => ({ allowed: granted }),
      });
    });
    if (granted) expect(view.getByText("Order destination")).toBeTruthy();
    else {
      expect(view.queryByText("Order destination")).toBeNull();
      expect(emitAccessDeniedEvent).toHaveBeenCalled();
    }
  },
);
