import { provideHttpClient } from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { afterEach, beforeEach, describe, expect, it } from "vitest";

import { releaseNotes, VersionService } from "./version";

describe("the version running", () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
  });

  it("asks the server once", () => {
    const service = TestBed.inject(VersionService);

    expect(service.version()).toBeNull();

    http
      .expectOne("/api/version")
      .flush({ builtAt: "2026-12-02T09:30:00Z", version: "1.0.2" });

    expect(service.version()).toBe("1.0.2");
  });

  it("shows nothing when the build doesn't know its version", () => {
    const service = TestBed.inject(VersionService);

    http.expectOne("/api/version").flush({ builtAt: null, version: "unknown" });

    expect(service.version()).toBeNull();
  });

  it("shows nothing when the server doesn't answer", () => {
    const service = TestBed.inject(VersionService);

    http
      .expectOne("/api/version")
      .flush(null, { status: 503, statusText: "Service Unavailable" });

    expect(service.version()).toBeNull();
  });

  it("links only a release to its notes", () => {
    expect(releaseNotes("1.0.2")).toBe(
      "https://github.com/irmahs-labs/tournament-leaderboard/releases/tag/v1.0.2"
    );
    expect(releaseNotes("0.0.0-SNAPSHOT")).toBeNull();
  });
});
