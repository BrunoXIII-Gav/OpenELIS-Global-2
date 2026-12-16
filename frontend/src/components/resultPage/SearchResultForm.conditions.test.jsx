import React, { useState } from "react";
import { render, fireEvent, screen, act } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import { SearchResults } from "./SearchResultForm";
import { ConfigurationContext, NotificationContext } from "../layout/Layout";
import messages from "../../languages/en.json";

jest.mock("../layout/Layout", () => ({
  ConfigurationContext: require("react").createContext({}),
  NotificationContext: require("react").createContext({}),
}));
jest.mock("../utils/Utils", () => ({
  getFromOpenElisServer: (endpoint, callback) =>
    callback(
      endpoint.includes("module-action-access") ? { allowed: true } : [],
    ),
  Roles: {},
}));

const fields = [
  {
    id: 1,
    fieldKey: "outcome",
    displayName: "Outcome",
    fieldType: "SELECT",
    active: true,
    options: [
      { optionKey: "positive", optionLabel: "Positive", active: true },
      { optionKey: "negative", optionLabel: "Negative", active: true },
    ],
  },
  {
    id: 2,
    fieldKey: "detail",
    displayName: "Detail",
    fieldType: "TEXT",
    active: true,
    metadataJson: JSON.stringify({
      rules: {
        visibleWhen: [
          { fieldKey: "outcome", operator: "equals", value: "positive" },
        ],
        requiredWhen: [
          { fieldKey: "outcome", operator: "equals", value: "positive" },
        ],
      },
    }),
  },
];

test("result entry reveals conditional fields immediately and preserves hidden answers", async () => {
  let current;
  function Harness() {
    const [results, setResults] = useState({
      testResult: [
        {
          id: 0,
          analysisId: "50",
          testId: "100",
          testName: "Example",
          accessionNumber: "DEMO",
          resultType: "R",
          resultDisplayConfigJson: '{"active":false}',
          additionalFieldDefinitions: fields,
          additionalFieldValues: {
            outcome: "negative",
            detail: "Historical answer",
          },
        },
      ],
    });
    current = results;
    return (
      <SearchResults
        results={results}
        setResultForm={setResults}
        searchBy={{ type: "order" }}
      />
    );
  }
  render(
    <IntlProvider locale="en" messages={messages}>
      <ConfigurationContext.Provider value={{ configurationProperties: {} }}>
        <NotificationContext.Provider
          value={{
            addNotification: jest.fn(),
            setNotificationVisible: jest.fn(),
          }}
        >
          <Harness />
        </NotificationContext.Provider>
      </ConfigurationContext.Provider>
    </IntlProvider>,
  );
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: /expand row/i }));
  });
  expect(screen.queryByLabelText("Detail *")).toBeNull();
  await act(async () => {
    fireEvent.change(screen.getByLabelText("Outcome"), {
      target: { value: "positive" },
    });
  });
  expect(screen.getByLabelText("Detail *").value).toBe("Historical answer");
  await act(async () => {
    fireEvent.change(screen.getByLabelText("Outcome"), {
      target: { value: "negative" },
    });
  });
  expect(screen.queryByLabelText("Detail *")).toBeNull();
  expect(current.testResult[0].additionalFieldValues.detail).toBe(
    "Historical answer",
  );
});
