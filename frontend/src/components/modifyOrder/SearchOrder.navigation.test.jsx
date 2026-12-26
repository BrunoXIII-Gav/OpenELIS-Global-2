import React from "react";
import { render, fireEvent, act } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import { Router } from "react-router-dom";
import { createMemoryHistory } from "history";
import SearchOrder from "./SearchOrder";
import PatientHistory from "../patient/PatientHistory";
import { getFromOpenElisServer } from "../utils/Utils";
import messages from "../../languages/en.json";
jest.mock("../layout/Layout", () => ({
  ConfigurationContext: require("react").createContext({
    configurationProperties: {},
  }),
}));
jest.mock("../utils/Utils", () => ({ getFromOpenElisServer: jest.fn() }));
jest.mock(
  "../patient/SearchPatientForm",
  () =>
    function SearchPatientMock(props) {
      return (
        <>
          <button onClick={() => props.getSelectedPatient({ patientPK: "17" })}>
            Patient A
          </button>
          <button onClick={() => props.getSelectedPatient({ patientPK: "18" })}>
            Patient B
          </button>
        </>
      );
    },
);
const show = (component) => {
  const history = createMemoryHistory({ initialEntries: ["/SampleEdit"] });
  return {
    ...render(
      <IntlProvider locale="en" messages={messages}>
        <Router history={history}>{component}</Router>
      </IntlProvider>,
    ),
    history,
  };
};
beforeEach(() => getFromOpenElisServer.mockClear());
test("direct order search uses React navigation with the same destination", () => {
  const view = show(<SearchOrder />);
  fireEvent.change(view.container.querySelector("#labNumber"), {
    target: { value: "5012.1" },
  });
  fireEvent.submit(view.container.querySelector("form"));
  expect(view.history.location.pathname + view.history.location.search).toBe(
    "/ModifyOrder?accessionNumber=5012.1",
  );
});
test("patient order choices cannot be replaced by an earlier patient's response", () => {
  const view = show(<SearchOrder />);
  fireEvent.click(view.getByText("Patient A"));
  const old = getFromOpenElisServer.mock.calls[0];
  fireEvent.click(view.getByText("Patient B"));
  const latest = getFromOpenElisServer.mock.calls[1];
  act(() => latest[1]([{ sampleId: "2", accessionNumber: "NEW" }]));
  act(() => old[1]([{ sampleId: "1", accessionNumber: "OLD" }]));
  expect(old[2].aborted).toBe(true);
  expect(view.getByRole("option", { name: "NEW" })).toBeTruthy();
  expect(view.queryByRole("option", { name: "OLD" })).toBeNull();
});
test("patient history opens inside React", () => {
  const view = show(<PatientHistory />);
  fireEvent.click(view.getByText("Patient A"));
  expect(view.history.location.pathname).toBe("/PatientHistory/17");
});
