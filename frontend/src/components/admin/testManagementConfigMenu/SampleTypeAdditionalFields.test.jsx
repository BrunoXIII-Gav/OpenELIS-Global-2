import React from "react";
import { fireEvent, render, screen, wait } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import { MemoryRouter } from "react-router-dom";
import { NotificationContext } from "../../layout/Layout";
import messages from "../../../languages/en.json";
import SampleTypeAdditionalFields from "./SampleTypeAdditionalFields";
import {
  deleteFromOpenElisServer,
  getFromOpenElisServer,
  postToOpenElisServerJsonResponse,
  putToOpenElisServer,
} from "../../utils/Utils";

jest.mock("../../utils/Utils", () => ({
  deleteFromOpenElisServer: jest.fn(),
  getFromOpenElisServer: jest.fn(),
  postToOpenElisServerJsonResponse: jest.fn(),
  putToOpenElisServer: jest.fn(),
}));

const notificationContextValue = {
  notificationVisible: false,
  setNotificationVisible: jest.fn(),
  addNotification: jest.fn(),
};

const renderComponent = () =>
  render(
    <MemoryRouter>
      <IntlProvider locale="en" messages={messages}>
        <NotificationContext.Provider value={notificationContextValue}>
          <SampleTypeAdditionalFields />
        </NotificationContext.Provider>
      </IntlProvider>
    </MemoryRouter>,
  );

