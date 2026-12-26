import React, { useState } from "react";
import { useIntl } from "react-intl";
import { Checkbox, InlineNotification, Modal, TextArea } from "@carbon/react";
import { postToOpenElisServerFullResponse } from "../utils/Utils";

export default function VoidResultDialog({
  patientId,
  record,
  onClose,
  onVoided,
}) {
  const intl = useIntl();
  const t = (id) => intl.formatMessage({ id });
  const [reason, setReason] = useState(""),
    [confirmed, setConfirmed] = useState(false),
    [busy, setBusy] = useState(false),
    [error, setError] = useState("");
  const submit = () => {
    if (busy || !confirmed || !reason.trim()) return;
    setBusy(true);
    setError("");
    postToOpenElisServerFullResponse(
      `/rest/patient-history/${encodeURIComponent(patientId)}/results/lifecycle/${encodeURIComponent(record.analysisId)}/void`,
      JSON.stringify({ reason: reason.trim(), confirmed: true }),
      async (response) => {
        if (response.ok) {
          onVoided();
          return;
        }
        let message = "record.lifecycle.unavailable";
        try {
          const body = await response.json();
          if (typeof body.error === "string") message = body.error;
        } catch (_) {
          /* Non-JSON failures use the generic message. */
        }
        setBusy(false);
        setError(message);
      },
    );
  };
  return (
    <Modal
      open
      danger
      modalHeading={t("result.lifecycle.void")}
      modalLabel={`${record.testName} · #${record.analysisId}`}
      primaryButtonText={t("result.lifecycle.void")}
      secondaryButtonText={t("button.cancel")}
      primaryButtonDisabled={busy || !confirmed || !reason.trim()}
      onRequestClose={() => {
        if (!busy) onClose();
      }}
      onRequestSubmit={submit}
    >
      {error && (
        <InlineNotification
          kind="error"
          title={t(error)}
          lowContrast
          hideCloseButton
        />
      )}
      <p>{t("result.lifecycle.voidExplanation")}</p>
      <TextArea
        id="result-lifecycle-reason"
        labelText={t("record.lifecycle.reason")}
        value={reason}
        maxLength={2000}
        onChange={(event) => setReason(event.target.value)}
        disabled={busy}
      />
      <Checkbox
        id="result-lifecycle-confirm"
        labelText={t("result.lifecycle.confirm")}
        checked={confirmed}
        onChange={(_, data) => setConfirmed(data.checked)}
        disabled={busy}
      />
    </Modal>
  );
}
