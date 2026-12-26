import React from "react";
import { act, fireEvent, render, screen } from "@testing-library/react";
import { waitFor } from "@testing-library/dom";
import { IntlProvider } from "react-intl";
import PatientHistorySummaryPanel from "./PatientHistorySummaryPanel";
import englishMessages from "../../../languages/en.json";

jest.mock("../../utils/Utils", () => ({
  getFromOpenElisServer: jest.fn(),
  postToOpenElisServerFullResponse: jest.fn(),
  putToOpenElisServerFullResponse: jest.fn(),
}));

const {
  getFromOpenElisServer,
  postToOpenElisServerFullResponse,
  putToOpenElisServerFullResponse,
} = require("../../utils/Utils");

const mockHistoryGet = (load) =>
  getFromOpenElisServer.mockImplementation((endpoint, callback, signal) => {
    if (
      endpoint.endsWith("/results/lifecycle") ||
      endpoint.endsWith("/samples/lifecycle") ||
      endpoint.endsWith("/orders/lifecycle")
    )
      callback([]);
    else load(endpoint, callback, signal);
  });

const messages = {
  ...englishMessages,
  "label.page.patientHistory": "Patient History",
  "patientHistory.empty.orders": "No patient orders found.",
  "patientHistory.empty.results": "No patient results found.",
  "patientHistory.empty.samples": "No patient samples found.",
  "patientHistory.empty.storage": "No stored patient samples found.",
  "patientHistory.detail.additionalFields": "Additional sample fields",
  "patientHistory.detail.collectionData": "Sample collection data",
  "patientHistory.detail.empty.collectionData":
    "No collection data was captured for this sample.",
  "patientHistory.detail.empty.additionalFields":
    "No additional sample fields were captured for this record.",
  "patientHistory.detail.empty.orderData":
    "No associated order or reception fields were captured for this record.",
  "patientHistory.detail.empty.receptionData":
    "No reception data was captured for this sample.",
  "patientHistory.detail.orderInfo": "Order information",
  "patientHistory.detail.receptionData": "Sample reception",
  "patientHistory.detail.empty.resultValues":
    "This result does not have reportable values yet.",
  "patientHistory.detail.orderData": "Associated order and reception",
  "patientHistory.detail.resultData": "Result summary",
  "patientHistory.detail.resultValues": "Reported values",
  "patientHistory.detail.sampleData": "Sample summary",
  "patientHistory.detail.testFields": "Test fields",
  "patientHistory.filters.fromDate": "From date",
  "patientHistory.filters.search": "Lab or order number",
  "patientHistory.filters.searchPlaceholder":
    "Filter by lab number, order number, requester, test...",
  "patientHistory.filters.toDate": "To date",
  "patientHistory.metrics.completedTests": "Completed tests",
  "patientHistory.metrics.orders": "Orders",
  "patientHistory.metrics.pendingTests": "Pending tests",
  "patientHistory.metrics.samples": "Samples",
  "patientHistory.metrics.storedSamples": "Stored samples",
  "patientHistory.metrics.totalTests": "Total tests",
  "patientHistory.summary.subtitle":
    "A read-only timeline of the patient's orders, samples, storage, and test activity.",
  "patientHistory.summary.title": "Patient history overview",
  "patientHistory.summary.unavailable":
    "Patient history summary is temporarily unavailable.",
  "patientHistory.table.accessionNumber": "Accession number",
  "patientHistory.table.assignedDate": "Assigned date",
  "patientHistory.table.clinicalOrderId": "Order reference",
  "patientHistory.table.collectionDate": "Collection date",
  "patientHistory.table.completedTests": "Completed tests",
  "patientHistory.table.details": "Details",
  "patientHistory.table.hideDetails": "Hide",
  "patientHistory.table.location": "Storage location",
  "patientHistory.table.notes": "Notes",
  "patientHistory.table.parentSample": "Parent sample",
  "patientHistory.table.pendingTests": "Pending tests",
  "patientHistory.table.position": "Position",
  "patientHistory.table.priority": "Priority",
  "patientHistory.table.receivedDate": "Received date",
  "patientHistory.table.referringSite": "Facility",
  "sample.management.order.fixed.referringSiteName": "Facility",
  "patientHistory.table.requestDate": "Request date",
  "patientHistory.table.requester": "Requester",
  "patientHistory.table.resultDate": "Result date",
  "patientHistory.table.resultStatus": "Result status",
  "patientHistory.table.sampleItem": "Sample item",
  "patientHistory.table.sampleIdentifier": "Sample identifier",
  "patientHistory.table.sampleStatus": "Sample status",
  "patientHistory.table.sampleType": "Sample type",
  "patientHistory.table.status": "Status",
  "patientHistory.table.testName": "Test",
  "patientHistory.table.totalTests": "Total tests",
  "patientHistory.tabs.orders": "Orders",
  "patientHistory.tabs.results": "Results",
  "patientHistory.tabs.samples": "Samples",
  "patientHistory.tabs.storage": "Stored samples",
  "patientHistory.table.viewDetails": "View",
  "label.clear": "Clear filters",
  "yes.option": "Yes",
  "no.option": "No",
};

