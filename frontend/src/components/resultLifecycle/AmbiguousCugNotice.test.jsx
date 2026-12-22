import React from "react";
import { render, screen, act, fireEvent } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import messages from "../../languages/es.json";
import AmbiguousCugNotice from "./AmbiguousCugNotice";

test("explains how to distinguish specimens after a reused CUG search", () => {
  render(
    <IntlProvider locale="es" messages={messages}>
      <AmbiguousCugNotice />
    </IntlProvider>,
  );
  act(() => window.dispatchEvent(new CustomEvent("openelis:ambiguous-cug")));
  expect(screen.getByText(messages["sample.cug.ambiguous"])).toBeVisible();
  fireEvent.click(screen.getByRole("button", { name: /cerrar/i }));
  expect(
    screen.getByText(messages["sample.cug.ambiguous"]).closest(".cds--modal"),
  ).not.toHaveClass("is-visible");
});
