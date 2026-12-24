import { useEffect, useState } from "react";
import { dictApi } from "../api";
import { useI18n } from "../i18n";
import { useNotification } from "./components/Notification";

/**
 * Enumeration dictionary values of one value domain.
 *
 * <p>The value sets are owned by the backend (GET /api/dicts/{enumName}); the console filter dropdowns read them
 * from here instead of keeping their own copy. The values are cached per domain for the session, so several pages
 * asking for the same domain share one request.</p>
 *
 * <p>A failed load is reported to the user (the notification centre) instead of silently leaving the dropdown
 * empty; the returned list stays empty so the caller renders no option for a domain that could not be read.</p>
 *
 * @param domain the dictionary name (for example {@code protocol})
 * @returns the contract values of the domain, in the order the backend returns them
 */
export type DictOption = { value: string; label: string };

const cache = new Map<string, string[]>();
const pending = new Map<string, Promise<string[]>>();

export function useDictValues(domain: string): string[] {
  const [values, setValues] = useState<string[]>(() => cache.get(domain) ?? []);
  const { notifyError } = useNotification();
  const { t } = useI18n();

  useEffect(() => {
    const cached = cache.get(domain);
    if (cached) {
      setValues(cached);
      return;
    }
    let active = true;
    let request = pending.get(domain);
    if (!request) {
      // The call is wrapped so that a synchronous failure (for example a missing client in a test double)
      // becomes a rejection instead of escaping the effect.
      request = Promise.resolve()
        .then(() => dictApi.get(domain))
        .then((page) => page.options.map((item) => item.value))
        .catch((error) => {
          notifyError(error instanceof Error ? error.message : t("Request failed"));
          return [] as string[];
        });
      pending.set(domain, request);
    }
    request.then((loaded) => {
      cache.set(domain, loaded);
      if (active) setValues(loaded);
    });
    return () => {
      active = false;
    };
  }, [domain, notifyError, t]);

  return values;
}

const optionsCache = new Map<string, DictOption[]>();
const optionsPending = new Map<string, Promise<DictOption[]>>();

/**
 * Enumeration dictionary options (value + localized label) of one domain.
 *
 * <p>Same session cache as {@link useDictValues}; used where the backend label is shown directly,
 * for example the audit event catalogue whose bilingual wording lives in the backend message
 * bundles instead of the console i18n map.</p>
 */
export function useDictOptions(domain: string, scope?: string): DictOption[] {
  const cacheKey = scope ? `${domain}:${scope}` : domain;
  const [options, setOptions] = useState<DictOption[]>(() => optionsCache.get(cacheKey) ?? []);
  const { notifyError } = useNotification();
  const { t } = useI18n();

  useEffect(() => {
    const cached = optionsCache.get(cacheKey);
    if (cached) {
      setOptions(cached);
      return;
    }
    let active = true;
    let request = optionsPending.get(domain);
    if (!request) {
      request = Promise.resolve()
        .then(() => dictApi.get(domain, scope ? { scope } : undefined))
        .then((page) => page.options.map((item) => ({ value: item.value, label: item.label })))
        .catch((error) => {
          notifyError(error instanceof Error ? error.message : t("Request failed"));
          return [] as DictOption[];
        });
      optionsPending.set(domain, request);
    }
    request.then((loaded) => {
      optionsCache.set(domain, loaded);
      if (active) setOptions(loaded);
    });
    return () => {
      active = false;
    };
  }, [domain, notifyError, t]);

  return options;
}
