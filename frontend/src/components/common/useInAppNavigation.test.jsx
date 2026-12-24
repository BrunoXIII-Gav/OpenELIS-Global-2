import React from "react";
import { render, fireEvent } from "@testing-library/react";
import { Router } from "react-router-dom";
import { createMemoryHistory } from "history";
import useInAppNavigation from "./useInAppNavigation";
const Probe = ({ href, target }) => {
  const navigate = useInAppNavigation();
  return (
    <a href={href} target={target} onClick={navigate(href)}>
      Open
    </a>
  );
};
const show = (href, target) => {
  const history = createMemoryHistory({ initialEntries: ["/start"] });
  const page = render(
    <Router history={history}>
      <Probe href={href} target={target} />
    </Router>,
  );
  return { ...page, history };
};
it("routes an ordinary internal click without a document navigation", () => {
  const p = show("/MasterListsPage/TestAdd");
  expect(fireEvent.click(p.getByText("Open"))).toBe(false);
  expect(p.history.location.pathname).toBe("/MasterListsPage/TestAdd");
});
it.each([
  { ctrlKey: true },
  { metaKey: true },
  { shiftKey: true },
  { button: 1 },
])("preserves modified clicks %j", (options) => {
  const p = show("/SampleManagement");
  expect(fireEvent.click(p.getByText("Open"), options)).toBe(true);
  expect(p.history.location.pathname).toBe("/start");
});
it.each([
  "/saml-launch.html",
  "/api/OpenELIS-Global/LoginPage",
  "https://portal.example/",
  "//portal.example/",
])("leaves SSO and other document destinations to the browser: %s", (href) => {
  const p = show(href);
  expect(fireEvent.click(p.getByText("Open"))).toBe(true);
  expect(p.history.location.pathname).toBe("/start");
});
it("preserves explicit new tabs", () => {
  const p = show("/SampleManagement", "_blank");
  expect(fireEvent.click(p.getByText("Open"))).toBe(true);
  expect(p.history.location.pathname).toBe("/start");
});
