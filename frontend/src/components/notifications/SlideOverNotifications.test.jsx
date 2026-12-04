import React from "react";
import { fireEvent, render, wait } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import SlideOverNotifications from "./SlideOverNotifications";
import { NotificationContext } from "../layout/Layout";
import { getFromOpenElisServerV2 } from "../utils/Utils";
import en from "../../languages/en.json";
import es from "../../languages/es.json";

jest.mock("../layout/Layout", () => ({
  NotificationContext: require("react").createContext({}),
}));
jest.mock("../utils/Utils", () => ({
  getFromOpenElisServerV2: jest.fn(),
  postToOpenElisServer: jest.fn(),
  putToOpenElisServer: jest.fn(),
  deleteToOpenElisServer: jest.fn(),
  urlBase64ToUint8Array: jest.fn(),
}));

test("existing read and unread notifications change language without a reload or database update", async () => {
  getFromOpenElisServerV2.mockResolvedValue({});
  const subscription = jest.fn().mockResolvedValue(null);
  Object.defineProperty(navigator, "serviceWorker", {
    configurable: true,
    value: {
      ready: Promise.resolve({
        pushManager: { getSubscription: subscription },
      }),
    },
  });
  const records = [
    {
      id: 901,
      message:
        "STAT priority Order with Lab Number LNG900 has been Created for Tests : Prueba A",
      createdDate: 1796320620,
      readAt: null,
    },
    {
      id: 902,
      message:
        "STAT priority Test Results have been created for Tests : LNG901 - Prueba B",
      createdDate: 1796320620,
      readAt: 1796320650,
    },
  ];
  const markNotificationAsRead = jest.fn();
  const view = (locale) => (
    <IntlProvider locale={locale} messages={locale === "es" ? es : en}>
      <NotificationContext.Provider value={{ notificationVisible: false }}>
        <SlideOverNotifications
          loading={false}
          notifications={records}
          markNotificationAsRead={markNotificationAsRead}
        />
      </NotificationContext.Provider>
    </IntlProvider>
  );
  const page = render(view("es"));
  await wait(() => expect(subscription).toHaveBeenCalled());
  expect(
    page.getByText(
      "Se ha creado una orden urgente con número de laboratorio LNG900 para las pruebas: Prueba A",
    ),
  ).toBeTruthy();
  expect(
    page.getByText(
      "Se han registrado resultados de pruebas urgentes: LNG901 - Prueba B",
    ),
  ).toBeTruthy();
  const readButtons = page
    .getAllByText("Marcar como leído")
    .map((label) => label.closest("button"));
  expect(readButtons[1].disabled).toBe(true);
  fireEvent.click(readButtons[0]);
  expect(markNotificationAsRead).toHaveBeenCalledWith(901);
  const requests = getFromOpenElisServerV2.mock.calls.length;
  page.rerender(view("en"));
  expect(
    page.getByText(
      "An urgent order with lab number LNG900 has been created for tests: Prueba A",
    ),
  ).toBeTruthy();
  expect(
    page.getByText(
      "Results have been entered for urgent tests: LNG901 - Prueba B",
    ),
  ).toBeTruthy();
  expect(getFromOpenElisServerV2).toHaveBeenCalledTimes(requests);
  expect(records[0].message).toMatch(/^STAT priority Order/);
  delete navigator.serviceWorker;
});
