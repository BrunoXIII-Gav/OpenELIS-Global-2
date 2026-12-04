import React, { useState } from "react";
import { fireEvent, render, wait } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import EditSample from "./EditSample";
import ConsentDownloadButton from "../addOrder/ConsentDownloadButton";
import {
  buildModifyOrderPayload,
  buildSamplesFromOrder,
} from "./modifyOrderSamples";
import { ConfigurationContext, NotificationContext } from "../layout/Layout";
import UserSessionDetailsContext from "../../UserSessionDetailsContext";
import { getConsentTemplateOptions } from "../../services/consentTemplateService";
import {
  getFromOpenElisServer,
  postToOpenElisServerForBlob,
  postToOpenElisServerJsonResponse,
} from "../utils/Utils";
import messages from "../../languages/es.json";

jest.mock("../layout/Layout", () => {
  const React = require("react");
  return {
    ConfigurationContext: React.createContext({}),
    NotificationContext: React.createContext({}),
  };
});
jest.mock("../utils/Utils", () => ({
  getFromOpenElisServer: jest.fn(),
  postToOpenElisServerForBlob: jest.fn(),
  postToOpenElisServerJsonResponse: jest.fn(),
}));
jest.mock("../../services/consentTemplateService", () => ({
  getConsentTemplateOptions: jest.fn(),
}));
jest.mock("../addOrder/OrderReferralRequest", () => () => null);
jest.mock("../addOrder/GpsCoordinatesCapture", () => () => null);
jest.mock("../storage/StorageLocationSelector", () => () => null);

const tests = [
  {
    sampleItemId: "20",
    sampleTypeId: "1",
    cugCode: "5010.1",
    testId: "30",
    testName: "Extracción de ADN",
    canRemoveSample: true,
  },
  {
    sampleItemId: "21",
    sampleTypeId: "1",
    cugCode: "5010.2",
    testId: "31",
    testName: "ATXN10",
    canRemoveSample: true,
  },
];
function Harness({ rows, possibleRows }) {
  const [form, setForm] = useState({
    accessionNumber: "LNG83",
    existingTests: rows,
    possibleTests: possibleRows,
    sampleTypes: [{ id: "1", value: "Sangre" }],
    sampleOrderItems: { labNo: "LNG83" },
  });
  const [samples, setSamples] = useState(() => buildSamplesFromOrder(form));
  const [removedIds, setRemovedIds] = useState([]);
  return (
    <>
      <EditSample
        samples={samples}
        setSamples={setSamples}
        orderFormValues={form}
        setOrderFormValues={setForm}
        hideExistingSamplesSections
        patientId="10"
        onRemoveExistingSample={(id) =>
          setRemovedIds((previous) => [...previous, id])
        }
      />
      <ConsentDownloadButton
        orderFormValues={form}
        samples={samples}
        patientId="10"
      />
      <output data-testid="order-payload">
        {JSON.stringify(buildModifyOrderPayload(form, samples, removedIds))}
      </output>
    </>
  );
}
const open = (rows = tests, possibleRows = []) =>
  render(
    <IntlProvider locale="es" messages={messages}>
      <UserSessionDetailsContext.Provider value={{ userSessionDetails: {} }}>
        <ConfigurationContext.Provider
          value={{
            configurationProperties: {
              GPS_ENABLED: "false",
              AUTOFILL_COLLECTION_DATE: "false",
            },
          }}
        >
          <NotificationContext.Provider
            value={{
              addNotification: jest.fn(),
              setNotificationVisible: jest.fn(),
            }}
          >
            <Harness rows={rows} possibleRows={possibleRows} />
          </NotificationContext.Provider>
        </ConfigurationContext.Provider>
      </UserSessionDetailsContext.Provider>
    </IntlProvider>,
  );

