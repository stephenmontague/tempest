/**
 * Turns whatever a server action caught into a message the UI can show.
 *
 * A thrown `Error` carries its own message (for example the error body from tempest-api or the Temporal client). Anything else
 * that was thrown has no useful message, so the action's own fallback text is used instead.
 */
export function messageFromError(error: unknown, fallbackMessage: string): string {
  if (error instanceof Error) {
    return error.message;
  }

  return fallbackMessage;
}