describe("SampleTypeAdditionalFields", () => {
  beforeEach(() => {
    jest.clearAllMocks();

    getFromOpenElisServer.mockImplementation((url, callback) => {
      if (url === "/rest/sample-type-additional-fields/sample-types") {
        callback([
          { id: "1", value: "Blood" },
          { id: "2", value: "Serum" },
        ]);
        return;
      }

      if (
        url ===
        "/rest/sample-type-additional-fields?sampleTypeId=1&includeInactive=true"
      ) {
        callback([]);
        return;
      }

      callback([]);
    });

    postToOpenElisServerJsonResponse.mockImplementation(
      (url, payload, callback) => {
        callback({ status: 201, id: 100 });
      },
    );

    deleteFromOpenElisServer.mockImplementation((url, callback) => {
      callback(204);
    });

    putToOpenElisServer.mockImplementation((url, payload, callback) => {
      callback(200);
    });
  });

  test("fetches fields when sample type is selected", async () => {
    const { container } = renderComponent();

    await wait(() => {
      expect(getFromOpenElisServer).toHaveBeenCalledWith(
        "/rest/sample-type-additional-fields/sample-types",
        expect.any(Function),
      );
    });

    const sampleTypeSelector = container.querySelector(
      "#sampleTypeAdditionalFieldsSelector",
    );
    fireEvent.change(sampleTypeSelector, { target: { value: "1" } });

    await wait(() => {
      expect(getFromOpenElisServer).toHaveBeenCalledWith(
        "/rest/sample-type-additional-fields?sampleTypeId=1&includeInactive=true",
        expect.any(Function),
      );
    });
  });

  test("creates sample field visibility and required conditions using another field of that type", () => {
    getFromOpenElisServer.mockImplementation((url, callback) => {
      if (url.endsWith("/sample-types"))
        callback([{ id: "1", value: "Blood" }]);
      else
        callback([
          {
            id: 7,
            fieldKey: "procedure",
            displayName: "Procedure",
            fieldType: "SELECT",
            active: true,
            options: [],
          },
        ]);
    });
    const { container } = renderComponent();
    fireEvent.change(
      container.querySelector("#sampleTypeAdditionalFieldsSelector"),
      { target: { value: "1" } },
    );
    fireEvent.change(
      container.querySelector("#sampleAdditionalFieldDisplayName"),
      { target: { value: "Responsible" } },
    );
    expect(
      container.querySelector("#sampleAdditionalFieldDisplayName").value,
    ).toBe("Responsible");
    for (const group of ["visibleWhen", "requiredWhen"]) {
      fireEvent.click(
        container.querySelector(`#sample-additional-rules-${group}-add`),
      );
      fireEvent.change(
        container.querySelector(`#sample-additional-rules-${group}-field-0`),
        { target: { value: "procedure" } },
      );
      fireEvent.change(
        container.querySelector(`#sample-additional-rules-${group}-value-0`),
        { target: { value: "lavage" } },
      );
      expect(
        container.querySelector(`#sample-additional-rules-${group}-field-0`)
          .value,
      ).toBe("procedure");
      expect(
        container.querySelector(`#sample-additional-rules-${group}-value-0`)
          .value,
      ).toBe("lavage");
      expect(
        container.querySelector("#sampleAdditionalFieldDisplayName").value,
      ).toBe("Responsible");
    }
    fireEvent.click(screen.getByText("Create Field"));
    expect(postToOpenElisServerJsonResponse).toHaveBeenCalledTimes(1);
    const payload = JSON.parse(
      postToOpenElisServerJsonResponse.mock.calls[0][1],
    );
    expect(JSON.parse(payload.metadataJson)).toEqual({
      rules: {
        logic: "ALL",
        visibleWhen: [
          { fieldKey: "procedure", operator: "equals", value: "lavage" },
        ],
        requiredWhen: [
          { fieldKey: "procedure", operator: "equals", value: "lavage" },
        ],
      },
    });
  });

  test("blocks incomplete conditions before sending configuration", () => {
    const { container } = renderComponent();
    fireEvent.change(
      container.querySelector("#sampleTypeAdditionalFieldsSelector"),
      { target: { value: "1" } },
    );
    fireEvent.change(
      container.querySelector("#sampleAdditionalFieldDisplayName"),
      { target: { value: "Responsible" } },
    );
    fireEvent.click(
      container.querySelector("#sample-additional-rules-visibleWhen-add"),
    );
    fireEvent.click(screen.getByText("Create Field"));
    expect(postToOpenElisServerJsonResponse).not.toHaveBeenCalled();
    expect(notificationContextValue.addNotification).toHaveBeenCalled();
  });

  test("editing can remove rules without discarding unrelated metadata", () => {
    getFromOpenElisServer.mockImplementation((url, callback) => {
      if (url.endsWith("/sample-types"))
        callback([{ id: "1", value: "Blood" }]);
      else
        callback([
          {
            id: 7,
            fieldKey: "procedure",
            displayName: "Procedure",
            fieldType: "TEXT",
            active: true,
            options: [],
          },
          {
            id: 8,
            fieldKey: "detail",
            displayName: "Detail",
            fieldType: "TEXT",
            active: true,
            options: [],
            metadataJson: JSON.stringify({
              tubeLabel: { enabled: true },
              rules: {
                visibleWhen: [{ fieldKey: "procedure", operator: "hasvalue" }],
              },
            }),
          },
        ]);
    });
    const { container } = renderComponent();
    fireEvent.change(
      container.querySelector("#sampleTypeAdditionalFieldsSelector"),
      { target: { value: "1" } },
    );
    fireEvent.click(screen.getAllByText("Edit")[1]);
    fireEvent.click(
      container.querySelector("#sample-additional-rules-visibleWhen-remove-0"),
    );
    fireEvent.click(screen.getByText(messages["button.save"]));
    const payload = JSON.parse(putToOpenElisServer.mock.calls[0][1]);
    expect(JSON.parse(payload.metadataJson)).toEqual({
      tubeLabel: { enabled: true },
    });
  });

  test("does not post when sample type is not selected", async () => {
    const { container } = renderComponent();

    await wait(() => {
      expect(getFromOpenElisServer).toHaveBeenCalledWith(
        "/rest/sample-type-additional-fields/sample-types",
        expect.any(Function),
      );
    });

    fireEvent.change(
      container.querySelector("#sampleAdditionalFieldDisplayName"),
      {
        target: { value: "Batch Code" },
      },
    );

    const createButton = screen.getByText("Create Field");
    expect(createButton.disabled).toBe(true);
    fireEvent.click(createButton);

    expect(postToOpenElisServerJsonResponse).not.toHaveBeenCalled();
    expect(notificationContextValue.addNotification).not.toHaveBeenCalled();
  });

  test("reactivates inactive field", async () => {
    getFromOpenElisServer.mockImplementation((url, callback) => {
      if (url === "/rest/sample-type-additional-fields/sample-types") {
        callback([{ id: "1", value: "Blood" }]);
        return;
      }

      if (
        url ===
        "/rest/sample-type-additional-fields?sampleTypeId=1&includeInactive=true"
      ) {
        callback([
          {
            id: 12,
            displayName: "Comentario",
            fieldKey: "comentario",
            fieldType: "TEXT",
            required: false,
            active: false,
            options: [],
          },
        ]);
        return;
      }

      callback([]);
    });

    const { container } = renderComponent();

    await wait(() => {
      expect(getFromOpenElisServer).toHaveBeenCalledWith(
        "/rest/sample-type-additional-fields/sample-types",
        expect.any(Function),
      );
    });

    const sampleTypeSelector = container.querySelector(
      "#sampleTypeAdditionalFieldsSelector",
    );
    fireEvent.change(sampleTypeSelector, { target: { value: "1" } });

    await wait(() => {
      expect(screen.getByText("Activate")).toBeInTheDocument();
    });

    fireEvent.click(screen.getByText("Activate"));

    await wait(() => {
      expect(putToOpenElisServer).toHaveBeenCalledWith(
        "/rest/sample-type-additional-fields/12",
        JSON.stringify({ active: true }),
        expect.any(Function),
      );
    });
  });
});
