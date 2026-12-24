import React, { useState } from "react";
import { render, fireEvent, act } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import TestAdd from "./TestAdd";
import { NotificationContext } from "../../layout/Layout";
import { postToOpenElisServerJsonResponse } from "../../utils/Utils";
import messages from "../../../languages/en.json";
jest.mock("../../layout/Layout", () => ({
  NotificationContext: require("react").createContext({}),
}));
jest.mock("../../utils/Utils", () => ({
  postToOpenElisServerJsonResponse: jest.fn(),
}));
jest.mock("../../common/PageBreadCrumb", () => () => null);
jest.mock("../../common/CustomNotification", () => ({
  AlertDialog: () => null,
  NotificationKinds: { success: "success", error: "error" },
}));
jest.mock("./customComponents/TestStepForm", () => ({
  TestStepForm: ({ postCall }) => {
    const [name, setName] = require("react").useState("");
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
const show = () =>
  render(
    <IntlProvider locale="en" messages={messages}>
      <NotificationContext.Provider
        value={{
          setNotificationVisible: jest.fn(),
          addNotification: jest.fn(),
        }}
      >
        <TestAdd />
      </NotificationContext.Provider>
    </IntlProvider>,
  );
it("keeps custom form input after a rejected save", () => {
  let done;
  postToOpenElisServerJsonResponse.mockImplementation((_url, _body, cb) => {
    done = cb;
  });
  const page = show();
  fireEvent.change(page.getByLabelText("Custom test name"), {
    target: { value: "Personalized" },
  });
  fireEvent.click(page.getByText("Save test"));
  act(() => done(undefined));
  expect(page.getByLabelText("Custom test name").value).toBe("Personalized");
});
it("clears the saved form without restarting the application", () => {
  postToOpenElisServerJsonResponse.mockImplementation((_url, _body, cb) =>
    cb({ success: true }),
  );
  const page = show();
  fireEvent.change(page.getByLabelText("Custom test name"), {
    target: { value: "Personalized" },
  });
  fireEvent.click(page.getByText("Save test"));
  expect(page.getByLabelText("Custom test name").value).toBe("");
});
