import React, { useEffect, useState } from "react";
import { Modal } from "@carbon/react";
import { useIntl } from "react-intl";

export default function AmbiguousCugNotice() {
  const intl = useIntl();
  const [open, setOpen] = useState(false);
  useEffect(() => {
    const show = () => setOpen(true);
    window.addEventListener("openelis:ambiguous-cug", show);
    return () => window.removeEventListener("openelis:ambiguous-cug", show);
  }, []);
  return (
    <Modal
      open={open}
      passiveModal
      closeButtonLabel={intl.formatMessage({
        id: "sample.cug.ambiguous.close",
      })}
      onRequestClose={() => setOpen(false)}
      modalHeading={intl.formatMessage({ id: "sample.cug.ambiguous.title" })}
    >
      <p>{intl.formatMessage({ id: "sample.cug.ambiguous" })}</p>
    </Modal>
  );
}
