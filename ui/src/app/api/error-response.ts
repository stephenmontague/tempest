import { NextResponse } from "next/server";
import { ServiceClientError } from "@/services/base-client";

/**
 * Turns an error thrown while calling tempest-api into a JSON error response.
 *
 * A ServiceClientError already carries the status and message tempest-api sent back, so it is passed straight through to the
 * caller. Anything else is unexpected: it is logged and reported as a 500 with the given message.
 */
export function serviceErrorResponse(error: unknown, logMessage: string, failureMessage: string) {
  if (error instanceof ServiceClientError) {
    return NextResponse.json({ error: error.error, message: error.message }, { status: error.status });
  }

  console.error(logMessage, error);

  return NextResponse.json({ error: "Internal Server Error", message: failureMessage }, { status: 500 });
}
