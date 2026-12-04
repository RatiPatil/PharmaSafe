import { useCallback, useRef } from "react";
import { apiRequest } from "../config/api";

/** Component-local accounting; no authenticated data cache or cross-user sharing. */
export function useWorkspaceReads() {
  const pending = useRef(0);
  const read = useCallback(
    <T>(path: string, signal: AbortSignal): Promise<T> => {
      pending.current += 1;
      return apiRequest<T>(path, "GET", undefined, signal).finally(() => {
        pending.current -= 1;
      });
    },
    [],
  );
  return { read, pending };
}
