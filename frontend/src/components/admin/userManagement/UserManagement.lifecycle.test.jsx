import React from "react";
import { act, render, fireEvent, screen } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import UserManagement from "./UserManagement";
import messages from "../../../languages/en.json";
import { getFromOpenElisServer } from "../../utils/Utils";
import { lifecycleGet } from "../../recordLifecycle/lifecycleApi";
jest.mock("../../utils/Utils", () => ({ getFromOpenElisServer: jest.fn() }));
jest.mock("../../recordLifecycle/lifecycleApi", () => ({
  lifecycleGet: jest.fn(),
  lifecyclePost: jest.fn(),
}));
jest.mock("../../common/PageBreadCrumb", () => () => null);
const renderPage = () =>
  render(
    <IntlProvider locale="en" messages={messages}>
      <UserManagement />
    </IntlProvider>,
  );
beforeEach(() => {
  jest.clearAllMocks();
  lifecycleGet.mockResolvedValue({ manageUsers: false });
  getFromOpenElisServer.mockImplementation((url, callback) =>
    callback({ menuList: [], testSections: [] }),
  );
});
test("loads active users by default and requests inactive users only after changing the filter", async () => {
  await act(async () => {
    renderPage();
  });
  expect(getFromOpenElisServer.mock.calls[0][0]).toContain("status=active");
  fireEvent.change(screen.getByLabelText("Status"), {
    target: { value: "inactive" },
  });
  expect(
    getFromOpenElisServer.mock.calls[
      getFromOpenElisServer.mock.calls.length - 1
    ][0],
  ).toContain("status=inactive");
  fireEvent.change(screen.getByLabelText("Status"), {
    target: { value: "all" },
  });
  expect(
    getFromOpenElisServer.mock.calls[
      getFromOpenElisServer.mock.calls.length - 1
    ][0],
  ).toContain("status=all");
});
test("preserves search and role filters and displays filtered results", async () => {
  getFromOpenElisServer.mockImplementation((url, callback) =>
    callback({
      menuList: [
        {
          systemUserId: "42",
          firstName: "Maria",
          lastName: "Example",
          loginName: "maria",
          active: "Y",
          combinedUserID: "42-9",
        },
      ],
      testSections: [{ id: "5", value: "Chemistry" }],
    }),
  );
  await act(async () => {
    renderPage();
  });
  expect(screen.getByText("Maria")).toBeTruthy();
  fireEvent.change(
    screen.getByPlaceholderText(
      messages["unifiedSystemUser.browser.search.placeholder"],
    ),
    { target: { value: "maria" } },
  );
  fireEvent.change(screen.getByLabelText(messages["menu.label.filter.role"]), {
    target: { value: "5" },
  });
  const url =
    getFromOpenElisServer.mock.calls[
      getFromOpenElisServer.mock.calls.length - 1
    ][0];
  expect(url).toContain("searchString=maria");
  expect(url).toContain("roleFilter=5");
  expect(url).toContain("status=active");
});

test("selects users through the radio input, its visible circle and the row without toggling twice", async () => {
  lifecycleGet.mockResolvedValue({
    manageUsers: true,
    deleteUser: true,
    deactivateUser: true,
  });
  getFromOpenElisServer.mockImplementation((url, callback) =>
    callback({
      menuList: [
        {
          systemUserId: "42",
          firstName: "Maria",
          loginName: "maria",
          combinedUserID: "42-9",
        },
        {
          systemUserId: "43",
          firstName: "Carlos",
          loginName: "carlos",
          combinedUserID: "43-10",
        },
      ],
      testSections: [],
    }),
  );
  let page;
  await act(async () => {
    page = renderPage();
  });
  const [maria, carlos] = screen.getAllByRole("radio");
  const modify = screen.getByRole("button", {
    name: messages["record.lifecycle.modifyUser"],
  });
  expect(modify.disabled).toBe(true);
  await act(async () => {
    fireEvent.click(maria);
  });
  expect(maria.checked).toBe(true);
  expect(modify.disabled).toBe(false);
  fireEvent.click(maria);
  expect(maria.checked).toBe(true);
  fireEvent.click(
    page.container.querySelector('label[for="select-user-43"] span'),
  );
  expect(carlos.checked).toBe(true);
  expect(maria.checked).toBe(false);
  fireEvent.click(
    page.container.querySelector('label[for="select-user-43"] span'),
  );
  expect(carlos.checked).toBe(true);
  fireEvent.click(screen.getByText("Maria"));
  expect(maria.checked).toBe(true);
  expect(carlos.checked).toBe(false);
  fireEvent.click(screen.getByText("Maria"));
  expect(maria.checked).toBe(false);
  expect(modify.disabled).toBe(true);
});