const renderComponent = () =>
  render(
    <IntlProvider locale="en" messages={messages}>
      <PatientHistorySummaryPanel patientId="77" />
    </IntlProvider>,
  );

const click = async (element) => {
  await act(async () => {
    fireEvent.click(element);
  });
};

describe("PatientHistorySummaryPanel", () => {
  beforeEach(() => {
    jest.clearAllMocks();
  });

  it("renders fetched patient history summary", async () => {
    mockHistoryGet((endpoint, callback) => {
      callback({
        patientId: "77",
        metrics: {
          totalOrders: 2,
          totalSamples: 3,
          storedSamples: 1,
          totalTests: 7,
          completedTests: 5,
          pendingTests: 2,
        },
        orders: [
          {
            id: "1",
            accessionNumber: "LAB-1001",
            clinicalOrderId: "ORD-22",
            clientReference: "",
            priority: "STAT",
            requestDate: "07/09/2026",
            receivedDate: "07/10/2026",
            status: "Finished",
            referringSiteName: "Central Clinic",
            requesterName: "Garcia, Ana",
            orderFields: [
              {
                key: "referringSiteName",
                label: "Facility",
                value: "Central Clinic",
                fieldType: "TEXT",
                source: "ORDER_FIXED",
              },
            ],
          },
        ],
        samples: [
          {
            id: "11",
            accessionNumber: "LAB-1001",
            clinicalOrderId: "ORD-22",
            sampleItemExternalId: "LAB-1001-1",
            sampleType: "Blood",
            collectionDate: "07/09/2026",
            status: "Entered",
            parentSampleItemExternalId: "",
            storageLocation: "Room A > Rack 1 > Box 2",
            storageAssignedDate: "2026-07-11 09:00:00",
            storagePositionCoordinate: "A2",
            storageNotes: "Frozen",
            totalTests: 3,
            completedTests: 2,
            pendingTests: 1,
            stored: true,
            collectionFields: [],
            receptionFields: [],
            fixedFields: [],
            orderFields: [],
            additionalFields: [],
          },
        ],
        results: [
          {
            id: "200",
            accessionNumber: "LAB-1001",
            clinicalOrderId: "ORD-22",
            sampleType: "Blood",
            collectionDate: "07/09/2026",
            sampleStatus: "Entered",
            testName: "Hemoglobin",
            testStatus: "Finalized",
            resultDate: "07/10/2026",
            resultName: "Hemoglobin",
            resultValue: "13.2",
            resultType: "TEXT",
            resultDisplayConfigJson: "",
            fixedFields: [],
            sampleOrderFields: [],
            sampleAdditionalFields: [],
            resultValues: [],
            additionalFieldDefinitions: [],
            additionalFieldValues: {},
          },
        ],
      });
    });

    renderComponent();

    await waitFor(() =>
      expect(screen.getByText("Patient history overview")).not.toBeNull(),
    );

    // The overview counts the returned rows after filtering, not server totals.
    expect(
      screen.getByText("Total tests", {
        selector: ".patient-history-summary__metric-label",
      }).parentElement,
    ).toHaveTextContent("Total tests1");
    expect(
      screen.getByText("Stored samples", {
        selector: ".patient-history-summary__metric-label",
      }).parentElement,
    ).toHaveTextContent("Stored samples1");
    expect(screen.getAllByText("LAB-1001").length).toBeGreaterThan(0);
    await click(screen.getByRole("button", { name: "View" }));
    expect(screen.getByText("Central Clinic")).not.toBeNull();
  });

  it("links saved result documents to the analysis and field endpoint", async () => {
    mockHistoryGet((endpoint, callback) => {
      callback({
        patientId: "77",
        metrics: {
          totalOrders: 0,
          totalSamples: 0,
          storedSamples: 0,
          totalTests: 1,
          completedTests: 1,
          pendingTests: 0,
        },
        orders: [],
        samples: [],
        results: [
          {
            id: "78",
            accessionNumber: "LAB-1001",
            testName: "Document test",
            fixedFields: [],
            sampleOrderFields: [],
            sampleAdditionalFields: [],
            resultValues: [],
            additionalFieldDefinitions: [
              {
                id: 10,
                fieldKey: "doccc1",
                displayName: "Attachment",
                fieldType: "DOCUMENT",
                blockName: "Official",
                entryScope: "OFFICIAL",
              },
            ],
            additionalFieldValues: {
              doccc1: JSON.stringify({ fileName: "saved-document.pdf" }),
            },
          },
        ],
      });
    });
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Results" }));
    await click(await screen.findByRole("button", { name: "View" }));
    const link = await screen.findByRole("link", {
      name: "saved-document.pdf",
    });
    expect(link).toHaveAttribute(
      "href",
      "/api/OpenELIS-Global/rest/test-additional-fields/files/78/doccc1?download=false",
    );
    expect(link).toHaveAttribute("target", "_blank");
    expect(link).toHaveAttribute("rel", "noopener noreferrer");
  });

  const validationSummary = (overrides = {}) => ({
    patientId: "77",
    metrics: {},
    orders: [],
    samples: [],
    results: [],
    validations: [
      {
        analysisId: "78",
        accessionNumber: "LAB-1",
        clinicalOrderId: "ORD-1",
        sampleItemExternalId: "13.1",
        testName: "Extraction",
        validationDate: "2026-10-15",
        validators: [{ name: "Carla Enciso" }, { name: "Mario Cornejo" }],
        reportAvailable: true,
      },
      {
        analysisId: "79",
        accessionNumber: "LAB-2",
        clinicalOrderId: "ORD-2",
        sampleItemExternalId: "13.2",
        testName: "DMPK",
        validationDate: "2026-10-14",
        validators: [],
        reportAvailable: true,
      },
    ],
    ...overrides,
  });

  const loadValidationSummary = async (overrides = {}) => {
    mockHistoryGet((endpoint, callback) =>
      callback(validationSummary(overrides)),
    );
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Validation" }));
  };

  it("shows validators and a separate PDF link for each validated test", async () => {
    await loadValidationSummary();
    expect(screen.getByText("Carla Enciso, Mario Cornejo")).toBeInTheDocument();
    expect(screen.getByText("Not recorded")).toBeInTheDocument();
    const links = screen.getAllByRole("link", { name: "Open PDF" });
    expect(links[0]).toHaveAttribute(
      "href",
      "/api/OpenELIS-Global/rest/patient-history/77/validations/78/report",
    );
    expect(links[1]).toHaveAttribute(
      "href",
      "/api/OpenELIS-Global/rest/patient-history/77/validations/79/report",
    );
    await act(async () => {
      fireEvent.change(screen.getByLabelText("Lab or order number"), {
        target: { value: "Extraction" },
      });
    });
    expect(screen.queryByText("DMPK")).not.toBeInTheDocument();
    expect(screen.getAllByRole("link", { name: "Open PDF" })).toHaveLength(1);
  });

  it.each(["patient-validations", "patient-history"])(
    "hides validation when the %s group is restricted",
    async (group) => {
      mockHistoryGet((endpoint, callback) =>
        callback(validationSummary({ restrictedFieldGroupKeys: [group] })),
      );
      renderComponent();
      await screen.findByText("Patient history overview");
      expect(
        screen.queryByRole("tab", { name: "Validation" }),
      ).not.toBeInTheDocument();
      expect(
        screen.queryByText("Carla Enciso, Mario Cornejo"),
      ).not.toBeInTheDocument();
    },
  );

  it("hides restricted validation fields and PDF links", async () => {
    await loadValidationSummary({
      restrictedFieldTagKeys: [
        "patient-validation-validator",
        "patient-validation-date",
      ],
    });
    expect(
      screen.queryByRole("columnheader", { name: "Validated by" }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("columnheader", { name: "Validation date" }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("link", { name: "Open PDF" }),
    ).not.toBeInTheDocument();
    expect(screen.getByText("Extraction")).toBeInTheDocument();
  });

  it("keeps validator information when only the PDF is restricted", async () => {
    await loadValidationSummary({
      restrictedFieldTagKeys: ["patient-validation-report"],
    });
    expect(screen.getByText("Carla Enciso, Mario Cornejo")).toBeInTheDocument();
    expect(
      screen.queryByRole("link", { name: "Open PDF" }),
    ).not.toBeInTheDocument();
  });

  const deliverySummary = () =>
    validationSummary({
      validations: validationSummary().validations.map((row, index) =>
        index === 0
          ? { ...row, deliveredDate: "2026-10-16", canRegisterDelivery: true }
          : { ...row, canRegisterDelivery: false },
      ),
    });

  it("shows the delivery date and offers delivery only where permitted", async () => {
    mockHistoryGet((endpoint, callback) => callback(deliverySummary()));
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Validation" }));
    expect(
      screen.getByRole("columnheader", { name: "Delivery date" }),
    ).toBeInTheDocument();
    expect(screen.getByText("Not delivered")).toBeInTheDocument();
    expect(
      screen.getAllByRole("button", { name: "Correct delivery" }),
    ).toHaveLength(1);
    expect(
      screen.queryByRole("button", { name: "Register delivery" }),
    ).not.toBeInTheDocument();
  });

  it("requires a reason before correcting a recorded delivery", async () => {
    mockHistoryGet((endpoint, callback) => callback(deliverySummary()));
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Validation" }));
    await click(screen.getByRole("button", { name: "Correct delivery" }));
    fireEvent.change(screen.getByLabelText("Delivery date"), {
      target: { value: "2026-10-17" },
    });
    await click(screen.getByRole("button", { name: "Save" }));
    expect(
      screen.getByText(
        "A reason is required to change a recorded delivery date.",
      ),
    ).toBeInTheDocument();
    expect(putToOpenElisServerFullResponse).not.toHaveBeenCalled();

    putToOpenElisServerFullResponse.mockImplementation(
      (endpoint, body, callback) => callback({ ok: true }),
    );
    fireEvent.change(screen.getByLabelText("Correction reason"), {
      target: { value: "Typo" },
    });
    await click(screen.getByRole("button", { name: "Save" }));
    expect(putToOpenElisServerFullResponse).toHaveBeenCalledWith(
      "/rest/patient-history/77/validations/78/delivery",
      JSON.stringify({ deliveredDate: "2026-10-17", reason: "Typo" }),
      expect.any(Function),
    );
    await waitFor(() =>
      expect(
        getFromOpenElisServer.mock.calls.filter(([endpoint]) =>
          endpoint.endsWith("/summary"),
        ),
      ).toHaveLength(2),
    );
  });

  it("hides the delivery date when it is restricted", async () => {
    await loadValidationSummary({
      restrictedFieldTagKeys: ["patient-validation-delivery-date"],
    });
    expect(
      screen.queryByRole("columnheader", { name: "Delivery date" }),
    ).not.toBeInTheDocument();
  });

  it("asks for a reason when the delivery was recorded by someone else meanwhile", async () => {
    mockHistoryGet((endpoint, callback) =>
      callback(
        validationSummary({
          validations: [
            {
              ...validationSummary().validations[0],
              canRegisterDelivery: true,
            },
          ],
        }),
      ),
    );
    putToOpenElisServerFullResponse.mockImplementation(
      (endpoint, body, callback) =>
        callback({
          ok: false,
          json: async () => ({
            error: "patient.validation.delivery.error.reasonRequired",
          }),
        }),
    );
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Validation" }));
    await click(screen.getByRole("button", { name: "Register delivery" }));
    expect(
      screen.queryByLabelText("Correction reason"),
    ).not.toBeInTheDocument();
    await click(screen.getByRole("button", { name: "Save" }));
    expect(
      await screen.findByLabelText("Correction reason"),
    ).toBeInTheDocument();
  });

  const amendmentSummary = () =>
    validationSummary({
      validations: [
        {
          ...validationSummary().validations[0],
          deliveredDate: "2026-10-16",
          amendedByAnalysisId: "90",
        },
        {
          ...validationSummary().validations[1],
          deliveredDate: "2026-10-16",
          canAmend: true,
          canReopenDelivery: true,
        },
        {
          ...validationSummary().validations[1],
          analysisId: "90",
          amendsAnalysisId: "78",
        },
      ],
    });

  it("marks amendments and amended results and requires a reason to amend", async () => {
    mockHistoryGet((endpoint, callback) => callback(amendmentSummary()));
    postToOpenElisServerFullResponse.mockImplementation(
      (endpoint, body, callback) => callback({ ok: true }),
    );
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Validation" }));
    expect(screen.getByText("Amended")).toBeInTheDocument();
    expect(screen.getByText("Amendment")).toBeInTheDocument();
    expect(
      screen.getAllByRole("button", { name: "Create amendment" }),
    ).toHaveLength(1);

    await click(screen.getByRole("button", { name: "Create amendment" }));
    expect(screen.queryByLabelText("Delivery date")).not.toBeInTheDocument();
    await click(screen.getByRole("button", { name: "Save" }));
    expect(
      screen.getByText("Enter the reason for the amendment."),
    ).toBeInTheDocument();
    expect(postToOpenElisServerFullResponse).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText("Amendment reason"), {
      target: { value: "Transcription error" },
    });
    await click(screen.getByRole("button", { name: "Save" }));
    expect(postToOpenElisServerFullResponse).toHaveBeenCalledWith(
      "/rest/patient-history/77/validations/79/amendment",
      JSON.stringify({ reason: "Transcription error" }),
      expect.any(Function),
    );
    await waitFor(() =>
      expect(
        getFromOpenElisServer.mock.calls.filter(([endpoint]) =>
          endpoint.endsWith("/summary"),
        ),
      ).toHaveLength(2),
    );
  });

  it("lets authorized users reopen a delivery with a reason", async () => {
    mockHistoryGet((endpoint, callback) => callback(amendmentSummary()));
    postToOpenElisServerFullResponse.mockImplementation(
      (endpoint, body, callback) => callback({ ok: true }),
    );
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Validation" }));
    await click(screen.getByRole("button", { name: /Reopen delivery/ }));
    fireEvent.change(screen.getByLabelText("Reopening reason"), {
      target: { value: "Wrong patient" },
    });
    await click(screen.getByRole("button", { name: "Save" }));
    expect(postToOpenElisServerFullResponse).toHaveBeenCalledWith(
      "/rest/patient-history/77/validations/79/delivery/reopen",
      JSON.stringify({ reason: "Wrong patient" }),
      expect.any(Function),
    );
  });

  it("hides reopening when only delivery and amendment are permitted", async () => {
    const summary = amendmentSummary();
    summary.validations[1].canRegisterDelivery = true;
    summary.validations[1].canReopenDelivery = false;
    mockHistoryGet((endpoint, callback) => callback(summary));
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Validation" }));
    expect(
      screen.getByRole("button", { name: "Correct delivery" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "Create amendment" }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: /Reopen delivery/ }),
    ).not.toBeInTheDocument();
  });
});

