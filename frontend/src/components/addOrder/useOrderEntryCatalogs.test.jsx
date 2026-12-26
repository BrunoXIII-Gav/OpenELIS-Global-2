import React from "react";
import { render, act } from "@testing-library/react";
import useCatalogs from "./useOrderEntryCatalogs";
import { getFromOpenElisServer } from "../utils/Utils";
jest.mock("../utils/Utils", () => ({ getFromOpenElisServer: jest.fn() }));
function Card({ catalogs }) {
  const data = useCatalogs(true, catalogs);
  return <output>{JSON.stringify(data.units || [])}</output>;
}
function Wizard({ enabled, cards = 2, scope }) {
  const data = useCatalogs(enabled, undefined, scope);
  return enabled ? (
    <>
      {Array.from({ length: cards }, (_, i) => (
        <Card key={i} catalogs={data} />
      ))}
    </>
  ) : (
    <span>Patient step</span>
  );
}
beforeEach(() => getFromOpenElisServer.mockReset());
test("loads seven common lists once per wizard, not per card or step revisit", () => {
  const view = render(<Wizard enabled={false} />);
  expect(getFromOpenElisServer).not.toHaveBeenCalled();
  view.rerender(<Wizard enabled />);
  expect(getFromOpenElisServer).toHaveBeenCalledTimes(7);
  const units = getFromOpenElisServer.mock.calls.find(([url]) =>
    url.endsWith("UNIT_OF_MEASURE"),
  );
  act(() => units[1]([{ id: "ml" }]));
  expect(view.container.querySelectorAll("output")[0].textContent).toContain(
    "ml",
  );
  expect(view.container.querySelectorAll("output")[1].textContent).toContain(
    "ml",
  );
  view.rerender(<Wizard enabled cards={3} />);
  view.rerender(<Wizard enabled={false} />);
  view.rerender(<Wizard enabled />);
  expect(getFromOpenElisServer).toHaveBeenCalledTimes(7);
  expect(view.container.querySelector("output").textContent).toContain("ml");
  act(() => {
    view.unmount();
  });
  expect(units[2].aborted).toBe(true);
});
test("another wizard reads its own authorized catalogs", () => {
  const first = render(<Wizard enabled />);
  act(() => {
    first.unmount();
  });
  render(<Wizard enabled />);
  expect(getFromOpenElisServer).toHaveBeenCalledTimes(14);
});

test("a failed list is retried on step reentry without refetching successful catalogs", () => {
  let fail = true;
  getFromOpenElisServer.mockImplementation((url, callback) =>
    callback(
      url.endsWith("user-sample-types") && fail
        ? undefined
        : url.includes("uoms/assignments")
          ? {}
          : [],
    ),
  );
  const view = render(<Wizard enabled />);
  expect(getFromOpenElisServer).toHaveBeenCalledTimes(7);
  fail = false;
  view.rerender(<Wizard enabled={false} />);
  view.rerender(<Wizard enabled />);
  expect(getFromOpenElisServer).toHaveBeenCalledTimes(8);
  expect(getFromOpenElisServer.mock.calls[7][0]).toBe(
    "/rest/user-sample-types",
  );
});

test("starting another order in the same wizard drops its former catalogs and aborts old reads", () => {
  const view = render(<Wizard enabled scope="order-1" />);
  const old = getFromOpenElisServer.mock.calls[0];
  expect(getFromOpenElisServer).toHaveBeenCalledTimes(7);
  view.rerender(<Wizard enabled={false} scope="order-2" />);
  expect(old[2].aborted).toBe(true);
  view.rerender(<Wizard enabled scope="order-2" />);
  expect(getFromOpenElisServer).toHaveBeenCalledTimes(14);
  act(() => old[1]([{ id: "obsolete" }]));
  expect(view.container.textContent).not.toContain("obsolete");
});
