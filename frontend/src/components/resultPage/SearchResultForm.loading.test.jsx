import React from "react";
import { render, fireEvent, act } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import { SearchResultForm } from "./SearchResultForm";
import { NotificationContext } from "../layout/Layout";
import { getFromOpenElisServer } from "../utils/Utils";
import messages from "../../languages/en.json";

jest.mock("../layout/Layout", () => ({
  ConfigurationContext: require("react").createContext({
    configurationProperties: {},
  }),
  NotificationContext: require("react").createContext({}),
}));
jest.mock("../utils/Utils", () => ({
  getFromOpenElisServer: jest.fn(),
  Roles: { RESULTS: "Results" },
}));

const searches = () =>
  getFromOpenElisServer.mock.calls.filter(([url]) =>
    url.startsWith("/rest/LogbookResults?"),
  );
const show = async () => {
  const setResults = jest.fn();
  let view;
  await act(async () => {
    view = render(
      <IntlProvider locale="en" messages={messages}>
        <NotificationContext.Provider
          value={{
            addNotification: jest.fn(),
            setNotificationVisible: jest.fn(),
          }}
        >
          <SearchResultForm setResults={setResults} setParam={jest.fn()} />
        </NotificationContext.Provider>
      </IntlProvider>,
    );
  });
  return { ...view, setResults };
};
beforeEach(() => {
  jest.clearAllMocks();
  getFromOpenElisServer.mockImplementation((url, callback) => {
    if (!url.startsWith("/rest/LogbookResults?")) callback([]);
  });
});
afterEach(() => window.history.replaceState({}, "", "/"));

test.each([
  [
    "/AccessionResults?accessionNumber=TEST-1",
    { labNumber: "TEST-1", type: "order" },
  ],
  [
    "/RangeResults?accessionNumber=TEST-1&upperAccessionNumber=TEST-9",
    {
      labNumber: "TEST-1",
      upperRangeAccessionNumber: "TEST-9",
      type: "range",
      doRange: "true",
    },
  ],
  ["/AccessionResults", { labNumber: "", type: "order" }],
  ["/LogbookResults?testSectionId=7", { testSectionId: "7", type: "unit" }],
  [
    "/result?type=date&accessionNumber=TEST-1&testSectionId=7&selectedTest=9",
    { labNumber: "", testSectionId: "", selectedTest: "9", type: "date" },
  ],
  [
    "/result?type=date&selectedTest=9&selectedAnalysisStatus=3",
    { selectedTest: "9", selectedAnalysisStatus: "3", type: "date" },
  ],
])(
  "%s issues one initial results search with its existing filters",
  async (path, expected) => {
    window.history.replaceState({}, "", path);
    await show();
    expect(searches()).toHaveLength(1);
    const params = new URL(searches()[0][0], "https://example.test")
      .searchParams;
    Object.entries(expected).forEach(([key, value]) =>
      expect(params.get(key)).toBe(value),
    );
  },
);

test("a newer search wins even if an aborted response arrives last", async () => {
  window.history.replaceState(
    {},
    "",
    "/AccessionResults?accessionNumber=TEST-1",
  );
  const view = await show();
  const first = searches().at(-1);
  await act(async () => {
    fireEvent.change(view.container.querySelector("#accessionNumber"), {
      target: { value: "TEST-2" },
    });
  });
  await act(async () => {
    fireEvent.submit(view.container.querySelector("form"));
  });
  const second = searches().at(-1);
  expect(second[0]).toContain("labNumber=TEST-2");
  expect(first[2].aborted).toBe(true);
  const latest = { testResult: [], paging: { totalPages: 1, currentPage: 1 } };
  act(() => second[1](latest));
  act(() => first[1]({ testResult: [{ analysisId: "obsolete" }] }));
  expect(view.setResults).toHaveBeenLastCalledWith(latest);
  act(() => {
    view.unmount();
  });
  expect(second[2].aborted).toBe(true);
});
