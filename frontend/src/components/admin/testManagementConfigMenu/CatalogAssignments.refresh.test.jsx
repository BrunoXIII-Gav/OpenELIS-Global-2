import React from "react";
import { render, fireEvent, act } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { IntlProvider } from "react-intl";
import TestActivation from "./TestActivation";
import PanelOrder from "./PanelOrder";
import PanelTestAssign from "./PanelTestAssign";
import SampleTypeTestAssign from "./SampleTypeTestAssign";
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
const show = (Component) =>
  render(
    <IntlProvider locale="en" messages={messages}>
      <MemoryRouter>
        <NotificationContext.Provider
          value={{
            setNotificationVisible: jest.fn(),
            addNotification: jest.fn(),
          }}
        >
          <Component />
        </NotificationContext.Provider>
      </MemoryRouter>
    </IntlProvider>,
  );
beforeEach(() => {
  getFromOpenElisServer.mockClear();
  postToOpenElisServerJsonResponse.mockClear();
});
it("cancel rereads activation state without restarting the app", () => {
  getFromOpenElisServer.mockImplementation((_url, cb) =>
    cb({ activeTestList: [], inactiveTestList: [] }),
  );
  const p = show(TestActivation);
  fireEvent.click(p.getAllByText(messages["label.button.cancel"])[0]);
  expect(getFromOpenElisServer.mock.calls.length).toBe(2);
  expect(postToOpenElisServerJsonResponse).not.toHaveBeenCalled();
});
it("discarding reordered panels restores their persisted order", () => {
  getFromOpenElisServer.mockImplementation((_url, cb) =>
    cb({
      panelList: [
        { id: "1", value: "First", sortOrder: 0 },
        { id: "2", value: "Second", sortOrder: 1 },
      ],
    }),
  );
  const p = show(PanelOrder);
  let rows = p.container.querySelectorAll('[draggable="true"]');
  const dataTransfer = { setData: jest.fn(), getData: () => "0" };
  const start = new Event("dragstart", { bubbles: true });
  Object.defineProperty(start, "dataTransfer", { value: dataTransfer });
  fireEvent(rows[0], start);
  const drop = new Event("drop", { bubbles: true });
  Object.defineProperty(drop, "dataTransfer", { value: dataTransfer });
  fireEvent(rows[1], drop);
  rows = p.container.querySelectorAll('[draggable="true"]');
  expect(rows[0].textContent).toContain("Second");
  fireEvent.click(p.getByText(messages["label.button.previous"]));
  expect(p.container.querySelector('[draggable="true"]').textContent).toContain(
    "First",
  );
  expect(getFromOpenElisServer.mock.calls.length).toBe(2);
});
it("saving panel assignments rereads the list and resets its selection", () => {
  getFromOpenElisServer.mockImplementation((url, cb) =>
    cb(
      url.includes("panelId=")
        ? {
            selectedPanel: {
              tests: [],
              availableTests: [],
              panelIdValuePair: { value: "Panel" },
              sampleTypeIdValuePair: { value: "Specimen" },
            },
          }
        : { panelList: [{ id: "1", value: "Synthetic panel" }] },
    ),
  );
  postToOpenElisServerJsonResponse.mockImplementation((_url, _body, cb) =>
    cb({ success: true }),
  );
  const p = show(PanelTestAssign);
  fireEvent.change(p.container.querySelector("#panelTestList"), {
    target: { value: "1" },
  });
  fireEvent.click(p.getByText(messages["label.button.save"]));
  expect(p.container.querySelector("#panelTestList").value).toBe("");
  expect(
    getFromOpenElisServer.mock.calls.filter(
      ([url]) => url === "/rest/PanelTestAssign",
    ).length,
  ).toBe(2);
});
it("discarding sample type assignment rereads its own list without submitting", () => {
  getFromOpenElisServer.mockImplementation((_url, cb) =>
    cb({
      sampleTypeTestList: {
        "id=1, value=Serum": [{ id: "11", value: "Alpha" }],
      },
      sampleTypeList: [{ id: "1", value: "Serum" }],
    }),
  );
  const p = show(SampleTypeTestAssign);
  fireEvent.click(p.getByText("Alpha"));
  fireEvent.click(p.getByText(messages["label.button.cancel"]));
  expect(getFromOpenElisServer.mock.calls.length).toBe(2);
  expect(postToOpenElisServerJsonResponse).not.toHaveBeenCalled();
});

it("ignores an earlier panel's response after selecting another panel", () => {
  let pending;
  getFromOpenElisServer.mockImplementation((url, callback) => {
    if (url.endsWith("panelId=1")) pending = callback;
    else if (url.endsWith("panelId=2"))
      callback({
        selectedPanel: {
          tests: [],
          availableTests: [],
          panelIdValuePair: { value: "Current" },
          sampleTypeIdValuePair: { value: "Specimen" },
        },
      });
    else
      callback({
        panelList: [
          { id: "1", value: "First panel" },
          { id: "2", value: "Second panel" },
        ],
      });
  });
  const p = show(PanelTestAssign);
  fireEvent.change(p.container.querySelector("#panelTestList"), {
    target: { value: "1" },
  });
  fireEvent.change(p.container.querySelector("#panelTestList"), {
    target: { value: "2" },
  });
  act(() =>
    pending({
      selectedPanel: {
        tests: [],
        availableTests: [],
        panelIdValuePair: { value: "Stale" },
        sampleTypeIdValuePair: { value: "Specimen" },
      },
    }),
  );
  expect(p.queryByText("Stale - Tests")).toBeNull();
  expect(p.getByText("Current - Tests")).toBeTruthy();
});
