import React from "react";
import { render, fireEvent } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { IntlProvider } from "react-intl";
import UomCreate from "./UomCreate";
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
          <UomCreate />
        </NotificationContext.Provider>
      </MemoryRouter>
    </IntlProvider>,
  );
it("rereads units and clears only the saved input", () => {
  getFromOpenElisServer.mockImplementation((_url, cb) =>
    cb({ existingUomList: [], inactiveUomList: [] }),
  );
  postToOpenElisServerJsonResponse.mockImplementation((_url, _body, cb) => {
    getFromOpenElisServer.mockImplementation((_url, read) =>
      read({
        existingUomList: [{ id: "1", value: "copies" }],
        inactiveUomList: [],
      }),
    );
    cb({ success: true });
  });
  const p = show();
  fireEvent.change(p.getByLabelText(messages["uom.new"]), {
    target: { value: "copies" },
  });
  fireEvent.click(p.getByText(messages["next.action.button"]));
  fireEvent.click(p.getByText(messages["column.name.accept"]));
  expect(p.getByLabelText(messages["uom.new"]).value).toBe("");
  expect(p.getByText("copies")).toBeTruthy();
});
