import React from "react";
import { act, fireEvent, render, screen } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import { MemoryRouter, Route } from "react-router-dom";
import messages from "../../../languages/en.json";
import RoutedResultsViewer from "./results-viewer";
import { getFromOpenElisServer } from "../../utils/Utils";
jest.mock("../../utils/Utils", () => ({
  getFromOpenElisServer: jest.fn(),
  postToOpenElisServerFullResponse: jest.fn(),
  putToOpenElisServerFullResponse: jest.fn(),
}));
jest.mock("../../common/PatientHeader.js", () => () => (
  <div>Patient header</div>
));
test("the routed patient history has no separate correction panel and exposes annulment in Validation", async () => {
  getFromOpenElisServer.mockImplementation((endpoint, callback) => {
    if (endpoint.startsWith("/rest/patient-details"))
      return callback({ patientPK: 77 });
    if (endpoint.endsWith("/access"))
      return callback({ restrictedFieldTagKeys: [] });
    if (endpoint.endsWith("/results/lifecycle"))
      return callback([
        {
          analysisId: "78",
          testName: "Hemoglobin",
          disposition: "CURRENT",
          canVoid: true,
          canCorrect: true,
        },
      ]);
    return callback({
      patientId: "77",
      metrics: {},
      orders: [],
      samples: [],
      results: [],
      validations: [
        {
          analysisId: "78",
          testName: "Hemoglobin",
          accessionNumber: "LAB-1",
          validators: [],
          deliveredDate: "2026-10-16",
          canAmend: true,
        },
      ],
    });
  });
  render(
    <IntlProvider locale="en" messages={messages}>
      <MemoryRouter initialEntries={["/PatientHistory/77"]}>
        <Route path="/PatientHistory/:patientId">
          <RoutedResultsViewer />
        </Route>
      </MemoryRouter>
    </IntlProvider>,
  );
  await act(async () =>
    fireEvent.click(await screen.findByRole("tab", { name: "Validation" })),
  );
  expect(screen.queryByText("Result annulment and correction")).toBeNull();
  expect(screen.queryByRole("button", { name: "Correct result" })).toBeNull();
  expect(
    screen.getAllByRole("button", { name: "Create amendment" }),
  ).toHaveLength(1);
  expect(screen.getByRole("button", { name: /Annul result/ })).toBeTruthy();
});
