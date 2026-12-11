import { HttpsError } from "firebase-functions/v2/https";
import { DomainValidationError } from "../domain/finance";

export function toHttpsError(err: unknown): HttpsError {
  if (err instanceof HttpsError) {
    return err;
  }
  if (err instanceof DomainValidationError) {
    return new HttpsError("invalid-argument", err.message);
  }
  if (err instanceof Error) {
    return new HttpsError("internal", err.message);
  }
  return new HttpsError("internal", "Unexpected server error.");
}
