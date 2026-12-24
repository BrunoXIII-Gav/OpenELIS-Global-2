import AddSample from "./AddSample";
import React from "react";
import { fireEvent, render, wait } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import UserSessionDetailsContext from "../../UserSessionDetailsContext";
import { ConfigurationContext, NotificationContext } from "../layout/Layout";
import SampleType from "./SampleType";
import messages from "../../languages/en.json";
import {
  getFromOpenElisServer,
  postToOpenElisServerJsonResponse,
} from "../utils/Utils";

jest.mock("../utils/Utils", () => ({
  getFromOpenElisServer: jest.fn(),
  postToOpenElisServerJsonResponse: jest.fn(),
}));

jest.mock("../addOrder/OrderReferralRequest", () => () => null);

jest.mock("../storage/StorageLocationSelector", () => () => (
  <div data-testid="storage-location-selector" />
));

jest.mock("./GpsCoordinatesCapture", () => () => (
  <div data-testid="gps-capture" />
));

jest.mock("../common/CustomCheckBox", () => ({ id, onChange, label }) => (
  <label htmlFor={id}>
    {label}
    <input
      id={id}
      type="checkbox"
      onChange={(event) => onChange(event.target.checked)}
    />
  </label>
));

jest.mock("../common/CustomDatePicker", () => ({ id, onChange, value }) => (
  <input
    id={id}
    data-testid={id}
    value={value || ""}
    onChange={(event) => onChange(event.target.value)}
  />
));

jest.mock("../common/CustomTimePicker", () => ({ id, onChange, value }) => (
  <input
    id={id}
    data-testid={id}
    value={value || ""}
    onChange={(event) => onChange(event.target.value)}
  />
));

jest.mock("../common/CustomTextInput", () => ({ id, onChange, value }) => (
  <input
    id={id}
    data-testid={id}
    value={value || ""}
    onChange={(event) => onChange(event.target.value)}
  />
));

jest.mock(
  "../common/CustomSelect",
  () =>
    ({ id, options = [], value, onChange }) => (
      <select
        id={id}
        data-testid={id}
        value={value || ""}
        onChange={(event) => onChange(event.target.value)}
      >
        <option value="">Select</option>
        {options.map((option, index) => (
          <option key={`${id}_${index}`} value={option.id}>
            {option.value}
          </option>
        ))}
      </select>
    ),
);

const userSessionDetailsContextValue = {
  userSessionDetails: {
    firstName: "Test",
    lastName: "User",
  },
};

const configurationContextValue = {
  configurationProperties: {
    AUTOFILL_COLLECTION_DATE: "false",
    GPS_ENABLED: "false",
    currentDateAsText: "2026-03-21",
    currentTimeAsText: "10:30",
  },
};

const notificationContextValue = {
  setNotificationVisible: jest.fn(),
  addNotification: jest.fn(),
};

const baseSample = {
  index: 1,
  sampleRejected: false,
  rejectionReason: "",
  requestReferralEnabled: false,
  referralItems: [],
  sampleTypeId: "",
  sampleXML: null,
  panels: [],
  tests: [],
  additionalFields: [],
};

const renderComponent = (overrideProps = {}) => {
  const props = {
    index: 0,
    rejectSampleReasons: [],
    sample: baseSample,
    setSample: jest.fn(),
    sampleTypeObject: jest.fn(),
    error: null,
    ...overrideProps,
  };

  const rendered = render(
    <IntlProvider locale="en" messages={messages}>
      <UserSessionDetailsContext.Provider
        value={userSessionDetailsContextValue}
      >
        <ConfigurationContext.Provider value={configurationContextValue}>
          <NotificationContext.Provider value={notificationContextValue}>
            <SampleType {...props} />
          </NotificationContext.Provider>
        </ConfigurationContext.Provider>
      </UserSessionDetailsContext.Provider>
    </IntlProvider>,
  );

  return {
    ...rendered,
    props,
  };
};

