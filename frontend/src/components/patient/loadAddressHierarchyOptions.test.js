import loadOptions from "./loadAddressHierarchyOptions";
import { getFromOpenElisServer } from "../utils/Utils";
jest.mock("../utils/Utils", () => ({ getFromOpenElisServer: jest.fn() }));
test("starts known parent lists together and keeps level identity when replies arrive out of order", () => {
  getFromOpenElisServer.mockClear();
  const onOptions = jest.fn();
  const cancel = loadOptions(
    [
      { id: "region", nextLevelIndex: 1 },
      { id: "district", nextLevelIndex: 2 },
    ],
    onOptions,
  );
  expect(getFromOpenElisServer).toHaveBeenCalledTimes(2);
  const [region, district] = getFromOpenElisServer.mock.calls;
  expect(region[0]).toBe("/rest/address-hierarchy/children?parentId=region");
  district[1]([{ id: "commune" }]);
  region[1]([{ id: "district" }]);
  expect(onOptions.mock.calls).toEqual([
    [2, [{ id: "commune" }]],
    [1, [{ id: "district" }]],
  ]);
  cancel();
  region[1]([{ id: "stale" }]);
  expect(region[2].aborted).toBe(true);
  expect(onOptions).toHaveBeenCalledTimes(2);
});
