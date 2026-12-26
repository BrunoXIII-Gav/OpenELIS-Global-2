import React, { useEffect, useState, useCallback } from "react";
import {
  Button,
  Modal,
  TextArea,
  Checkbox,
  InlineNotification,
  Table,
  TableHead,
  TableHeader,
  TableBody,
  TableRow,
  TableCell,
} from "@carbon/react";
import { useIntl } from "react-intl";
import { lifecycleGet, lifecyclePost } from "./lifecycleApi";
import { ScopeSummary } from "./RecordLifecycleActions";

export default function DeletionFollowUp({ revision = 0 }) {
  const intl = useIntl();
  const t = (id) => intl.formatMessage({ id });
  const [rows, setRows] = useState([]);
  const [selection, setSelection] = useState(null);
  const [reason, setReason] = useState("");
  const [confirmed, setConfirmed] = useState(false);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const load = useCallback(
    () =>
      lifecycleGet("/access")
        .then((access) => {
          if (access.followUpDeletions)
            return lifecycleGet("/follow-up", {
              suppressAccessDeniedDialog: true,
            }).then(setRows);
        })
        .catch(() => setRows([])),
    [],
  );
  useEffect(() => {
    load();
  }, [load, revision]); // No polling of sensitive administrative data.
  const open = (row, action) => {
    setSelection({ row, action });
    setReason("");
    setConfirmed(false);
    setError("");
  };
  const submit = async () => {
    setBusy(true);
    setError("");
    try {
      await lifecyclePost(
        `/follow-up/${selection.row.id}/${selection.action}`,
        {
          reason,
          confirmed,
          fingerprint: selection.row.fingerprint,
        },
      );
      setSelection(null);
      await load();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };
  if (!rows.length) return null;
  return (
    <>
      <h3>{t("record.lifecycle.externalFollowUp")}</h3>
      <Button kind="ghost" size="sm" onClick={load}>
        {t("record.lifecycle.refresh")}
      </Button>
      <Table>
        <TableHead>
          <TableRow>
            {["target", "reason", "status", "actions"].map((key) => (
              <TableHeader key={key}>
                {t(`record.lifecycle.${key}`)}
              </TableHeader>
            ))}
          </TableRow>
        </TableHead>
        <TableBody>
          {rows.map((row) => (
            <TableRow key={row.id}>
              <TableCell>{row.targetId}</TableCell>
              <TableCell>{row.reason}</TableCell>
              <TableCell>
                {t(`record.lifecycle.status.${row.status}`)}
              </TableCell>
              <TableCell>
                {[["canResolve", "resolve"]].map(
                  ([flag, action]) =>
                    row[flag] && (
                      <Button
                        key={action}
                        kind="danger--tertiary"
                        size="sm"
                        onClick={() => open(row, action)}
                      >
                        {t(`record.lifecycle.${action}`)}
                      </Button>
                    ),
                )}
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
      <Modal
        open={!!selection}
        danger
        modalHeading={t(
          `record.lifecycle.${selection?.action || "externalFollowUp"}`,
        )}
        primaryButtonText={t("record.lifecycle.confirm")}
        secondaryButtonText={t("record.lifecycle.cancel")}
        onRequestClose={() => {
          if (!busy) setSelection(null);
        }}
        onRequestSubmit={submit}
        primaryButtonDisabled={busy || !confirmed || !reason.trim()}
        preventCloseOnClickOutside
      >
        {selection && (
          <>
            <p>{selection.row.reason}</p>
            <ScopeSummary counts={selection.row.counts} />
            {selection.row.externalTasks?.length > 0 && (
              <p>{t("record.lifecycle.externalCopiesReview")}</p>
            )}
            <ul>
              {(selection.row.externalTasks || [])
                .filter((task) => task.startsWith("FHIR "))
                .map((task) => (
                  <li key={task}>{task}</li>
                ))}
            </ul>
            {selection.action === "resolve" && (
              <p>{t("record.lifecycle.externalResolutionInstructions")}</p>
            )}
            <TextArea
              id="suppression-action-reason"
              labelText={t("record.lifecycle.reason")}
              maxLength={2000}
              value={reason}
              onChange={(e) => setReason(e.target.value)}
            />
            <Checkbox
              id="suppression-reviewed"
              labelText={t("record.lifecycle.reviewed")}
              checked={confirmed}
              onChange={(_, { checked }) => setConfirmed(checked)}
            />
            {error && (
              <InlineNotification
                kind="error"
                title={intl.formatMessage({
                  id: error,
                  defaultMessage: t("record.lifecycle.unavailable"),
                })}
                hideCloseButton
              />
            )}
          </>
        )}
      </Modal>
    </>
  );
}