describe("SampleType additional fields", () => {
  beforeEach(() => {
    jest.clearAllMocks();

    getFromOpenElisServer.mockImplementation((url, callback) => {
      if (url === "/rest/referral-reasons") {
        callback([]);
        return;
      }
      if (url === "/rest/referral-organizations") {
        callback([]);
        return;
      }
      if (url === "/rest/user-sample-types") {
        callback([{ id: "1", value: "Blood" }]);
        return;
      }
      if (url === "/rest/displayList/UNIT_OF_MEASURE") {
        callback([]);
        return;
      }
      if (url === "/rest/sample-type-tests?sampleType=1") {
        callback({
          sampleTypeId: "1",
          tests: [],
          panels: [],
          additionalFields: [
            {
              id: 10,
              sampleTypeId: "1",
              fieldKey: "batch_code",
              displayName: "Batch Code",
              fieldType: "TEXT",
              required: true,
              active: true,
              defaultValue: "B-01",
              options: [],
            },
          ],
        });
        return;
      }

      callback([]);
    });
  });

  test("new samples offer only active choices and save the newly selected option", async () => {
    const originalGet = getFromOpenElisServer.getMockImplementation();
    getFromOpenElisServer.mockImplementation((url, callback) => {
      if (url === "/rest/sample-type-tests?sampleType=1")
        callback({
          sampleTypeId: "1",
          tests: [],
          panels: [],
          additionalFields: [
            {
              id: 10,
              fieldKey: "procedure",
              displayName: "Procedure",
              fieldType: "SELECT",
              active: true,
              options: [
                {
                  optionKey: "old",
                  optionLabel: "Retired choice",
                  active: false,
                },
                { optionKey: "new", optionLabel: "New choice", active: true },
              ],
            },
          ],
        });
      else originalGet(url, callback);
    });
    const view = renderComponent();
    fireEvent.change(view.container.querySelector("#sampleId_0"), {
      target: { value: "1" },
    });
    await wait(() => expect(view.getByText("New choice")).toBeTruthy());
    expect(view.queryByText("Retired choice")).toBeNull();
    fireEvent.change(view.getByLabelText("Procedure"), {
      target: { value: "new" },
    });
    await wait(() =>
      expect(view.props.sampleTypeObject).toHaveBeenCalledWith(
        expect.objectContaining({
          sampleXML: expect.objectContaining({
            additionalFieldValues: { procedure: "new" },
          }),
        }),
      ),
    );
  });

  test("new sample conditions react to procedure changes and mark a visible field required", async () => {
    const originalGet = getFromOpenElisServer.getMockImplementation();
    const rule = [
      { fieldKey: "procedure", operator: "equals", value: "lavage" },
    ];
    getFromOpenElisServer.mockImplementation((url, callback) => {
      if (url === "/rest/sample-type-tests?sampleType=1")
        callback({
          sampleTypeId: "1",
          tests: [],
          panels: [],
          additionalFields: [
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
          ],
        });
      else originalGet(url, callback);
    });
    const view = renderComponent();
    fireEvent.change(view.container.querySelector("#sampleId_0"), {
      target: { value: "1" },
    });
    await wait(() => expect(view.getByLabelText("Procedure")).toBeTruthy());
    expect(view.queryByLabelText(/Detail/)).toBeNull();
    fireEvent.change(view.getByLabelText("Procedure"), {
      target: { value: "lavage" },
    });
    await wait(() => expect(view.getByLabelText(/Detail/).required).toBe(true));
    fireEvent.change(view.getByLabelText("Procedure"), {
      target: { value: "other" },
    });
    await wait(() => expect(view.queryByLabelText(/Detail/)).toBeNull());
  });

  test("displays a read-only suggested CUG without creating a reservation", async () => {
    postToOpenElisServerJsonResponse.mockImplementation(
      (url, payload, callback) => callback({ cugCode: "5001.2" }),
    );
    const { container, getByLabelText, props } = renderComponent({
      canGenerateCug: true,
      provisionalCug: true,
      patientId: "10",
      patientCugKey: "UPDATE|10",
    });
    fireEvent.change(container.querySelector("#sampleId_0"), {
      target: { value: "1" },
    });
    await wait(() =>
      expect(getByLabelText(messages["sample.cug.label"]).value).toBe("5001.2"),
    );
    expect(getByLabelText(messages["sample.cug.label"]).readOnly).toBe(true);
    expect(postToOpenElisServerJsonResponse).toHaveBeenCalledTimes(1);
    expect(postToOpenElisServerJsonResponse.mock.calls[0][0]).toBe(
      "/rest/sample-cug/suggest?forOrderEntry=true",
    );
    await wait(() =>
      expect(props.sampleTypeObject).toHaveBeenCalledWith(
        expect.objectContaining({
          sampleXML: expect.objectContaining({
            cug: "5001.2",
            cugProvisional: true,
            cugReservationToken: "",
          }),
        }),
      ),
    );
  });

  test("an unsaved patient cannot request a sample CUG", () => {
    const { container, getByLabelText } = renderComponent({
      canGenerateCug: false,
      provisionalCug: true,
    });
    fireEvent.change(container.querySelector("#sampleId_0"), {
      target: { value: "1" },
    });
    expect(getByLabelText(messages["sample.cug.label"]).value).toBe("");
    expect(postToOpenElisServerJsonResponse).not.toHaveBeenCalled();
  });

  test.each([false, true])(
    "respects hidden CUG configuration with provisionalCug=%s",
    async (provisionalCug) => {
      const defaultGet = getFromOpenElisServer.getMockImplementation();
      getFromOpenElisServer.mockImplementation((url, callback) => {
        if (url === "/rest/sample-additional-fields/fixed") {
          callback([{ fieldKey: "cug", visible: false }]);
          return;
        }
        defaultGet(url, callback);
      });
      const { queryByLabelText } = renderComponent({ provisionalCug });
      await wait(() =>
        expect(getFromOpenElisServer).toHaveBeenCalledWith(
          "/rest/sample-additional-fields/fixed",
          expect.any(Function),
          expect.any(AbortSignal),
        ),
      );
      expect(queryByLabelText(messages["sample.cug.label"])).toBeNull();
    },
  );
  test("keeps the saved sample CUG visible and never clears or regenerates it when editing an order", async () => {
    const sample = {
      ...baseSample,
      existingSampleItemId: "20",
      sampleTypeId: "1",
      sampleXML: { cug: "5000.2", additionalFieldValues: {} },
    };
    const { getByLabelText, props } = renderComponent({
      sample,
      patientId: "10",
    });
    await wait(() =>
      expect(getByLabelText(messages["sample.cug.label"]).value).toBe("5000.2"),
    );
    expect(getByLabelText(messages["sample.cug.label"]).readOnly).toBe(true);
    expect(postToOpenElisServerJsonResponse).not.toHaveBeenCalled();
    const xmlUpdates = props.sampleTypeObject.mock.calls
      .map(([update]) => update.sampleXML)
      .filter(Boolean);
    expect(xmlUpdates.length).toBeGreaterThan(0);
    expect(xmlUpdates.every((xml) => xml.cug === "5000.2")).toBe(true);
  });

  test("loads and applies additional fields defaults for selected sample type", async () => {
    const { container, props } = renderComponent();

    await wait(() => {
      expect(getFromOpenElisServer).toHaveBeenCalledWith(
        "/rest/user-sample-types",
        expect.any(Function),
        expect.any(AbortSignal),
      );
    });

    fireEvent.change(container.querySelector("#sampleId_0"), {
      target: { value: "1" },
    });

    await wait(() => {
      expect(getFromOpenElisServer).toHaveBeenCalledWith(
        "/rest/sample-type-tests?sampleType=1",
        expect.any(Function),
        expect.any(AbortSignal),
      );
    });

    await wait(() => {
      const additionalFieldInput = container.querySelector(
        "#additional_field_0_batch_code",
      );
      expect(additionalFieldInput).toBeTruthy();
      expect(additionalFieldInput.value).toBe("B-01");
    });

    const hasAdditionalFieldCallback = props.sampleTypeObject.mock.calls.some(
      ([arg]) =>
        Object.prototype.hasOwnProperty.call(arg, "additionalFields") &&
        Array.isArray(arg.additionalFields) &&
        arg.additionalFields.length === 1,
    );
    expect(hasAdditionalFieldCallback).toBe(true);

    const sampleXmlCalls = props.sampleTypeObject.mock.calls.filter(([arg]) =>
      Object.prototype.hasOwnProperty.call(arg, "sampleXML"),
    );
    const lastSampleXmlCall = sampleXmlCalls[sampleXmlCalls.length - 1][0];
    expect(lastSampleXmlCall.sampleXML.additionalFieldValues.batch_code).toBe(
      "B-01",
    );
  });

  test("updates additional field value and emits updated sampleXML", async () => {
    const { container, props } = renderComponent();

    fireEvent.change(container.querySelector("#sampleId_0"), {
      target: { value: "1" },
    });

    await wait(() => {
      const additionalFieldInput = container.querySelector(
        "#additional_field_0_batch_code",
      );
      expect(additionalFieldInput).toBeTruthy();
    });

    fireEvent.change(
      container.querySelector("#additional_field_0_batch_code"),
      {
        target: { value: "B-77" },
      },
    );

    await wait(() => {
      const sampleXmlCalls = props.sampleTypeObject.mock.calls.filter(([arg]) =>
        Object.prototype.hasOwnProperty.call(arg, "sampleXML"),
      );
      const lastSampleXmlCall = sampleXmlCalls[sampleXmlCalls.length - 1][0];
      expect(lastSampleXmlCall.sampleXML.additionalFieldValues.batch_code).toBe(
        "B-77",
      );
    });
  });
});

