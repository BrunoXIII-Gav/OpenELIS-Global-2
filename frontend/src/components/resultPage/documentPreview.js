import config from "../../config.json";

export const openDocumentFieldValue = (
  filePayload,
  { analysisId, fieldKey } = {},
) => {
  if (
    filePayload?.uploadToken ||
    (filePayload?.fileId && analysisId && fieldKey)
  ) {
    const path = filePayload.uploadToken
      ? `temp/${encodeURIComponent(filePayload.uploadToken)}`
      : `${encodeURIComponent(analysisId)}/${encodeURIComponent(fieldKey)}`;
    window.open(
      `${config.serverBaseUrl}/rest/test-additional-fields/files/${path}?download=false`,
      "_blank",
      "noopener,noreferrer",
    );
    return;
  }
  const content = String(filePayload?.base64Content || "").trim();
  if (!content) return;

  const binary = window.atob(content);
  const bytes = Uint8Array.from(binary, (character) => character.charCodeAt(0));
  const blob = new Blob([bytes], {
    type:
      String(filePayload?.fileType || "").trim() || "application/octet-stream",
  });
  const objectUrl = URL.createObjectURL(blob);
  try {
    window.open(objectUrl, "_blank", "noopener,noreferrer");
  } finally {
    window.setTimeout(() => URL.revokeObjectURL(objectUrl), 60_000);
  }
};
