import { describe, expect, it } from "vitest";
import {
  diagnosticActionLabel,
  diagnosticText,
  endpointBody,
  payloadTemplate,
  routeSummary,
  routeTemplate,
  sceneBody,
} from "./protocolMapping";

describe("routeTemplate", () => {
  it("returns protocol-specific creation templates", () => {
    expect(routeTemplate("HTTP")).toEqual({ method: "GET", path: "/api/demo" });
    expect(routeTemplate("WEBSOCKET")).toEqual({ path: "/events" });
    expect(routeTemplate("SNMP")).toEqual({ pdu_type: "GET", oid: "1.3.6.1.2.1.1.1.0" });
    expect(routeTemplate("COAP")).toEqual({ method: "GET", path: "/sensors/temperature" });
    expect(routeTemplate("SMPP")).toEqual({ command_id: "submit_sm" });
    expect(routeTemplate("LDAP")).toEqual({ operation: "bind" });
    expect(routeTemplate("RADIUS")).toEqual({ code: "Access-Request" });
  });

  it("falls back to the Diameter template for unknown/empty protocols", () => {
    expect(routeTemplate("DIAMETER")).toEqual({ command_code: 272, application_id: 4 });
    expect(routeTemplate("MQTT")).toEqual({ command_code: 272, application_id: 4 });
    expect(routeTemplate("")).toEqual({ command_code: 272, application_id: 4 });
  });
});

describe("payloadTemplate", () => {
  it("returns protocol-specific response payload templates", () => {
    expect(payloadTemplate("HTTP")).toEqual({ status_code: 200, headers: { "Content-Type": "application/json" }, body: {} });
    expect(payloadTemplate("COAP")).toEqual({ status_code: 205, body: { value: 22.5 } });
    expect(payloadTemplate("WEBSOCKET")).toEqual({ payload: { event: "update" }, broadcast: false });
    expect(payloadTemplate("DIAMETER")).toEqual({ "Result-Code": 2001, avps: {} });
    expect(payloadTemplate("RADIUS")).toHaveProperty("code", "Access-Accept");
  });
});

describe("routeSummary", () => {
  it("summarizes routes per protocol", () => {
    expect(routeSummary("HTTP", { method: "POST", path: "/api/x" })).toBe("POST /api/x");
    expect(routeSummary("COAP", { method: "GET", path: "/sensors/1" })).toBe("GET /sensors/1");
    expect(routeSummary("WEBSOCKET", { path: "/events" })).toBe("WS /events");
    expect(routeSummary("SNMP", { pdu_type: "GETNEXT", oid: "1.3.6" })).toBe("GETNEXT 1.3.6");
    expect(routeSummary("SMPP", { command_id: "submit_sm" })).toBe("submit_sm");
    expect(routeSummary("LDAP", { operation: "search" })).toBe("search");
    expect(routeSummary("RADIUS", { code: "Access-Accept" })).toBe("Access-Accept");
    expect(routeSummary("DIAMETER", { command_code: 272, application_id: 4 })).toBe("cmd=272 app=4");
  });

  it("degrades gracefully for missing/malformed routes", () => {
    expect(routeSummary("HTTP", undefined)).toBe("");
    expect(routeSummary("HTTP", null)).toBe("");
    expect(routeSummary("HTTP", "not-an-object")).toBe("");
    expect(routeSummary("HTTP", [])).toBe("");
    expect(routeSummary("HTTP", { method: 42, path: "/x" })).toBe("/x");
    expect(routeSummary("SMPP", {})).toBe("");
  });
});

describe("endpointBody", () => {
  const base = {
    name: "  demo  ",
    route: { method: "GET", path: "/api/demo" },
    responseSchema: null,
    responseMode: "SCENE",
    scriptLanguage: null,
    scriptContent: null,
  };

  it("trims the name and pads HTTP request schema defaults", () => {
    const body = endpointBody({ ...base, requestSchema: null }, "HTTP");
    expect(body.name).toBe("demo");
    expect(body.requestSchema).toEqual({
      queryParams: [],
      headers: [],
      body: { type: "object", required: false, properties: [] },
    });
  });

  it("keeps declared HTTP schema fields and non-HTTP schemas as-is", () => {
    const schema = { queryParams: [{ name: "q" }], headers: [], body: { type: "object", required: true, properties: [{ name: "a" }] } };
    const body = endpointBody({ ...base, requestSchema: schema }, "HTTP");
    expect(body.requestSchema).toEqual(schema);
    const raw = { some: "structure" };
    expect(endpointBody({ ...base, requestSchema: raw }, "COAP").requestSchema).toEqual(raw);
    expect(endpointBody({ ...base, requestSchema: undefined }).requestSchema).toBeUndefined();
  });

  it("carries response handling fields through", () => {
    const body = endpointBody({ ...base, requestSchema: null, responseMode: "SCRIPT", scriptLanguage: "js", scriptContent: "return {}" });
    expect(body.responseMode).toBe("SCRIPT");
    expect(body.scriptLanguage).toBe("js");
    expect(body.scriptContent).toBe("return {}");
  });
});

describe("sceneBody", () => {
  it("collapses default scenes to an empty condition", () => {
    const body = sceneBody({ name: " d ", priority: 3, isDefault: true, condition: { headers: { a: "1" } }, responsePayload: { status_code: 200 } }, "HTTP");
    expect(body.name).toBe("d");
    expect(body.priority).toBe(3);
    expect(body.condition).toEqual({});
    expect(body.responsePayload).toEqual({ status_code: 200 });
  });

  it("normalizes HTTP condition buckets and coerces priority numbers", () => {
    const body = sceneBody({ name: "s", priority: "5", isDefault: false, condition: { extra: 1 }, responsePayload: {} }, "HTTP");
    expect(body.priority).toBe(5);
    expect(body.condition).toEqual({ extra: 1, query_params: {}, headers: {}, body: {} });
  });

  it("keeps non-HTTP conditions untouched and defaults priority to 0", () => {
    const condition = { oid: "1.3.6" };
    const body = sceneBody({ name: "s", isDefault: false, condition, responsePayload: {} }, "SNMP");
    expect(body.condition).toBe(condition);
    expect(body.priority).toBe(0);
  });

  it("survives null/undefined condition and payload", () => {
    const body = sceneBody({ name: "s", isDefault: false, condition: null, responsePayload: null });
    expect(body.condition).toBeNull();
    expect(body.responsePayload).toBeNull();
  });
});

describe("diagnosticText / diagnosticActionLabel", () => {
  it("maps known diagnostic codes to i18n keys", () => {
    expect(diagnosticText("NO_ENDPOINTS")).toBe("This server has no endpoints and cannot match requests.");
    expect(diagnosticText("COAP_ENDPOINT_CHANGES_REQUIRE_RESTART")).toContain("CoAP");
    expect(diagnosticActionLabel("ADD_SCENE")).toBe("Open endpoint");
    expect(diagnosticActionLabel("REVIEW_CONFIGURATION")).toBe("Review configuration");
  });

  it("passes unknown codes/actions through untouched", () => {
    expect(diagnosticText("SOMETHING_NEW")).toBe("SOMETHING_NEW");
    expect(diagnosticActionLabel("MYSTERY_ACTION")).toBe("MYSTERY_ACTION");
  });
});
