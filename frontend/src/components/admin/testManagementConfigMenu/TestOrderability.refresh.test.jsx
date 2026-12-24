import React from "react";
import { render, fireEvent, wait } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import { MemoryRouter } from "react-router-dom";
import TestOrderability from "./TestOrderability";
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
const saved = {
  orderableTestList: [
    {
      sampleType: { id: "1", value: "Serum" },
      activeTests: [{ id: "11", value: "Alpha" }],
      inactiveTests: [],
    },
  ],
};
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
          <TestOrderability />
        </NotificationContext.Provider>
      </MemoryRouter>
    </IntlProvider>,
  );
beforeEach(() => {
  getFromOpenElisServer.mockClear();
  getFromOpenElisServer.mockImplementation((_url, cb) =>
    cb(JSON.parse(JSON.stringify(saved))),
  );
});
it("cancel restores persisted choices without navigating to the current URL", async () => {
  const p = show();
  const box = p.getByLabelText("Alpha");
  expect(box.checked).toBe(true);
  fireEvent.click(box);
  expect(box.checked).toBe(false);
  fireEvent.click(p.getAllByText(messages["label.button.cancel"])[0]);
  await wait(() => expect(p.getByLabelText("Alpha").checked).toBe(true));
  expect(getFromOpenElisServer.mock.calls.length).toBeGreaterThan(1);
});
