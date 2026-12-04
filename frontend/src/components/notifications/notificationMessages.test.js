import { createIntl } from "react-intl";
import en from "../../languages/en.json";
import es from "../../languages/es.json";
import fr from "../../languages/fr.json";
import {
  formatNotificationMessage,
  formatNotificationTimestamp,
} from "./notificationMessages";

const catalogs = { en, es, fr };
const intlFor = (locale) => createIntl({ locale, messages: catalogs[locale] });
const labNumber = "LN-G0000000-000-999";
const tests = "Extracción de ADN, 81271 - HTT (huntingtina)";
const order = {
  message: `STAT priority Order with Lab Number ${labNumber} has been Created for Tests : ${tests}`,
};

test("a saved urgent order uses the reader's language without changing its lab number or tests", () => {
  expect(formatNotificationMessage(order, intlFor("es"))).toBe(
    `Se ha creado una orden urgente con número de laboratorio ${labNumber} para las pruebas: ${tests}`,
  );
  expect(formatNotificationMessage(order, intlFor("en"))).toBe(
    `An urgent order with lab number ${labNumber} has been created for tests: ${tests}`,
  );
  expect(formatNotificationMessage(order, intlFor("fr"))).toContain(
    "Une demande urgente",
  );
  expect(order.message).toMatch(/^STAT priority Order/);
});

test.each([
  `STAT priority Test Results have been created for Tests :  ${labNumber} - ${tests}`,
  `Les résultats des tests prioritaires STAT ont été créés pour les tests :${labNumber} - ${tests}`,
  `Une commande entrante avec l'ID externe {0} a une priorité STAT${labNumber} - ${tests}`,
])(
  "legacy result message is translated with its full test list: %s",
  (message) => {
    expect(formatNotificationMessage({ message }, intlFor("es"))).toBe(
      `Se han registrado resultados de pruebas urgentes: ${labNumber} - ${tests}`,
    );
  },
);

test("legacy French orders can be read in Spanish or English", () => {
  const message = `Une commande STAT prioritaire avec le numéro de laboratoire ${labNumber} a été créée pour les tests :${tests}`;
  expect(formatNotificationMessage({ message }, intlFor("es"))).toBe(
    formatNotificationMessage(order, intlFor("es")),
  );
  expect(formatNotificationMessage({ message }, intlFor("en"))).toBe(
    formatNotificationMessage(order, intlFor("en")),
  );
});

test.each([
  "Incoming Order with ExternalId EXTERNAL-123 has STAT priority ",
  "Une commande entrante avec l'ID externe EXTERNAL-123 a une priorité STAT",
])(
  "external order notifications also follow the selected language: %s",
  (message) => {
    expect(formatNotificationMessage({ message }, intlFor("es"))).toBe(
      "La orden entrante con identificador externo EXTERNAL-123 tiene prioridad urgente.",
    );
    expect(formatNotificationMessage({ message }, intlFor("en"))).toContain(
      "external ID EXTERNAL-123",
    );
  },
);

test.each([
  [1, "día"],
  [8, "días"],
])(
  "password expiration notifications translate and pluralize %s days",
  (days, unit) => {
    const notification = {
      message: `Your password will expire in ${days} day(s). Please update it soon.`,
    };
    expect(formatNotificationMessage(notification, intlFor("es"))).toBe(
      `Tu contraseña vencerá en ${days} ${unit}. Actualízala pronto.`,
    );
  },
);

test("truncated test data and literal braces are preserved as data", () => {
  const message =
    `STAT priority Order with Lab Number LNG123 has been Created for Tests : ${"test, ".repeat(60)}{patient} <script>`.substring(
      0,
      255,
    );
  const rendered = formatNotificationMessage({ message }, intlFor("es"));
  expect(rendered).toBe(
    `Se ha creado una orden urgente con número de laboratorio LNG123 para las pruebas: ${message.split("Tests : ")[1]}`,
  );
  expect(
    formatNotificationMessage(
      { message: order.message + " {name} <script>" },
      intlFor("es"),
    ),
  ).toContain("{name} <script>");
});

test("free-form and unknown messages stay intact", () => {
  const message =
    "Please review order LNG123. STAT is mentioned in a custom note.";
  expect(formatNotificationMessage({ message }, intlFor("es"))).toBe(message);
  expect(formatNotificationMessage({}, intlFor("es"))).toBe("");
});

test("notification dates and times use the reader's locale and accept both API timestamp representations", () => {
  const timestamp = 1796320620;
  const date = new Date(timestamp * 1000);
  for (const locale of ["es", "en"]) {
    const intl = intlFor(locale);
    const expected = `${intl.formatTime(date, { hour: "2-digit", minute: "2-digit" })}; ${intl.formatDate(date)}`;
    expect(formatNotificationTimestamp(timestamp, intl)).toBe(expected);
    expect(formatNotificationTimestamp(date.toISOString(), intl)).toBe(
      expected,
    );
  }
  expect(formatNotificationTimestamp(null, intlFor("es"))).toBe("");
  expect(formatNotificationTimestamp("invalid", intlFor("es"))).toBe("");
});
