import React from "react";
import { render, fireEvent } from "@testing-library/react";
import { IntlProvider } from "react-intl";
import { Router } from "react-router-dom";
import { createMemoryHistory } from "history";
import PageBreadCrumb from "./PageBreadCrumb";
import messages from "../../languages/en.json";
it("navigates internal breadcrumbs without replacing the document", () => {
  const history = createMemoryHistory({
    initialEntries: ["/SampleManagement"],
  });
  const page = render(
    <IntlProvider locale="en" messages={messages}>
      <Router history={history}>
        <PageBreadCrumb
          breadcrumbs={[
            { label: "home.label", link: "/Dashboard" },
            { label: "menu.genericSample" },
          ]}
        />
      </Router>
    </IntlProvider>,
  );
  const link = page.container.querySelector('a[href="/Dashboard"]');
  expect(link).toBeTruthy();
  expect(fireEvent.click(link)).toBe(false);
  expect(history.location.pathname).toBe("/Dashboard");
});