test("restored sample keeps its saved unit when shared catalogs are already available", async () => {
  jest.clearAllMocks();
  getFromOpenElisServer.mockImplementation((url, callback) =>
    callback(
      url.startsWith("/rest/sample-type-tests?")
        ? { tests: [], panels: [], additionalFields: [] }
        : [],
    ),
  );
  const view = renderComponent({
    catalogs: {
      units: [{ id: "1", value: "mL" }],
      unitAssignments: { 1: ["1"] },
      sampleTypes: [{ id: "1", value: "Blood" }],
      fixedFields: [],
      referralReasons: [],
      referralOrganizations: [],
    },
    sample: {
      ...baseSample,
      sampleTypeId: "1",
      sampleXML: {
        collectionDate: "",
        collectionTime: "",
        collector: "",
        quantity: "",
        uom: "1",
        additionalFieldValues: {},
      },
    },
  });
  await wait(() => expect(view.getByTestId("uomId_0").value).toBe("1"));
});

test("adding sample cards reads shared catalogs once and preserves the existing cards", async () => {
  jest.clearAllMocks();
  getFromOpenElisServer.mockImplementation((url, callback) =>
    callback(
      url.endsWith("user-sample-types")
        ? [{ id: "1", value: "Blood" }]
        : url.endsWith("uoms/assignments")
          ? {}
          : [],
    ),
  );
  function Samples() {
    const [samples, setSamples] = React.useState([
      { ...baseSample, index: 0, clientKey: "a" },
      { ...baseSample, index: 1, clientKey: "b" },
    ]);
    return (
      <AddSample
        samples={samples}
        setSamples={setSamples}
        error={null}
        orderFormValues={{ patientProperties: {} }}
      />
    );
  }
  const view = render(
    <IntlProvider locale="en" messages={messages}>
      <UserSessionDetailsContext.Provider
        value={userSessionDetailsContextValue}
      >
        <ConfigurationContext.Provider value={configurationContextValue}>
          <NotificationContext.Provider value={notificationContextValue}>
            <Samples />
          </NotificationContext.Provider>
        </ConfigurationContext.Provider>
      </UserSessionDetailsContext.Provider>
    </IntlProvider>,
  );
  expect(getFromOpenElisServer).toHaveBeenCalledTimes(7);
  expect(view.container.querySelectorAll(".sampleType")).toHaveLength(2);
  fireEvent.click(
    view.getByRole("button", { name: messages["order.sample.add.action"] }),
  );
  expect(view.container.querySelectorAll(".sampleType")).toHaveLength(3);
  expect(getFromOpenElisServer).toHaveBeenCalledTimes(7);
});