beforeEach(() => {
  jest.clearAllMocks();
  getFromOpenElisServer.mockImplementation((url, callback) => {
    if (url === "/rest/user-sample-types")
      return callback([{ id: "1", value: "Sangre" }]);
    if (url.startsWith("/rest/sample-type-tests"))
      return callback({
        sampleTypeId: "1",
        tests: tests.map((row) => ({ id: row.testId, name: row.testName })),
        panels: [],
        additionalFields: [],
      });
    if (url.startsWith("/rest/patient-details"))
      return callback({
        patientPK: "10",
        firstName: "Paciente",
        lastName: "Prueba",
      });
    callback([]);
  });
  getConsentTemplateOptions.mockImplementation((callback) =>
    callback({
      sources: [{ id: "sample.cug", path: "sampleXML.cug", scope: "samples" }],
    }),
  );
  postToOpenElisServerForBlob.mockImplementation((_url, _body, callback) =>
    callback(new Blob(["pdf"])),
  );
  window.URL.createObjectURL = jest.fn(() => "blob:consent");
  window.URL.revokeObjectURL = jest.fn();
  jest.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => {});
});
afterEach(() => jest.restoreAllMocks());

test.each(["SELECT", "MULTISELECT"])(
  "%s keeps the sample's historical selection when modifying an order",
  async (fieldType) => {
    const row = {
      ...tests[0],
      additionalFields: [
        {
          id: 10,
          fieldKey: "procedure",
          displayName: "Procedure",
          fieldType,
          options: [
            {
              optionKey: "old",
              optionLabel: "Historical choice",
              active: false,
            },
            { optionKey: "new", optionLabel: "New choice", active: true },
            {
              optionKey: "retired",
              optionLabel: "Other retired choice",
              active: false,
            },
          ],
        },
      ],
      additionalFieldValues: { procedure: "old" },
    };
    const originalGet = getFromOpenElisServer.getMockImplementation();
    getFromOpenElisServer.mockImplementation((url, callback) => {
      if (url.startsWith("/rest/sample-type-tests"))
        callback({
          sampleTypeId: "1",
          tests: [],
          panels: [],
          additionalFields: row.additionalFields,
        });
      else originalGet(url, callback);
    });
    const page = open([row]);
    await wait(() => expect(page.getByText("Historical choice")).toBeTruthy());
    const historical =
      fieldType === "SELECT"
        ? page.getByRole("option", { name: "Historical choice" })
        : page.getByLabelText("Historical choice");
    expect(historical.disabled).toBe(true);
    expect(
      fieldType === "SELECT" ? historical.selected : historical.checked,
    ).toBe(true);
    expect(page.queryByText("Other retired choice")).toBeNull();
    const payload = JSON.parse(page.getByTestId("order-payload").textContent);
    expect(payload.existingTests[0].additionalFieldValues.procedure).toBe(
      "old",
    );
  },
);

test("editing a sample reevaluates its own conditions while retaining hidden historical values", async () => {
  const rule = [{ fieldKey: "procedure", operator: "equals", value: "lavage" }];
  const fields = [
    {
      id: 10,
      fieldKey: "procedure",
      displayName: "Procedure",
      fieldType: "SELECT",
      active: true,
      options: [
        { optionKey: "lavage", optionLabel: "Lavage", active: true },
        { optionKey: "other", optionLabel: "Other", active: true },
      ],
    },
    {
      id: 11,
      fieldKey: "detail",
      displayName: "Detail",
      fieldType: "TEXT",
      active: true,
      metadataJson: JSON.stringify({
        rules: { visibleWhen: rule, requiredWhen: rule },
      }),
    },
  ];
  const originalGet = getFromOpenElisServer.getMockImplementation();
  getFromOpenElisServer.mockImplementation((url, callback) => {
    if (url.startsWith("/rest/sample-type-tests"))
      callback({
        sampleTypeId: "1",
        tests: [],
        panels: [],
        additionalFields: fields,
      });
    else originalGet(url, callback);
  });
  const page = open(
    tests.map((row, index) => ({
      ...row,
      additionalFields: fields,
      additionalFieldValues: {
        procedure: index === 0 ? "lavage" : "other",
        detail: "Saved detail",
      },
    })),
  );
  await wait(() => expect(page.getAllByLabelText(/Detail/)).toHaveLength(1));
  expect(page.getByLabelText(/Detail/).required).toBe(true);
  fireEvent.change(page.getAllByLabelText("Procedure")[0], {
    target: { value: "other" },
  });
  await wait(() => expect(page.queryByLabelText(/Detail/)).toBeNull());
  const payload = JSON.parse(page.getByTestId("order-payload").textContent);
  expect(payload.existingTests[0].additionalFieldValues.detail).toBe(
    "Saved detail",
  );
  fireEvent.change(page.getAllByLabelText("Procedure")[1], {
    target: { value: "lavage" },
  });
  await wait(() => expect(page.getAllByLabelText(/Detail/)).toHaveLength(1));
  expect(page.getByLabelText(/Detail/).value).toBe("Saved detail");
});

