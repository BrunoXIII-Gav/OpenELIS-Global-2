import React, { useEffect, useState } from "react";
import {
  Button,
  Modal,
  TextArea,
  Checkbox,
  InlineNotification,
  UnorderedList,
  ListItem,
  Stack,
} from "@carbon/react";
import { useIntl } from "react-intl";
import { lifecycleGet, lifecyclePost } from "./lifecycleApi";

export function ScopeSummary({ counts = {} }) {
  const intl = useIntl();
  return (
    <UnorderedList>
      {Object.entries(counts).map(([entity, count]) => (
        <ListItem key={entity}>
          {intl.formatMessage({
            id: `record.lifecycle.entity.${entity}`,
            defaultMessage: entity,
          })}
          : {intl.formatNumber(count)}
        </ListItem>
      ))}
    </UnorderedList>
  );
}
export default function RecordLifecycleActions({
  targetType,
  targetId,
  onChanged,
  buttonSize = "sm",
  buttonClassName,
}) {
  const intl = useIntl();
  const t = (id) => intl.formatMessage({ id });
  const [access, setAccess] = useState({});
  const [preview, setPreview] = useState(null);
  const [mode, setMode] = useState(null);
  const [reason, setReason] = useState("");
  const [confirmed, setConfirmed] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  useEffect(() => {
    let current = true;
    lifecycleGet("/access")
      .then((a) => {
        if (current) setAccess(a);
      })
      .catch(() => setAccess({}));
    return () => {
      current = false;
    };
  }, []);
  useEffect(() => {
    setMode(null);
    setPreview(null);
    setError("");
    setSuccess("");
  }, [targetType, targetId]);
  const isUser = targetType === "user";
  const canDelete = isUser ? access.deleteUser : access.deletePatient;
  const open = async (action) => {
    setReason("");
    setConfirmed(false);
    setError("");
    setSuccess("");
    setPreview(null);
    setBusy(true);
    setMode(action);
    try {
      setPreview(await lifecycleGet(`/${targetType}/${targetId}/preview`));
    } catch (e) {
      setError(
        e.message === "record.lifecycle.unavailable"
          ? "record.lifecycle.previewUnavailable"
          : e.message,
      );
    } finally {
      setBusy(false);
    }
  };
  const submit = async () => {
    setBusy(true);
    setError("");
    try {
      await lifecyclePost(
        `/${targetType}/${targetId}/${mode === "deactivate" ? "deactivate" : "delete"}`,
        { reason, confirmed, fingerprint: preview.fingerprint },
      );
      setMode(null);
      setSuccess("record.lifecycle.success");
      onChanged?.({ deleted: mode === "delete" });
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };
  if (!targetId || (!canDelete && !(isUser && access.deactivateUser)))
    return null;
  const blocked =
    mode === "delete"
      ? preview?.blockers?.length > 0 || !preview?.canDelete
      : !preview?.canDeactivate;
  const deactivationBlockedReason =
    mode === "deactivate" && preview && !preview.canDeactivate
      ? preview.blockers?.includes("record.lifecycle.protectedUser")
        ? "record.lifecycle.protectedUser"
        : "record.lifecycle.forbidden"
      : null;
  return (
    <Stack gap={4}>
      <Stack orientation="horizontal" gap={4}>
        {isUser && access.deactivateUser && (
          <Button
            kind="secondary"
            size={buttonSize}
            className={buttonClassName}
            onClick={() => open("deactivate")}
          >
            {t("record.lifecycle.deactivate")}
          </Button>
        )}
        {canDelete && (
          <Button
            kind="danger--tertiary"
            size={buttonSize}
            className={buttonClassName}
            onClick={() => open("delete")}
          >
            {t("record.lifecycle.delete")}
          </Button>
        )}
      </Stack>
      {success && (
        <InlineNotification kind="success" title={t(success)} hideCloseButton />
      )}
      <Modal
        open={!!mode}
        danger={mode === "delete"}
        modalHeading={t(
          mode === "deactivate"
            ? "record.lifecycle.deactivate"
            : "record.lifecycle.delete",
        )}
        primaryButtonText={t("record.lifecycle.confirm")}
        secondaryButtonText={t("record.lifecycle.cancel")}
        onRequestClose={() => {
          if (!busy) setMode(null);
        }}
        onRequestSubmit={submit}
        primaryButtonDisabled={
          busy || !preview || blocked || !reason.trim() || !confirmed
        }
        preventCloseOnClickOutside
      >
        <p>
          {t(
            mode === "deactivate"
              ? "record.lifecycle.deactivationInfo"
              : "record.lifecycle.irreversible",
          )}
        </p>
        {deactivationBlockedReason && (
          <InlineNotification
            kind="warning"
            title={t(deactivationBlockedReason)}
            hideCloseButton
          />
        )}
        {preview && mode === "delete" && (
          <>
            <ScopeSummary counts={preview.counts} />
            {(preview.blockers || []).map((blocker, index) => (
              <p key={index}>
                {t("record.lifecycle.blocker")}:{" "}
                {blocker.startsWith("record.lifecycle.")
                  ? intl.formatMessage({ id: blocker.split(":")[0] })
                  : blocker}
              </p>
            ))}
            {targetType === "patient" && (
              <p>{t("record.lifecycle.externalCopiesReview")}</p>
            )}
          </>
        )}
        <TextArea
          id={`lifecycle-reason-${targetType}-${targetId}`}
          labelText={t("record.lifecycle.reason")}
          value={reason}
          maxLength={2000}
          onChange={(e) => setReason(e.target.value)}
        />
        <Checkbox
          id={`lifecycle-confirm-${targetType}-${targetId}`}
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
      </Modal>
    </Stack>
  );
}
