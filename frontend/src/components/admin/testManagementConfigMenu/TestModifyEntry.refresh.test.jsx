import React from "react";
import { render, fireEvent, act } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import { MemoryRouter } from "react-router-dom";
import TestModifyEntry from "./TestModifyEntry";
import { NotificationContext } from "../../layout/Layout";
import {
  getFromOpenElisServer,
  postToOpenElisServerJsonResponse,
} from "../../utils/Utils";
import messages from "../../../languages/en.json";
jest.mock("../../layout/Layout", () => ({
  NotificationContext: require("react").createContext({}),
}));
jest.mock("../../utils/Utils", () => ({
  getFromOpenElisServer: jest.fn(),
  postToOpenElisServerJsonResponse: jest.fn(),
}));
jest.mock("../../common/CustomNotification", () => ({
  AlertDialog: () => null,
  NotificationKinds: { success: "success", error: "error" },
}));
jest.mock("./TestModifyFilters", () => ({ onFilterChange, onClearFilters }) => (
  <>
    <button onClick={() => onFilterChange("1", "")}>Choose filter</button>
    <button onClick={onClearFilters}>Clear filter</button>
  </>
));
jest.mock("./SearchTestNames", () => ({ testNames, onFilter }) => {
  require("react").useEffect(() => onFilter(testNames), [testNames, onFilter]);
  return null;
});
jest.mock("./customComponents/TestFormData", () => ({
  mapTestCatBeanToFormData: (test) => ({ name: test.localization.english }),
}));
jest.mock("./customComponents/TestStepForm", () => ({
  TestStepForm: ({ initialData, postCall }) => {
    const [name, setName] = require("react").useState(initialData.name);
    return (
      <>
        <input
          aria-label="Custom test name"
          value={name}
          onChange={(e) => setName(e.target.value)}
        />
        <button onClick={() => postCall({ name })}>Save test</button>
      </>
    );
  },
}));
let savedName;
beforeEach(() => {
  savedName = "Custom";
  getFromOpenElisServer.mockClear();
  getFromOpenElisServer.mockImplementation((url, cb) =>
    cb({
      sampleTypeList: [],
      labUnitList: [],
      testCatBeanList: url.includes("sampleType=1")
        ? [{ id: "11", localization: { english: savedName } }]
        : [],
    }),
  );
});
const show = () =>
  render(
    <IntlProvider locale="en" messages={messages}>
      <MemoryRouter>
        <NotificationContext.Provider
          value={{
            setNotificationVisible: jest.fn(),
            addNotification: jest.fn(),
          }}
        >
          <TestModifyEntry />
        </NotificationContext.Provider>
      </MemoryRouter>
    </IntlProvider>,
  );
it("keeps custom edits after an HTTP failure", () => {
  let done;
  postToOpenElisServerJsonResponse.mockImplementation((_url, _body, cb) => {
    done = cb;
  });
  const p = show();
  fireEvent.click(p.getByText("Choose filter"));
  fireEvent.click(p.getByText("Custom"));
  fireEvent.change(p.getByLabelText("Custom test name"), {
    target: { value: "Edited" },
  });
  fireEvent.click(p.getByText("Save test"));
  act(() => done({ status: 409, error: "Conflict" }));
  expect(p.getByLabelText("Custom test name").value).toBe("Edited");
});
it("rereads the filtered list after a successful edit without loading the whole document", () => {
  postToOpenElisServerJsonResponse.mockImplementation((_url, _body, cb) => {
    savedName = "Updated";
    cb({ success: true });
  });
  const p = show();
  fireEvent.click(p.getByText("Choose filter"));
  fireEvent.click(p.getByText("Custom"));
  fireEvent.click(p.getByText("Save test"));
  expect(p.getByText("Updated")).toBeTruthy();
  expect(
    getFromOpenElisServer.mock.calls.filter(([url]) =>
      url.includes("sampleType=1"),
    ).length,
  ).toBe(2);
});

it("does not restore a filtered response after clearing the filters", () => {
  let pending;
  getFromOpenElisServer.mockImplementation((url, callback) => {
    if (url.includes("sampleType=1")) pending = callback;
    else callback({ sampleTypeList: [], labUnitList: [], testCatBeanList: [] });
  });
  const p = show();
  fireEvent.click(p.getByText("Choose filter"));
  fireEvent.click(p.getByText("Clear filter"));
  act(() =>
    pending({
      testCatBeanList: [{ id: "11", localization: { english: "Stale" } }],
    }),
  );
  expect(p.queryByText("Stale")).toBeNull();
});