test("real EditSample preserves the saved CUG for both the field and the consent PDF request", async () => {
  const page = open([tests[0]]);
  await wait(() =>
    expect(page.getByLabelText(messages["sample.cug.label"]).value).toBe(
      "5010.1",
    ),
  );
  expect(page.getByLabelText(messages["sample.cug.label"]).readOnly).toBe(true);
  fireEvent.click(page.getByText(messages["consent.download.button"]));
  await wait(() =>
    expect(postToOpenElisServerForBlob).toHaveBeenCalledTimes(1),
  );
  const payload = JSON.parse(postToOpenElisServerForBlob.mock.calls[0][1]);
  expect(payload.cug).toBe("5010.1");
  expect(payload.sourceValues["sample.cug"]).toBe("5010.1");
  expect(payload.selectedTests).toEqual(["Extracción de ADN"]);
  expect(postToOpenElisServerJsonResponse).not.toHaveBeenCalled();
});

test("the type of a saved sample is locked so reselecting it cannot erase its CUG", async () => {
  const page = open([tests[0]]);
  await wait(() =>
    expect(page.getByLabelText(messages["sample.cug.label"]).value).toBe(
      "5010.1",
    ),
  );
  expect(page.container.querySelector('select[name="sampleId"]').disabled).toBe(
    true,
  );
});

test("a sample without analyses keeps its CUG when selecting its first test and clearing the selection", async () => {
  const page = open([], [tests[0]]);
  await wait(() =>
    expect(page.getByLabelText(messages["sample.cug.label"]).value).toBe(
      "5010.1",
    ),
  );
  const checkbox = page.getByLabelText("Extracción de ADN");
  fireEvent.click(checkbox);
  await wait(() => {
    const payload = JSON.parse(page.getByTestId("order-payload").textContent);
    expect(payload.possibleTests[0]).toMatchObject({
      sampleItemId: "20",
      testId: "30",
      add: true,
    });
    expect(payload.sampleXML).toBe("");
  });
  fireEvent.click(checkbox);
  await wait(() => {
    const payload = JSON.parse(page.getByTestId("order-payload").textContent);
    expect(payload.possibleTests[0].add).toBe(false);
  });
  expect(page.getByLabelText(messages["sample.cug.label"]).value).toBe(
    "5010.1",
  );
  expect(postToOpenElisServerJsonResponse).not.toHaveBeenCalled();
});

test("adding a sample while editing generates its CUG and submits it without changing the saved sample", async () => {
  postToOpenElisServerJsonResponse.mockImplementation((_url, _body, callback) =>
    callback({ cugCode: "5010.2" }),
  );
  const page = open([tests[0]]);
  fireEvent.click(page.getByText(messages["order.sample.add.action"]));
  const sampleTypes = page.container.querySelectorAll(
    'select[name="sampleId"]',
  );
  fireEvent.change(sampleTypes[1], { target: { value: "1" } });

  await wait(() => {
    expect(
      page
        .getAllByLabelText(messages["sample.cug.label"])
        .map((el) => el.value),
    ).toEqual(["5010.1", "5010.2"]);
  });
  expect(postToOpenElisServerJsonResponse).toHaveBeenCalledTimes(1);
  const [url, body] = postToOpenElisServerJsonResponse.mock.calls[0];
  expect(url).toContain("/rest/sample-cug/suggest");
  expect(JSON.parse(body)).toMatchObject({
    patientId: "10",
    existingCugs: ["5010.1"],
    sampleOffset: 0,
  });
  fireEvent.click(page.getAllByLabelText("Extracción de ADN")[1]);
  await wait(() => {
    const payload = JSON.parse(page.getByTestId("order-payload").textContent);
    expect(payload.sampleXML).toContain("cug='5010.2'");
    expect(payload.sampleXML).toContain("cugProvisional='true'");
    expect(payload.sampleXML).toContain("tests='30'");
    expect(payload.existingTests[0].cugCode).toBe("5010.1");
  });
});

