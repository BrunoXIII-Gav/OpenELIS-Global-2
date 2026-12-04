import React from "react";
import { act, fireEvent, render, wait } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import { AdditionalFieldEditor } from "./SearchResultForm";
import { postToOpenElisServerFormDataJsonResponse } from "../utils/Utils";
import messages from "../../languages/en.json";

jest.mock("../utils/Utils", () => ({
  ...jest.requireActual("../utils/Utils"),
  postToOpenElisServerFormDataJsonResponse: jest.fn(),
}));
jest.mock("../layout/Layout", () => ({
  ConfigurationContext: require("react").createContext({}),
  NotificationContext: require("react").createContext({}),
}));

const metadata = {
  document: {
    accept: ["application/pdf", "text/plain", "image/jpeg", "image/png"],
    maxSizeMb: 50,
  },
};
const receipt = {
  uploadToken: "token-1",
  fileName: "large.pdf",
  fileType: "application/pdf",
  fileSize: 50 * 1024 * 1024,
};
const editor = (props = {}) =>
  render(
    <IntlProvider locale="en" messages={messages}>
      <AdditionalFieldEditor
        inputId="document"
        fieldLabel="Report"
        fieldType="DOCUMENT"
        testId="100"
        fieldKey="report"
        analysisId="78"
        value=""
        fieldMetadata={metadata}
        onCommit={jest.fn()}
        {...props}
      />
    </IntlProvider>,
  );

beforeEach(() => jest.clearAllMocks());

test("uploads a 50 MB binary file and commits a small token instead of base64", async () => {
  const commit = jest.fn();
  const state = jest.fn();
  let respond;
  postToOpenElisServerFormDataJsonResponse.mockImplementation(
    (url, form, callback) => {
      respond = callback;
    },
  );
  const view = editor({ onCommit: commit, onUploadStateChange: state });
  const file = new File(["synthetic"], "large.pdf", {
    type: "application/pdf",
  });
  Object.defineProperty(file, "size", { value: receipt.fileSize });
  fireEvent.change(view.container.querySelector('input[type="file"]'), {
    target: { files: [file] },
  });
  expect(
    view.getByText(messages["result.document.upload.pending"]),
  ).toBeTruthy();
  expect(commit).not.toHaveBeenCalled();
  const [url, body] = postToOpenElisServerFormDataJsonResponse.mock.calls[0];
  expect(url).toBe("/rest/test-additional-fields/files/upload");
  expect(body.get("file")).toBe(file);
  expect(body.get("testId")).toBe("100");
  expect(body.get("analysisId")).toBe("78");
  expect(body.get("fieldKey")).toBe("report");
  await act(async () => respond({ ok: true, body: receipt }));
  await wait(() => expect(commit).toHaveBeenCalled());
  expect(JSON.parse(commit.mock.calls[0][0])).toEqual(receipt);
  expect(commit.mock.calls[0][0].length).toBeLessThan(250);
  expect(state.mock.calls).toEqual([[1], [-1]]);
  expect(
    view.queryByText(messages["result.document.upload.pending"]),
  ).toBeNull();
});

test("rejects a file over the configured limit before uploading", () => {
  const view = editor();
  const file = new File(["x"], "too-large.pdf", { type: "application/pdf" });
  Object.defineProperty(file, "size", { value: 50 * 1024 * 1024 + 1 });
  fireEvent.change(view.container.querySelector('input[type="file"]'), {
    target: { files: [file] },
  });
  expect(postToOpenElisServerFormDataJsonResponse).not.toHaveBeenCalled();
  expect(
    view.getByText(messages["result.document.upload.tooLarge"]),
  ).toBeTruthy();
});

test("an upload uses the latest callback and cannot attach to another patient after navigation", async () => {
  const first = jest.fn();
  const latest = jest.fn();
  let respond;
  postToOpenElisServerFormDataJsonResponse.mockImplementation(
    (url, form, callback) => {
      respond = callback;
    },
  );
  const view = editor({ onCommit: first });
  const choose = () =>
    fireEvent.change(view.container.querySelector('input[type="file"]'), {
      target: {
        files: [new File(["x"], "file.pdf", { type: "application/pdf" })],
      },
    });
  const rerender = (analysisId) =>
    view.rerender(
      <IntlProvider locale="en" messages={messages}>
        <AdditionalFieldEditor
          inputId="document"
          fieldLabel="Report"
          fieldType="DOCUMENT"
          testId="100"
          fieldKey="report"
          analysisId={analysisId}
          value=""
          fieldMetadata={metadata}
          onCommit={latest}
        />
      </IntlProvider>,
    );
  choose();
  rerender("78");
  await act(async () => respond({ ok: true, body: receipt }));
  expect(first).not.toHaveBeenCalled();
  expect(latest).toHaveBeenCalledTimes(1);
  choose();
  rerender("99");
  await act(async () => respond({ ok: true, body: receipt }));
  expect(latest).toHaveBeenCalledTimes(1);
});

test("failed uploads keep the previous attachment and explain the error", async () => {
  const commit = jest.fn();
  postToOpenElisServerFormDataJsonResponse.mockImplementation(
    (url, form, callback) =>
      callback({
        ok: false,
        body: { message: "result.document.upload.unsupportedType" },
      }),
  );
  const view = editor({
    onCommit: commit,
    value: JSON.stringify({ fileId: "saved", fileName: "previous.pdf" }),
  });
  fireEvent.change(view.container.querySelector('input[type="file"]'), {
    target: {
      files: [
        new File(["x"], "invalid.pdf", { type: "application/octet-stream" }),
      ],
    },
  });
  await wait(() =>
    expect(
      view.getByText(messages["result.document.upload.unsupportedType"]),
    ).toBeTruthy(),
  );
  expect(commit).not.toHaveBeenCalled();
  expect(view.getByText("previous.pdf")).toBeTruthy();
});
