import React from "react";
import { render, fireEvent, act } from "@testing-library/react";
import useResultSampleLocations from "./useResultSampleLocations";
import { getFromOpenElisServer } from "../utils/Utils";

jest.mock("../utils/Utils", () => ({ getFromOpenElisServer: jest.fn() }));
const rows = [
  { id: "0", analysisId: "a", sampleItemId: "54" },
  { id: "1", analysisId: "b", sampleItemId: "54" },
];
function Harness({ items = rows }) {
  const [locations, , load] = useResultSampleLocations(items);
  return (
    <>
      <button
        onClick={() =>
          items.forEach((item) => load(item.id, item.sampleItemId))
        }
      >
        Load
      </button>
      <output>{JSON.stringify(locations)}</output>
    </>
  );
}
beforeEach(() => jest.clearAllMocks());
test("deduplicates pending reads for analyses of one sample and populates both rows", () => {
  const view = render(<Harness />);
  fireEvent.click(view.getByText("Load"));
  fireEvent.click(view.getByText("Load"));
  expect(getFromOpenElisServer).toHaveBeenCalledTimes(1);
  expect(getFromOpenElisServer.mock.calls[0][0]).toBe(
    "/rest/storage/sample-items/54",
  );
  act(() =>
    getFromOpenElisServer.mock.calls[0][1]({ hierarchicalPath: "Shelf A" }),
  );
  const locations = JSON.parse(
    view.container.querySelector("output").textContent,
  );
  expect(locations["0"].locationPath).toBe("Shelf A");
  expect(locations["1"].locationPath).toBe("Shelf A");
  fireEvent.click(view.getByText("Load"));
  expect(getFromOpenElisServer).toHaveBeenCalledTimes(1);
});
test("cancels obsolete reads when a new search reuses a row ID", () => {
  const view = render(<Harness />);
  fireEvent.click(view.getByText("Load"));
  const old = getFromOpenElisServer.mock.calls[0];
  view.rerender(
    <Harness items={[{ id: "0", analysisId: "c", sampleItemId: "55" }]} />,
  );
  expect(old[2].aborted).toBe(true);
  fireEvent.click(view.getByText("Load"));
  act(() =>
    getFromOpenElisServer.mock.calls[1][1]({ hierarchicalPath: "Shelf B" }),
  );
  act(() => old[1]({ hierarchicalPath: "Obsolete" }));
  expect(
    JSON.parse(view.container.querySelector("output").textContent)["0"]
      .locationPath,
  ).toBe("Shelf B");
});
test("a missing location does not trigger a request loop and unmount aborts pending reads", () => {
  const view = render(<Harness />);
  fireEvent.click(view.getByText("Load"));
  act(() => getFromOpenElisServer.mock.calls[0][1](undefined));
  fireEvent.click(view.getByText("Load"));
  expect(getFromOpenElisServer).toHaveBeenCalledTimes(1);
  view.rerender(
    <Harness items={[{ id: "0", analysisId: "c", sampleItemId: "55" }]} />,
  );
  fireEvent.click(view.getByText("Load"));
  const pending = getFromOpenElisServer.mock.calls[1];
  act(() => {
    view.unmount();
  });
  expect(pending[2].aborted).toBe(true);
});