test("removing an earlier sample keeps the remaining sample CUG on screen and in the consent", async () => {
  const page = open();
  await wait(() =>
    expect(
      page
        .getAllByLabelText(messages["sample.cug.label"])
        .map((input) => input.value),
    ).toEqual(["5010.1", "5010.2"]),
  );
  fireEvent.click(page.getAllByText(messages["sample.remove.action"])[0]);
  await wait(() =>
    expect(page.getByLabelText(messages["sample.cug.label"]).value).toBe(
      "5010.2",
    ),
  );
  const editPayload = JSON.parse(page.getByTestId("order-payload").textContent);
  expect(editPayload.removedSampleItemIds).toEqual(["20"]);
  expect(
    editPayload.existingTests.find((row) => row.sampleItemId === "20")
      .removeSample,
  ).toBe(true);
  expect(
    editPayload.existingTests.find((row) => row.sampleItemId === "21")
      .removeSample,
  ).toBe(false);
  fireEvent.click(page.getByText(messages["consent.download.button"]));
  await wait(() =>
    expect(postToOpenElisServerForBlob).toHaveBeenCalledTimes(1),
  );
  const payload = JSON.parse(postToOpenElisServerForBlob.mock.calls[0][1]);
  expect(payload.cug).toBe("5010.2");
  expect(payload.sourceValues["sample.cug"]).toBe("5010.2");
  expect(payload.selectedTests).toEqual(["ATXN10"]);
});

test("removing the last existing sample sends only its ID and preserves the first sample", async () => {
  const page = open();
  fireEvent.click(page.getAllByText(messages["sample.remove.action"])[1]);
  const payload = JSON.parse(page.getByTestId("order-payload").textContent);
  expect(payload.removedSampleItemIds).toEqual(["21"]);
  expect(payload.existingTests[0].removeSample).toBe(false);
  expect(payload.existingTests[1].removeSample).toBe(true);
  expect(page.getByLabelText(messages["sample.cug.label"]).value).toBe(
    "5010.1",
  );
});

test("an existing sample without analyses can also be removed explicitly", async () => {
  const page = open(
    [],
    [{ ...tests[0], testId: "30", testName: "Extracción de ADN" }],
  );
  fireEvent.click(page.getByText(messages["sample.remove.action"]));
  const payload = JSON.parse(page.getByTestId("order-payload").textContent);
  expect(payload.removedSampleItemIds).toEqual(["20"]);
  expect(payload.existingTests).toEqual([]);
  expect(payload.possibleTests.every((row) => row.add === false)).toBe(true);
});

test("deselecting an empty test submits cancellation while a test with results stays locked", async () => {
  const rows = [
    { ...tests[0], analysisId: "80", canCancel: true },
    { ...tests[1], sampleItemId: "20", analysisId: "81", canCancel: false },
  ];
  const possible = rows.map((row) => ({ ...row, canCancel: false }));
  const page = open(rows, possible);
  await wait(() =>
    expect(page.getByLabelText("Extracción de ADN")).toBeTruthy(),
  );
  const editable = page.getByLabelText("Extracción de ADN");
  const locked = page.getByLabelText("ATXN10");
  expect(editable.disabled).toBe(false);
  expect(locked.disabled).toBe(true);
  fireEvent.click(editable);
  await wait(() => {
    const payload = JSON.parse(page.getByTestId("order-payload").textContent);
    expect(payload.existingTests[0].canceled).toBe(true);
    expect(payload.existingTests[1].canceled).toBe(false);
    expect(payload.removedSampleItemIds).toEqual([]);
    expect(payload.possibleTests.every((row) => row.add === false)).toBe(true);
  });
});

test("selecting another test adds it to the saved sample without duplicating existing analyses", async () => {
  const rows = [{ ...tests[0], analysisId: "80", canCancel: true }];
  const possible = [
    { ...tests[0], canCancel: false },
    { ...tests[1], sampleItemId: "20", canCancel: false },
  ];
  const page = open(rows, possible);
  await wait(() => expect(page.getByLabelText("ATXN10")).toBeTruthy());
  const added = page.getByLabelText("ATXN10");
  expect(added.disabled).toBe(false);
  fireEvent.click(added);
  await wait(() => {
    const payload = JSON.parse(page.getByTestId("order-payload").textContent);
    expect(payload.possibleTests[0].add).toBe(false);
    expect(payload.possibleTests[1].add).toBe(true);
    expect(payload.possibleTests[1].sampleItemId).toBe("20");
    expect(payload.existingTests[0].canceled).toBe(false);
  });
});
