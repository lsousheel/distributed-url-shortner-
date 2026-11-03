import {
  cleanup,
  fireEvent,
  render,
  screen,
  waitFor,
} from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import App from "./App";
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});
it("submits a relative API request and renders a real response", async () => {
  const fetchMock = vi
    .fn()
    .mockResolvedValue({
      ok: true,
      json: async () => ({
        code: "abcd1234",
        shortUrl: "http://localhost:8080/s/abcd1234",
        destinationUrl: "https://example.com",
        expiresAt: null,
      }),
    });
  vi.stubGlobal("fetch", fetchMock);
  render(<App />);
  fireEvent.change(screen.getByLabelText("Destination URL"), {
    target: { value: "https://example.com" },
  });
  fireEvent.click(screen.getByRole("button", { name: /Shorten link/ }));
  await screen.findByText("YOUR LINK IS READY");
  expect(fetchMock.mock.calls[0][0]).toBe("/api/urls");
  expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({
    destinationUrl: "https://example.com",
    expiresAt: null,
  });
});
it("shows Retry-After on a creation limit", async () => {
  vi.stubGlobal(
    "fetch",
    vi
      .fn()
      .mockResolvedValue({
        ok: false,
        status: 429,
        headers: new Headers({ "Retry-After": "42" }),
        json: async () => ({}),
      }),
  );
  render(<App />);
  fireEvent.change(screen.getByLabelText("Destination URL"), {
    target: { value: "https://example.com" },
  });
  fireEvent.click(screen.getByRole("button", { name: /Shorten link/ }));
  expect((await screen.findByRole("alert")).textContent).toContain(
    "42 seconds",
  );
});
it("rejects past custom expiration without calling backend", async () => {
  const fetchMock = vi.fn();
  vi.stubGlobal("fetch", fetchMock);
  render(<App />);
  fireEvent.change(screen.getByLabelText("Destination URL"), {
    target: { value: "https://example.com" },
  });
  fireEvent.change(screen.getByLabelText("Expires"), {
    target: { value: "custom" },
  });
  fireEvent.change(screen.getByLabelText("Custom expiration"), {
    target: { value: "2020-01-01T12:00" },
  });
  fireEvent.click(screen.getByRole("button", { name: /Shorten link/ }));
  await waitFor(() =>
    expect(screen.getByRole("alert").textContent).toContain("future"),
  );
  expect(fetchMock).not.toHaveBeenCalled();
});
it("changes the explicitly labeled simulation", () => {
  render(<App />);
  fireEvent.click(screen.getByRole("button", { name: "Expired link" }));
  expect(screen.getByText("410 · Gone")).toBeTruthy();
  expect(screen.getByText("Illustrative, not live telemetry")).toBeTruthy();
});
