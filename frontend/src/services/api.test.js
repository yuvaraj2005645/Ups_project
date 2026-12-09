import { describe, expect, it } from "vitest";
import { extractApiErrorMessage } from "./api";

describe("extractApiErrorMessage", () => {
  it("prefers structured backend error message", () => {
    const err = {
      code: "ERR_BAD_REQUEST",
      message: "Request failed with status code 422",
      response: { data: { message: "Invalid email or password" } },
    };
    expect(extractApiErrorMessage(err, "Fallback")).toBe("Invalid email or password");
  });

  it("translates Axios 30000ms timeout into a clear cold-start message", () => {
    const err = {
      code: "ECONNABORTED",
      message: "timeout of 30000ms exceeded",
    };
    const msg = extractApiErrorMessage(err, "Fallback");
    expect(msg).not.toContain("30000ms");
    expect(msg).toContain("waking up");
  });

  it("translates network error without response into an understandable message", () => {
    const err = {
      code: "ERR_NETWORK",
      message: "Network Error",
    };
    expect(extractApiErrorMessage(err, "Fallback")).toContain("Unable to reach the FleetOps server");
  });
});
