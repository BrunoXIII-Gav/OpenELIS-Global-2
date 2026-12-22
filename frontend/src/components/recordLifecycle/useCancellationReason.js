import React, { useState, useCallback } from "react";
import { Modal, TextArea } from "@carbon/react";
import { useIntl } from "react-intl";

export default function useCancellationReason() {
  const intl = useIntl();
  const [pending, setPending] = useState(null);
  const [reason, setReason] = useState("");
  const requestCancellationReason = useCallback((callback) => {
    setReason("");
    setPending(() => callback);
  }, []);
  const cancellationReasonDialog = pending ? (
    <Modal
      open={!!pending}
      danger
      modalHeading={intl.formatMessage({
        id: "record.lifecycle.cancellationReason",
      })}
      primaryButtonText={intl.formatMessage({ id: "record.lifecycle.confirm" })}
      secondaryButtonText={intl.formatMessage({
        id: "record.lifecycle.cancel",
      })}
      primaryButtonDisabled={!reason.trim()}
      onRequestClose={() => setPending(null)}
      onRequestSubmit={() => {
        const action = pending;
        setPending(null);
        action?.(reason.trim());
      }}
      preventCloseOnClickOutside
    >
      <TextArea
        id="cancellation-reason"
        labelText={intl.formatMessage({ id: "record.lifecycle.reason" })}
        maxLength={2000}
        value={reason}
        onChange={(event) => setReason(event.target.value)}
      />
    </Modal>
  ) : null;
  return { requestCancellationReason, cancellationReasonDialog };
}
