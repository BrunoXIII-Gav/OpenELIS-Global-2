import React from "react";
import { act, fireEvent, render, screen } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import { MemoryRouter } from "react-router-dom";
import messages from "../../../languages/es.json";
import RoleAddModify from "./RoleAddModify";
import {
  getFromOpenElisServer,
  putToOpenElisServerFullResponse,
} from "../../utils/Utils";

jest.mock("../../utils/Utils", () => ({
  getFromOpenElisServer: jest.fn(),
  postToOpenElisServerJsonResponse: jest.fn(),
  putToOpenElisServerFullResponse: jest.fn(),
}));
jest.mock("../../common/PageBreadCrumb", () => () => null);
jest.mock("../../layout/Layout", () => ({
  NotificationContext: require("react").createContext({
    addNotification: jest.fn(),
    notificationVisible: false,
    setNotificationVisible: jest.fn(),
  }),
}));
jest.mock("../../common/CustomNotification", () => ({
  AlertDialog: () => null,
  NotificationKinds: { error: "error", success: "success" },
}));
const modules = [
  {
    key: "sample-management",
    labelKey: "authorization.module.sampleManagement",
    actions: [
      { key: "read", labelKey: "authorization.action.read" },
      { key: "void", labelKey: "authorization.action.void-sample" },
    ],
  },
  {
    key: "orders",
    labelKey: "authorization.module.orders",
    actions: [
      { key: "read", labelKey: "authorization.action.read" },
      { key: "void", labelKey: "authorization.action.void-order" },
    ],
  },
  {
    key: "patients",
    labelKey: "authorization.module.patients",
    actions: [
      { key: "read", labelKey: "authorization.action.read" },
      { key: "delete", labelKey: "authorization.action.delete" },
    ],
  },
];
const show = () =>
  render(
    <MemoryRouter initialEntries={["/MasterListsPage/roleEdit?ID=117"]}>
      <IntlProvider locale="es" messages={messages}>
        <RoleAddModify />
      </IntlProvider>
    </MemoryRouter>,
  );
beforeEach(() => {
  jest.clearAllMocks();
  getFromOpenElisServer.mockImplementation((url, callback) =>
    callback(
      url.endsWith("/catalog")
        ? {
            moduleCatalog: { modules },
            labUnits: [{ id: "7", name: "Genética" }],
          }
        : {
            id: "117",
            name: "Synthetic role",
            modulePermissions: modules.map((module) => ({
              moduleKey: module.key,
              actionKeys: ["read"],
              allLabUnits: false,
              labUnitIds: ["7"],
            })),
          },
    ),
  );
});
test("sample and order annulment are separate checkboxes and saving one grants only that operation", async () => {
  await act(async () => {
    show();
  });
  fireEvent.click(screen.getByLabelText("Anular muestras"));
  fireEvent.click(screen.getByRole("radio", { name: "Órdenes" }));
  expect(screen.getByLabelText("Anular órdenes").checked).toBe(false);
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Guardar" }));
  });
  const payload = JSON.parse(putToOpenElisServerFullResponse.mock.calls[0][1]);
  expect(
    payload.modulePermissions.find((p) => p.moduleKey === "sample-management")
      .actionKeys,
  ).toContain("void");
  expect(
    payload.modulePermissions.find((p) => p.moduleKey === "orders").actionKeys,
  ).not.toContain("void");
});
test("patients has one direct deletion checkbox without request or approval controls", async () => {
  await act(async () => {
    show();
  });
  fireEvent.click(screen.getByRole("radio", { name: "Pacientes" }));
  expect(screen.getByLabelText("Eliminar pacientes")).toBeTruthy();
  expect(
    screen.queryByText(/Solicitar.*supresión|Aprobar.*supresión/),
  ).toBeNull();
});
