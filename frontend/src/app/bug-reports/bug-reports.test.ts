import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { RouterTestingHarness } from "@angular/router/testing";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import type { Me } from "../shared/session";
import { SessionService } from "../shared/session";
import { ME, rendered, testProviders, text, texts } from "../testing";
import type { BugReport } from "./api";
import { reportedPage } from "./api";

const SEND = "/api/bug-reports";
const LIST = "/api/platform/bug-reports";

const REPORTS: BugReport[] = [
  {
    browser: "Firefox/140",
    createdAt: "2026-12-02T18:00:00Z",
    email: "player@example.com",
    id: 7,
    message: "The results page is empty",
    name: "Player",
    page: "/org/alsace-arena/matches",
    version: "1.1.0",
  },
  {
    browser: null,
    createdAt: "2026-12-01T18:00:00Z",
    email: null,
    id: 3,
    message: "Old one",
    name: null,
    // As an earlier version kept it: only an address on this site is a link.
    page: "//evil.example",
    version: null,
  },
];

describe("the page a report is about", () => {
  it.each(["/", "/org/alsace-arena", "/org/alsace-arena/matches?season=8#m2"])(
    "is an address on this site: %s",
    (page) => {
      expect(reportedPage(page)).toBe(page);
    }
  );

  it.each([
    "https://evil.example",
    "//evil.example",
    "/\\evil.example",
    "/\t/evil.example",
    null,
  ])("is nothing for anything else: %j", (page) => {
    expect(reportedPage(page)).toBeNull();
  });

  it("is cut when it's very long", () => {
    expect(reportedPage(`/${"a".repeat(400)}`)).toHaveLength(300);
  });
});

describe("bug reports", () => {
  let http: HttpTestingController;

  const signIn = async (me: Me | null): Promise<void> => {
    const loading = TestBed.inject(SessionService).load();
    const request = http.expectOne("/api/me");

    if (me) {
      request.flush(me);
    } else {
      request.flush(null, { status: 401, statusText: "Unauthorized" });
    }

    await loading;
  };

  beforeEach(() => {
    localStorage.setItem("lang", "en");
    TestBed.configureTestingModule({ providers: testProviders() });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
    vi.restoreAllMocks();
  });

  it("sends what went wrong with the page it happened on", async () => {
    await signIn(ME);

    const harness = await RouterTestingHarness.create(
      "/report-a-bug?from=%2Forg%2Falsace-arena%2Fmatches"
    );

    const page = rendered(harness);

    expect(text(page.querySelector("h1"))).toBe("Report a bug");
    expect(text(page.querySelector(".block .small"))).toContain(
      "/org/alsace-arena/matches"
    );

    const message = page.querySelector<HTMLTextAreaElement>("textarea");

    if (message) {
      message.value = "The results page is empty";
    }

    page.querySelector<HTMLButtonElement>(".block .button")?.click();

    const request = http.expectOne(SEND);
    expect(request.request.body).toStrictEqual({
      message: "The results page is empty",
      page: "/org/alsace-arena/matches",
    });
    request.flush(null, { status: 204, statusText: "No Content" });
    await vi.waitFor(() => {
      harness.detectChanges();
      expect(text(page.querySelector(".status"))).toBe(
        "Thanks! Your report is sent."
      );
    });
    expect(page.querySelector("textarea")).toBeNull();
    expect(page.querySelector("a.button")?.getAttribute("href")).toBe(
      "/org/alsace-arena/matches"
    );
  });

  it("asks for a message, and says when there were too many", async () => {
    await signIn(ME);
    const harness = await RouterTestingHarness.create("/report-a-bug");
    const page = rendered(harness);
    const send = page.querySelector<HTMLButtonElement>(".block .button");

    send?.click();
    harness.detectChanges();
    expect(text(page.querySelector(".status"))).toBe(
      "Say what went wrong first."
    );

    const message = page.querySelector<HTMLTextAreaElement>("textarea");

    if (message) {
      message.value = "Broken";
    }

    send?.click();
    const request = http.expectOne(SEND);
    expect(request.request.body).toStrictEqual({
      message: "Broken",
      page: null,
    });
    request.flush(null, { status: 429, statusText: "Too Many Requests" });
    await vi.waitFor(() => {
      harness.detectChanges();
      expect(text(page.querySelector(".status"))).toBe(
        "You've sent 5 reports this hour. Try again later."
      );
    });
    expect(page.querySelector("textarea")).not.toBeNull();
  });

  it("sends anyone signed out to sign in first", async () => {
    await signIn(null);
    const harness = await RouterTestingHarness.create("/report-a-bug");

    expect(text(rendered(harness).querySelector("h1"))).not.toBe(
      "Report a bug"
    );
  });

  it("lists them for the platform admin, who deletes one once dealt with", async () => {
    await signIn({ ...ME, platformAdmin: true });
    const harness = await RouterTestingHarness.create("/platform/bug-reports");
    await vi.waitFor(() => {
      harness.detectChanges();
      http.expectOne(LIST).flush(REPORTS);
    });
    harness.detectChanges();
    const page = rendered(harness);

    expect(texts(page, ".message")).toStrictEqual([
      "The results page is empty",
      "Old one",
    ]);
    expect(texts(page, ".head strong")).toStrictEqual([
      "Player",
      "Deleted account",
    ]);
    expect(texts(page, ".report:first-child dd")).toStrictEqual([
      "/org/alsace-arena/matches",
      "1.1.0",
      "Firefox/140",
    ]);
    const confirm = vi.spyOn(globalThis, "confirm").mockReturnValue(true);
    page.querySelector<HTMLButtonElement>(".report .danger")?.click();
    await vi.waitFor(() =>
      http
        .expectOne(`${LIST}/7`)
        .flush(null, { status: 204, statusText: "No Content" })
    );
    expect(confirm).toHaveBeenCalledOnce();
    await vi.waitFor(() => http.expectOne(LIST).flush(REPORTS.slice(1)));
    await vi.waitFor(() => {
      harness.detectChanges();
      expect(text(page.querySelector(".status"))).toBe(
        "The report is deleted."
      );
    });
  });

  it("links a report's page only when it's on this site", async () => {
    await signIn({ ...ME, platformAdmin: true });
    const harness = await RouterTestingHarness.create("/platform/bug-reports");
    await vi.waitFor(() => {
      harness.detectChanges();
      http.expectOne(LIST).flush(REPORTS);
    });
    harness.detectChanges();
    const page = rendered(harness);

    expect(texts(page, ".report:last-child dd")).toStrictEqual([
      "//evil.example",
      "–",
      "–",
    ]);
    expect(texts(page, "dd a")).toStrictEqual(["/org/alsace-arena/matches"]);
  });

  it("is Not found for anyone but the platform admin", async () => {
    await signIn(ME);
    const harness = await RouterTestingHarness.create("/platform/bug-reports");

    expect(text(rendered(harness).querySelector("h1"))).not.toBe("Bug reports");
  });
});
