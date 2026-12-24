import React from "react";
import { render, fireEvent, wait } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { IntlProvider } from "react-intl";
import PanelCreate from "./PanelCreate";
import SampleTypeCreate from "./SampleTypeCreate";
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
const setup = (Component) => {
  getFromOpenElisServer.mockClear();
  getFromOpenElisServer.mockImplementation((_url, cb) =>
    cb({
      existingSampleTypeList: [{ id: "1", value: "Specimen" }],
      inactiveSampleTypeList: [],
      existingPanelList: [],
      inactivePanelList: [],
    }),
  );
  return render(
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
};
const fill = async (p) => {
  fireEvent.change(p.container.querySelector("#eng"), {
    target: { value: "Synthetic English" },
  });
  fireEvent.change(p.container.querySelector("#fr"), {
    target: { value: "Synthetic French" },
  });
  const loinc = p.container.querySelector("#loincPost");
  if (loinc) fireEvent.change(loinc, { target: { value: "1234-5" } });
  const select = p.container.querySelector("select");
  if (select) fireEvent.change(select, { target: { value: "1" } });
  fireEvent.submit(p.container.querySelector("form"));
  await wait(() =>
    expect(p.container.querySelector("#eng").disabled).toBe(true),
  );
};
it.each([
  ["panel", PanelCreate],
  ["sample type", SampleTypeCreate],
])(
  "refreshes %s catalogues and clears the saved form",
  async (_label, Component) => {
    postToOpenElisServerJsonResponse.mockImplementation((_url, _body, cb) =>
      cb({ success: true }),
    );
    const p = setup(Component);
    await fill(p);
    fireEvent.submit(p.container.querySelector("form"));
    await wait(() => expect(p.container.querySelector("#eng").value).toBe(""));
    expect(getFromOpenElisServer.mock.calls.length).toBe(2);
  },
);
it.each([
  ["panel", PanelCreate],
  ["sample type", SampleTypeCreate],
])("keeps %s input when saving fails", async (_label, Component) => {
  postToOpenElisServerJsonResponse.mockImplementation((_url, _body, cb) =>
    cb(undefined),
  );
  const p = setup(Component);
  await fill(p);
  fireEvent.submit(p.container.querySelector("form"));
  await wait(() =>
    expect(p.container.querySelector("#eng").value).toBe("Synthetic English"),
  );
  expect(getFromOpenElisServer.mock.calls.length).toBe(1);
});
