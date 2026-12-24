import React from "react";
import { render, act, fireEvent } from "@testing-library/react";
import useLatestRead from "./useLatestRead";
import { getFromOpenElisServer } from "../utils/Utils";
jest.mock("../utils/Utils", () => ({ getFromOpenElisServer: jest.fn() }));
function Probe({ onData }) {
  const { read } = useLatestRead();
  return <button onClick={() => read("/read", onData)}>Read</button>;
}
test("superseded and unmounted reads cannot publish, while independent consumers retain their own requests", () => {
  getFromOpenElisServer.mockClear();
  const firstData = jest.fn(),
    otherData = jest.fn();
  const first = render(<Probe onData={firstData} />);
  fireEvent.click(first.getByText("Read"));
  const old = getFromOpenElisServer.mock.calls[0];
  const other = render(<Probe onData={otherData} />);
  fireEvent.click(other.container.querySelector("button"));
  const independent = getFromOpenElisServer.mock.calls[1];
  fireEvent.click(first.container.querySelector("button"));
  const latest = getFromOpenElisServer.mock.calls[2];
  expect(old[2].aborted).toBe(true);
  expect(independent[2].aborted).toBe(false);
  act(() => {
    old[1]("obsolete");
    latest[1]("current");
    independent[1]("other");
  });
  expect(firstData).toHaveBeenCalledTimes(1);
  expect(firstData).toHaveBeenCalledWith("current");
  expect(otherData).toHaveBeenCalledWith("other");
  act(() => {
    first.unmount();
  });
  expect(latest[2].aborted).toBe(true);
});
