import React, { useEffect, useState } from "react";
import { useIntl } from "react-intl";
import {
  Button,
  Checkbox,
  InlineLoading,
  InlineNotification,
  ListItem,
  Modal,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableHeader,
  TableRow,
  Tag,
  TextArea,
  UnorderedList,
} from "@carbon/react";
import {
  getFromOpenElisServer,
  postToOpenElisServerFullResponse,
} from "../utils/Utils";
export default function SampleVoidDialog({
  patientId,
  record,
  onClose,
  onVoided,
  scope = "sample",
}) {
  const intl = useIntl();
  const t = (id, values) => intl.formatMessage({ id }, values);
  const isOrder = scope === "order";
  const label = (key) => t(`${isOrder ? "order" : "sample"}.lifecycle.${key}`);
  const [preview, setPreview] = useState(null),
    [loading, setLoading] = useState(true),
    [error, setError] = useState(""),
    [reason, setReason] = useState(""),
    [confirmed, setConfirmed] = useState(false),
    [busy, setBusy] = useState(false),
    [revision, setRevision] = useState(0);
  const endpoint = `/rest/patient-history/${encodeURIComponent(patientId)}/${isOrder ? "orders" : "samples"}/lifecycle/${encodeURIComponent(isOrder ? record.sampleId : record.sampleItemId)}`;
  const stale = [
    "sample.lifecycle.stalePreview",
    "order.lifecycle.stalePreview",
  ].includes(error);
  useEffect(() => {
    let current = true;
    const controller = new AbortController();
    setLoading(true);
    setPreview(null);
    getFromOpenElisServer(
      `${endpoint}/preview`,
      (body) => {
        if (!current) return;
        setLoading(false);
        if (body && Array.isArray(body.samples) && Array.isArray(body.tests))
          setPreview(body);
        else setError("record.lifecycle.unavailable");
      },
      controller.signal,
    );
    return () => {
      current = false;
      controller.abort();
    };
  }, [endpoint, revision]);
  const permitted = preview?.canVoid === true && !!preview.fingerprint;
  const submit = () => {
    if (!permitted || loading || busy || !reason.trim() || !confirmed || stale)
      return;
    setBusy(true);
    setError("");
    postToOpenElisServerFullResponse(
      `${endpoint}/void`,
      JSON.stringify({
        reason: reason.trim(),
        confirmed: true,
        fingerprint: preview.fingerprint,
      }),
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
          /* Keep the generic message for network errors. */
        }
        setBusy(false);
        setError(message);
        if (
          [
            "sample.lifecycle.stalePreview",
            "order.lifecycle.stalePreview",
          ].includes(message)
        )
          setConfirmed(false);
      },
    );
  };
  return (
    <Modal
      open
      danger
      modalHeading={label("void")}
      modalLabel={
        isOrder ? record.accessionNumber : record.sampleItemExternalId
      }
      primaryButtonText={label("void")}
      secondaryButtonText={t("button.cancel")}
      primaryButtonDisabled={
        !permitted || loading || busy || !reason.trim() || !confirmed || stale
      }
      onRequestClose={() => {
        if (!busy) onClose();
      }}
      onRequestSubmit={submit}
    >
      <p>{label("explanation")}</p>
      {loading && <InlineLoading description={t("sample.lifecycle.loading")} />}
      {error && (
        <InlineNotification
          kind="error"
          lowContrast
          hideCloseButton
          title={t(error)}
        />
      )}
      {(preview?.blockers || []).map((blocker) => (
        <InlineNotification
          key={blocker}
          kind="error"
          lowContrast
          hideCloseButton
          title={t(blocker)}
        />
      ))}
      {stale && (
        <Button
          kind="tertiary"
          size="sm"
          onClick={() => {
            setError("");
            setRevision((n) => n + 1);
          }}
        >
          {t("sample.lifecycle.refresh")}
        </Button>
      )}
      {preview?.samples?.length > 0 && (
        <TableContainer
          title={t("sample.lifecycle.samples", {
            count: preview.samples.length,
          })}
        >
          <Table size="sm">
            <TableHead>
              <TableRow>
                <TableHeader>
                  {t("sample.management.table.header.externalId")}
                </TableHeader>
                <TableHeader>
                  {t("patientHistory.table.accessionNumber")}
                </TableHeader>
              </TableRow>
            </TableHead>
            <TableBody>
              {preview.samples.map((sample) => (
                <TableRow key={sample.id}>
                  <TableCell>
                    {sample.sampleItemExternalId || sample.id}
                  </TableCell>
                  <TableCell>{sample.accessionNumber}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </TableContainer>
      )}
      {preview && (
        <>
          <p>{t("sample.lifecycle.tests", { count: preview.tests.length })}</p>
          <UnorderedList>
            {preview.tests.map((test) => (
              <ListItem key={test.analysisId}>
                {test.testName} · #{test.analysisId}{" "}
                <Tag type="gray" size="sm">
                  {t(
                    test.alreadyClosed
                      ? "sample.lifecycle.alreadyClosedTest"
                      : test.delivered
                        ? "sample.lifecycle.delivered"
                        : test.validated
                          ? "sample.lifecycle.validated"
                          : test.recorded
                            ? "sample.lifecycle.recorded"
                            : "sample.lifecycle.pending",
                  )}
                </Tag>
              </ListItem>
            ))}
          </UnorderedList>
        </>
      )}
      <TextArea
        id="sample-lifecycle-reason"
        labelText={t("record.lifecycle.reason")}
        maxLength={2000}
        value={reason}
        onChange={(event) => setReason(event.target.value)}
        disabled={busy || !permitted}
      />
      <Checkbox
        id="sample-lifecycle-confirm"
        labelText={label("confirm")}
        checked={confirmed}
        onChange={(_, data) => setConfirmed(data.checked)}
        disabled={busy || !permitted}
      />
    </Modal>
  );
}
