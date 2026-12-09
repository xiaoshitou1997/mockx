import axios from "axios";
import { afterEach, describe, expect, it, vi } from "vitest";

const originalAdapter = axios.defaults.adapter;

afterEach(() => {
  axios.defaults.adapter = originalAdapter;
  vi.resetModules();
});

describe("API request errors", () => {
  it("reports timeouts while retaining the network error marker", async () => {
    axios.defaults.adapter = () => Promise.reject(Object.assign(new Error("timeout"), { code: "ECONNABORTED" }));
    const { dictApi } = await import("./api");
    const { setActiveLocale } = await import("./i18n");
    setActiveLocale("en");
    await expect(dictApi.get("protocol")).rejects.toMatchObject({
      message: "Request timed out. The operation may still be processing — confirm the result later.",
      networkError: true,
    });
  });
});
