import React, { useEffect } from "react";
import { act, cleanup, render, wait } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import { Router, useLocation } from "react-router-dom";
import { createMemoryHistory } from "history";
import SecureRoute from "./SecureRoute";
import UserSessionDetailsContext from "../../UserSessionDetailsContext";
import { ConfigurationContext } from "../layout/Layout";
import messages from "../../languages/en.json";

jest.mock("../layout/Layout", () => ({
  ConfigurationContext: require("react").createContext({}),
}));
jest.mock("../utils/Utils", () => ({
  Roles: { GLOBAL_ADMIN: "global-admin" },
}));
jest.mock("./accessDenied", () => ({ emitAccessDeniedEvent: jest.fn() }));
jest.mock("./AccessDeniedPanel", () => () => <span>Denied</span>);
jest.mock("react-idle-timer", () => ({
  useIdleTimer: () => ({ activate: jest.fn() }),
}));
jest.mock("@carbon/react/", () => ({
  Loading: () => <span>Checking</span>,
  Modal: () => null,
}));

const deferred = () => {
  let resolve;
  const promise = new Promise((r) => {
    resolve = r;
  });
  return { promise, resolve };
};
const allowed = {
  ok: true,
  status: 200,
  json: async () => ({ allowed: true }),
};
const denied = { ok: false, status: 403 };
const mounted = jest.fn();
const Protected = () => {
  const location = useLocation();
  useEffect(() => {
    mounted(location.pathname + location.search);
  }, [location]);
  return (
    <span>
      Protected {location.pathname}
      {location.search}
    </span>
  );
};
let originalFetch;
beforeEach(() => {
  originalFetch = global.fetch;
  global.fetch = jest.fn();
  mounted.mockClear();
});
afterEach(() => {
  cleanup();
  global.fetch = originalFetch;
});
const show = (role) => {
  const history = createMemoryHistory({ initialEntries: ["/A"] });
  const session = {
    authenticated: true,
    loginMethod: "SAML",
    roles: ["reader"],
  };
  const view = render(
    <IntlProvider locale="en" messages={messages}>
      <Router history={history}>
        <UserSessionDetailsContext.Provider
          value={{
            userSessionDetails: session,
            isCheckingLogin: () => false,
            errorLoadingSessionDetails: false,
            logout: jest.fn(),
          }}
        >
          <ConfigurationContext.Provider
            value={{ configurationProperties: {} }}
          >
            <SecureRoute path="/" role={role} component={Protected} />
          </ConfigurationContext.Provider>
        </UserSessionDetailsContext.Provider>
      </Router>
    </IntlProvider>,
  );
  return { ...view, history };
};
it("does not mount a new destination while its authorization is pending, then keeps a denial denied", async () => {
  const next = deferred();
  global.fetch.mockResolvedValueOnce(allowed).mockReturnValueOnce(next.promise);
  const view = show();
  await wait(() => expect(view.getByText("Protected /A")).toBeTruthy());
  act(() => view.history.push("/B"));
  expect(view.queryByText("Protected /B")).toBeNull();
  expect(mounted).not.toHaveBeenCalledWith("/B");
  await act(async () => {
    next.resolve(denied);
  });
  expect(view.getByText("Denied")).toBeTruthy();
  expect(mounted).not.toHaveBeenCalledWith("/B");
});
it("rechecks query changes and ignores an earlier destination's late grant", async () => {
  const b = deferred(),
    c = deferred();
  global.fetch
    .mockResolvedValueOnce(allowed)
    .mockReturnValueOnce(b.promise)
    .mockReturnValueOnce(c.promise);
  const view = show();
  await wait(() => expect(view.getByText("Protected /A")).toBeTruthy());
  act(() => view.history.push("/A?mode=restricted"));
  expect(mounted).not.toHaveBeenCalledWith("/A?mode=restricted");
  act(() => view.history.push("/C"));
  await act(async () => {
    b.resolve(allowed);
  });
  expect(view.queryByText("Protected /C")).toBeNull();
  await act(async () => {
    c.resolve(denied);
  });
  expect(view.getByText("Denied")).toBeTruthy();
});
it("does not reuse a grant when returning to a route while another check is pending", async () => {
  const b = deferred(),
    back = deferred();
  global.fetch
    .mockResolvedValueOnce(allowed)
    .mockReturnValueOnce(b.promise)
    .mockReturnValueOnce(back.promise);
  const view = show();
  await wait(() => expect(view.getByText("Protected /A")).toBeTruthy());
  mounted.mockClear();
  act(() => view.history.push("/B"));
  act(() => view.history.goBack());
  expect(view.queryByText("Protected /A")).toBeNull();
  expect(mounted).not.toHaveBeenCalled();
  await act(async () => {
    back.resolve(allowed);
  });
  expect(view.getByText("Protected /A")).toBeTruthy();
});
it("keeps the local role restriction before requesting access", async () => {
  const view = show("administrator");
  await wait(() => expect(view.getByText("Denied")).toBeTruthy());
  expect(global.fetch).not.toHaveBeenCalled();
  expect(mounted).not.toHaveBeenCalled();
});
