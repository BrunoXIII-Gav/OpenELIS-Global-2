// The notification table stores rendered text, including historical messages.
// Recognize the system templates, extracting only their variable data. Format
// them at render time so both saved and new notifications follow the reader's
// language, independently of the language used when they were created.
// Free-form messages sent by another user are kept verbatim.
const SYSTEM_MESSAGES = [
  {
    id: "notification.message.order.stat",
    patterns: [
      /^STAT priority Order with Lab Number (.+?) has been Created for Tests\s*:\s*([\s\S]*)$/i,
      /^Une commande STAT prioritaire avec le numéro de laboratoire (.+?) a été créée pour les tests\s*:\s*([\s\S]*)$/i,
    ],
    values: ([, labNumber, tests]) => ({ labNumber, tests }),
  },
  {
    id: "notification.message.result.stat",
    patterns: [
      /^STAT priority Test Results have been created for Tests\s*:\s*([\s\S]*)$/i,
      /^Les résultats des tests prioritaires STAT ont été créés pour les tests\s*:\s*([\s\S]*)$/i,
      // An older French catalogue accidentally reused the external-order key
      // for results, leaving a literal {0} before the appended list of tests.
      /^Une commande entrante avec l['’]?ID externe \{0\} a une priorité STAT\s*([\s\S]*)$/i,
    ],
    values: ([, tests]) => ({ tests }),
  },
  {
    id: "notification.message.eorder.stat",
    patterns: [
      /^Incoming Order with ExternalId (.+?) has STAT priority\s*$/i,
      /^Une commande entrante avec l['’]?ID externe (.+?) a une priorité STAT\s*$/i,
    ],
    values: ([, externalId]) => ({ externalId }),
  },
  {
    id: "notification.message.password.expiring",
    patterns: [
      /^Your password will expire in (\d+) day\(s\)\. Please update it soon\.$/,
    ],
    values: ([, days]) => ({ days: Number(days) }),
  },
];

export const formatNotificationMessage = (notification, intl) => {
  const message = notification?.message || "";
  for (const template of SYSTEM_MESSAGES) {
    for (const pattern of template.patterns) {
      const match = pattern.exec(message);
      if (match) {
        return intl.formatMessage({ id: template.id }, template.values(match));
      }
    }
  }
  return message;
};

export const formatNotificationTimestamp = (timestamp, intl) => {
  if (timestamp == null || timestamp === "") return "";
  const date = new Date(
    typeof timestamp === "number" ? timestamp * 1000 : timestamp,
  );
  if (Number.isNaN(date.getTime())) return "";
  return `${intl.formatTime(date, { hour: "2-digit", minute: "2-digit" })}; ${intl.formatDate(date)}`;
};
