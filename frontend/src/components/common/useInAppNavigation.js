import { useCallback } from "react";
import { useHistory } from "react-router-dom";

export const isAppDestination = (href) =>
  typeof href === "string" &&
  /^\/(?!\/)/.test(href) &&
  !/^\/(?:api|rest|login|logout|saml2?|oauth2|saml-launch\.html)(?:[/?#]|$)/i.test(
    href,
  );

// Preserve browser behavior for external destinations, SSO and modified clicks.
export default function useInAppNavigation() {
  const history = useHistory();
  return useCallback(
    (href) => (event) => {
      if (
        !isAppDestination(href) ||
        event.defaultPrevented ||
        event.button !== 0 ||
        event.metaKey ||
        event.ctrlKey ||
        event.shiftKey ||
        event.altKey ||
        event.currentTarget?.target === "_blank" ||
        event.currentTarget?.hasAttribute("download")
      )
        return;
      event.preventDefault();
      history.push(href);
    },
    [history],
  );
}