describe("result actions in the existing history tables", () => {
  let summary, lifecycleRows;
  beforeEach(() => {
    jest.clearAllMocks();
    summary = {
      patientId: "77",
      metrics: {},
      orders: [],
      samples: [],
      results: [
        {
          id: "78",
          accessionNumber: "LAB-1",
          sampleItemExternalId: "13.1",
          testName: "Hemoglobin",
          testStatus: "Finalized",
          resultDate: "10/15/2026",
          resultValues: [
            { key: "value", label: "Value", value: "13.2", fieldType: "TEXT" },
          ],
          additionalFieldDefinitions: [],
          additionalFieldValues: {},
        },
      ],
      validations: [
        {
          analysisId: "78",
          accessionNumber: "LAB-1",
          sampleItemExternalId: "13.1",
          testName: "Hemoglobin",
          validationDate: "2026-10-15",
          validators: [],
          deliveredDate: "2026-10-16",
          canAmend: true,
          canRegisterDelivery: true,
          canReopenDelivery: true,
        },
      ],
    };
    lifecycleRows = [
      {
        analysisId: "78",
        testName: "Hemoglobin",
        disposition: "CURRENT",
        canVoid: true,
        canCorrect: true,
      },
    ];
    getFromOpenElisServer.mockImplementation((endpoint, callback) =>
      callback(
        endpoint.endsWith("/results/lifecycle") ? lifecycleRows : summary,
      ),
    );
  });
  it("places annulment in Results and Validation and keeps amendment as the single correction action", async () => {
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Results" }));
    expect(screen.getByRole("button", { name: /Annul result/ })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Correct result" })).toBeNull();
    expect(screen.queryByText("Result annulment and correction")).toBeNull();
    await click(screen.getByRole("tab", { name: "Validation" }));
    expect(
      screen.getAllByRole("button", { name: "Create amendment" }),
    ).toHaveLength(1);
    expect(screen.getByRole("button", { name: /Annul result/ })).toBeTruthy();
  });
  it("keeps annulment independent of delivery-date field restrictions", async () => {
    summary.restrictedFieldTagKeys = ["patient-validation-delivery-date"];
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Validation" }));
    expect(screen.getByRole("button", { name: /Annul result/ })).toBeTruthy();
    expect(
      screen.queryByRole("button", { name: "Correct delivery" }),
    ).toBeNull();
  });
  it("hides annulment without permission or when lifecycle metadata cannot be loaded", async () => {
    lifecycleRows = undefined;
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Results" }));
    expect(screen.queryByRole("button", { name: /Annul result/ })).toBeNull();
    expect(postToOpenElisServerFullResponse).not.toHaveBeenCalled();
  });
  it("hides annulled results and their reasons from operational history", async () => {
    lifecycleRows = [
      {
        ...lifecycleRows[0],
        canVoid: false,
        disposition: "VOID",
        reason: "Wrong specimen",
        actorName: "Historical operator",
        occurredAt: "2026-10-15T10:00:00Z",
      },
    ];
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Results" }));
    expect(screen.queryByRole("button", { name: /Annul result/ })).toBeNull();
    expect(screen.queryByText("Annulled")).toBeNull();
    expect(screen.queryByText("Wrong specimen")).toBeNull();
    expect(screen.queryByText("Historical operator")).toBeNull();
    expect(
      screen.queryByRole("columnheader", { name: "Reason and history" }),
    ).toBeNull();
  });
  it("keeps authorized annulment visible while clinical values and PDF remain restricted", async () => {
    summary.restrictedFieldTagKeys = ["patient-history-result-values"];
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Results" }));
    expect(screen.getByRole("button", { name: /Annul result/ })).toBeTruthy();
    expect(screen.queryByText("13.2")).toBeNull();
    expect(screen.queryByRole("button", { name: "View" })).toBeNull();
    await click(screen.getByRole("tab", { name: "Validation" }));
    expect(screen.getByRole("button", { name: /Annul result/ })).toBeTruthy();
    expect(screen.queryByText("Open PDF")).toBeNull();
    expect(
      getFromOpenElisServer.mock.calls.some(([endpoint]) =>
        endpoint.endsWith("/results/lifecycle"),
      ),
    ).toBe(true);
  });
  it("refreshes the result history after annulment and keeps the tab and filters", async () => {
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Results" }));
    fireEvent.change(screen.getByLabelText("Lab or order number"), {
      target: { value: "LAB-1" },
    });
    await click(screen.getByRole("button", { name: /Annul result/ }));
    fireEvent.change(screen.getByLabelText("Reason (required)"), {
      target: { value: "Wrong specimen" },
    });
    fireEvent.click(
      screen.getByLabelText("I confirm this action and the reason entered."),
    );
    postToOpenElisServerFullResponse.mockImplementation(
      (endpoint, body, callback) => {
        lifecycleRows = [
          {
            ...lifecycleRows[0],
            canVoid: false,
            disposition: "VOID",
            reason: "Wrong specimen",
            actorName: "Historical operator",
          },
        ];
        summary.validations = [];
        summary.results[0].testStatus = "Canceled";
        return callback({ ok: true });
      },
    );
    const submit = screen
      .getAllByRole("button", { name: /Annul result/ })
      .find((button) => button.classList.contains("cds--btn--danger"));
    await click(submit);
    expect(screen.getByText("Result annulled.")).toBeTruthy();
    expect(screen.getByRole("tab", { name: "Results" })).toHaveAttribute(
      "aria-selected",
      "true",
    );
    expect(screen.getByLabelText("Lab or order number").value).toBe("LAB-1");
    expect(screen.queryByText("Wrong specimen")).toBeNull();
    expect(screen.queryByText("Annulled")).toBeNull();
    expect(screen.queryByRole("button", { name: /Annul result/ })).toBeNull();
    expect(postToOpenElisServerFullResponse).toHaveBeenCalledWith(
      "/rest/patient-history/77/results/lifecycle/78/void",
      JSON.stringify({ reason: "Wrong specimen", confirmed: true }),
      expect.any(Function),
    );
  });
});

describe("sample annulment in patient history", () => {
  let summary, records, preview;
  beforeEach(() => {
    jest.clearAllMocks();
    summary = {
      patientId: "77",
      metrics: {},
      orders: [],
      samples: [
        {
          id: "11",
          accessionNumber: "LAB-1",
          sampleItemExternalId: "1.1",
          sampleType: "Blood",
          status: "Entered",
          totalTests: 1,
        },
      ],
      results: [],
      validations: [],
    };
    records = [
      {
        sampleItemId: "11",
        sampleItemExternalId: "1.1",
        annulled: false,
        canVoid: true,
      },
    ];
    preview = {
      sampleItemId: "11",
      fingerprint: "sample-preview",
      canVoid: true,
      blockers: [],
      samples: [
        { id: "11", sampleItemExternalId: "1.1", accessionNumber: "LAB-1" },
      ],
      tests: [],
    };
    getFromOpenElisServer.mockImplementation((path, callback) =>
      callback(
        path.endsWith("/samples/lifecycle")
          ? records
          : path.endsWith("/preview")
            ? preview
            : path.endsWith("/results/lifecycle")
              ? []
              : summary,
      ),
    );
  });
  it("shows the order and allows filtering by its native specimen identifier", async () => {
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Samples" }));
    expect(
      screen.queryByRole("columnheader", { name: "Permanent specimen ID" }),
    ).toBeNull();
    expect(screen.queryByText("OE-SI-11")).toBeNull();
    expect(screen.getByText("LAB-1")).toBeTruthy();
    fireEvent.change(
      screen.getByRole("textbox", { name: "Lab or order number" }),
      {
        target: { value: "1.1" },
      },
    );
    expect(screen.getByText("LAB-1")).toBeTruthy();
  });

  it("keeps sample annulment independent of restricted result values", async () => {
    summary.restrictedFieldTagKeys = ["patient-history-result-values"];
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Samples" }));
    await click(screen.getByRole("button", { name: /Annul sample/ }));
    expect(screen.getByText("Affected samples (1)")).toBeTruthy();
  });
  it("does not require a visible Results or Validation tab to offer sample annulment", async () => {
    summary.restrictedFieldTagKeys = [
      "patient-history-results",
      "patient-history-validations",
      "patient-history-result-values",
    ];
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Samples" }));
    expect(screen.getByRole("button", { name: /Annul sample/ })).toBeTruthy();
    expect(
      getFromOpenElisServer.mock.calls.some(([endpoint]) =>
        endpoint.endsWith("/results/lifecycle"),
      ),
    ).toBe(false);
  });
  it("offers sample annulment in Samples with the impact preview", async () => {
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Samples" }));
    await click(screen.getByRole("button", { name: /Annul sample/ }));
    expect(screen.getByText("Affected samples (1)")).toBeTruthy();
    expect(
      screen
        .getAllByRole("button", { name: /Annul sample/ })
        .find((button) => button.classList.contains("cds--btn--danger"))
        .disabled,
    ).toBe(true);
  });
  it("refreshes status and history and preserves filters and the active tab", async () => {
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Samples" }));
    fireEvent.change(screen.getByLabelText("Lab or order number"), {
      target: { value: "LAB-1" },
    });
    await click(screen.getByRole("button", { name: /Annul sample/ }));
    fireEvent.change(screen.getByLabelText("Reason (required)"), {
      target: { value: "Wrong specimen" },
    });
    fireEvent.click(
      screen.getByLabelText(
        "I reviewed the affected samples and tests and confirm the annulment.",
      ),
    );
    postToOpenElisServerFullResponse.mockImplementation(
      (path, body, callback) => {
        records = [
          {
            ...records[0],
            annulled: true,
            canVoid: false,
            reason: "Wrong specimen",
            actorName: "Synthetic operator",
          },
        ];
        summary.samples[0].status = "Canceled";
        return callback({ ok: true });
      },
    );
    await click(
      screen
        .getAllByRole("button", { name: /Annul sample/ })
        .find((button) => button.classList.contains("cds--btn--danger")),
    );
    expect(screen.getByText(messages["sample.lifecycle.voided"])).toBeTruthy();
    expect(screen.getByRole("tab", { name: "Samples" })).toHaveAttribute(
      "aria-selected",
      "true",
    );
    expect(screen.getByLabelText("Lab or order number").value).toBe("LAB-1");
    expect(screen.queryByText("Wrong specimen")).toBeNull();
    expect(screen.queryByText("Synthetic operator")).toBeNull();
    expect(screen.queryByText("1.1")).toBeNull();
    expect(screen.queryByRole("button", { name: /Annul sample/ })).toBeNull();
  });
  it("hides sample annulment without permissions or after annulment", async () => {
    records = [
      {
        ...records[0],
        annulled: true,
        canVoid: false,
        reason: "Previous cancellation",
      },
    ];
    renderComponent();
    await click(await screen.findByRole("tab", { name: "Samples" }));
    expect(screen.queryByRole("button", { name: /Annul sample/ })).toBeNull();
    expect(screen.queryByText("Previous cancellation")).toBeNull();
    expect(screen.queryByText("1.1")).toBeNull();
  });
});

describe("whole-order annulment in patient history", () => {
  let summary, records, impact;
  beforeEach(() => {
    jest.clearAllMocks();
    summary = {
      patientId: "77",
      metrics: {},
      orders: [
        { id: "3", accessionNumber: "SYNTHETIC-ORDER", orderFields: [] },
      ],
      samples: [],
      results: [],
      validations: [],
    };
    records = [
      { sampleId: "3", accessionNumber: "SYNTHETIC-ORDER", canVoid: true },
    ];
    impact = {
      fingerprint: "order-v1",
      canVoid: true,
      blockers: [],
      samples: [
        {
          id: "11",
          sampleItemExternalId: "1.1",
          accessionNumber: "SYNTHETIC-ORDER",
        },
      ],
      tests: [],
    };
    getFromOpenElisServer.mockImplementation((url, callback) =>
      callback(
        url.endsWith("/orders/lifecycle")
          ? records
          : url.endsWith("/preview")
            ? impact
            : url.endsWith("/results/lifecycle") ||
                url.endsWith("/samples/lifecycle")
              ? []
              : summary,
      ),
    );
  });
  it("keeps order annulment independent of restricted result values", async () => {
    summary.restrictedFieldTagKeys = ["patient-history-result-values"];
    renderComponent();
    await click(await screen.findByRole("button", { name: /Annul order/ }));
    expect(screen.getByText("1.1")).toBeTruthy();
  });
  it("places the new action in Orders and opens its full scope preview", async () => {
    renderComponent();
    await click(await screen.findByRole("button", { name: /Annul order/ }));
    expect(screen.getByText("1.1")).toBeTruthy();
    expect(getFromOpenElisServer).toHaveBeenCalledWith(
      "/rest/patient-history/77/orders/lifecycle/3/preview",
      expect.any(Function),
      expect.anything(),
    );
  });
  it("refreshes the order list and counters while preserving tab and filters", async () => {
    renderComponent();
    fireEvent.change(screen.getByLabelText("Lab or order number"), {
      target: { value: "SYNTHETIC-ORDER" },
    });
    await click(await screen.findByRole("button", { name: /Annul order/ }));
    fireEvent.change(screen.getByLabelText("Reason (required)"), {
      target: { value: "Wrong order" },
    });
    fireEvent.click(
      screen.getByLabelText(englishMessages["order.lifecycle.confirm"]),
    );
    postToOpenElisServerFullResponse.mockImplementation(
      (url, body, callback) => {
        summary = { ...summary, orders: [] };
        records = [];
        callback({ ok: true });
      },
    );
    const submit = screen
      .getAllByRole("button", { name: /Annul order/ })
      .find((button) => button.classList.contains("cds--btn--danger"));
    await click(submit);
    expect(screen.getByText("Order annulled.")).toBeTruthy();
    expect(screen.getByRole("tab", { name: "Orders" })).toHaveAttribute(
      "aria-selected",
      "true",
    );
    expect(screen.getByLabelText("Lab or order number").value).toBe(
      "SYNTHETIC-ORDER",
    );
    expect(screen.queryByRole("button", { name: /Annul order/ })).toBeNull();
  });
  it("does not offer order annulment without permission", async () => {
    records = [{ ...records[0], canVoid: false }];
    renderComponent();
    await screen.findByText("SYNTHETIC-ORDER");
    expect(screen.queryByRole("button", { name: /Annul order/ })).toBeNull();
  });
});
