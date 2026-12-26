import React from "react";
import { render, act } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import { Router } from "react-router-dom";
import { createMemoryHistory } from "history";
import Layout from "./Layout";
import Login from "../Login";
import UserSessionDetailsContext from "../../UserSessionDetailsContext";
import { getBranding } from "../utils/BrandingUtils";
import messages from "../../languages/es.json";

jest.mock(
  "./Header",
  () =>
    function HeaderMock() {
      return <header>Header</header>;
    },
);
jest.mock("./useSideNavPreference", () => ({
  useSideNavPreference: () => ({
    mode: "lock",
    isExpanded: true,
    toggle: jest.fn(),
    setMode: jest.fn(),
    SIDENAV_MODES: { LOCK: "lock", SHOW: "show", CLOSE: "close" },
  }),
}));
jest.mock("../utils/Utils", () => ({
  getFromOpenElisServer: (url, cb) =>
    cb({
      useFormLogin: "true",
      useSaml: "true",
      useSamlLoginPage: "true",
      useOauth: "false",
    }),
}));
jest.mock("../utils/BrandingUtils", () => ({
  getBranding: jest.fn(),
  getLoginLogoSrc: (value) =>
    value?.showLoginLogo === false ? null : "/test-logo.png",
}));

let originalFetch;
beforeEach(() => {
  originalFetch = global.fetch;
  global.fetch = jest.fn();
  getBranding.mockImplementation((cb) =>
    cb({ showLoginLogo: true, showLoginNotice: false }),
  );
});
afterEach(() => {
  global.fetch = originalFetch;
});
const show = (route = "/login", loggedIn = false, children = <Login />) => {
  const history = createMemoryHistory({ initialEntries: [route] });
  const session = {
    userSessionDetails: { authenticated: loggedIn },
    refresh: jest.fn(),
  };
  const content = (
    <IntlProvider locale="es" messages={messages}>
      <Router history={history}>
        <UserSessionDetailsContext.Provider value={session}>
          <Layout>{children}</Layout>
        </UserSessionDetailsContext.Provider>
      </Router>
    </IntlProvider>
  );
  return { ...render(content), history };
};

test("login ignores a retained locked-menu offset without changing the saved mode", () => {
  const view = show();
  const content = view.getByTestId("content-wrapper");
  expect(content.classList.contains("oe-login-layout")).toBe(true);
  expect(content.classList.contains("content-nav-locked")).toBe(false);
  expect(view.getByLabelText(messages["login.msg.username"])).toBeTruthy();
  expect(view.getByLabelText(messages["login.msg.password"])).toBeTruthy();
  expect(
    view.getByRole("button", { name: messages["label.button.login"] }),
  ).toBeTruthy();
  expect(
    view.getByRole("button", { name: messages["label.button.changepassword"] }),
  ).toBeTruthy();
  expect(
    view.getByRole("button", { name: messages["label.button.login.sso"] }),
  ).toBeTruthy();
  expect(global.fetch).not.toHaveBeenCalled();
});

test("logo and notice remain optional and are rendered only once", () => {
  const view = show();
  expect(view.getAllByAltText("fullsize logo")).toHaveLength(1);
  view.unmount();
  getBranding.mockImplementation((cb) =>
    cb({ showLoginLogo: false, showLoginNotice: false }),
  );
  const hidden = show();
  expect(hidden.queryByAltText("fullsize logo")).toBeNull();
  expect(hidden.container.querySelector(".oe-login-brand")).toBeNull();
  expect(
    hidden.getByRole("button", { name: messages["label.button.login"] }),
  ).toBeTruthy();
});

test("leaving login restores the internal layout's original locked mode", () => {
  const view = show("/login", false, <span>Page</span>);
  act(() => view.history.push("/"));
  expect(
    view.getByTestId("content-wrapper").classList.contains("oe-login-layout"),
  ).toBe(false);
  expect(
    view
      .getByTestId("content-wrapper")
      .classList.contains("content-nav-locked"),
  ).toBe(true);
  expect(view.container.querySelector(".oe-login-shell")).toBeNull();
});

test.each([
  "/",
  "/SampleManagement",
  "/SamplePatientEntry",
  "/PatientManagement",
  "/Storage",
  "/result",
  "/validation",
  "/ChangePasswordLogin",
])("%s keeps its current layout classes", (route) => {
  const view = show(route, false, <span>Page</span>);
  expect(
    view
      .getByTestId("content-wrapper")
      .classList.contains("content-nav-locked"),
  ).toBe(true);
  expect(
    view.getByTestId("content-wrapper").classList.contains("oe-login-layout"),
  ).toBe(false);
});
