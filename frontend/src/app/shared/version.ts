import { HttpClient } from "@angular/common/http";
import { Injectable, inject, signal } from "@angular/core";
import { catchError, map, of } from "rxjs";

/** What `GET /api/version` answers: the deployed build. */
interface VersionInfo {
  version: string;
  builtAt: string | null;
}

/** A released version, as release-please tags it (`vX.Y.Z`): only those have release notes. */
const RELEASE = /^\d+\.\d+\.\d+$/u;

/** The address of a version's release notes on GitHub; nothing for a local or unknown build. */
export const releaseNotes = (version: string): string | null =>
  RELEASE.test(version)
    ? `https://github.com/irmahs-labs/tournament-leaderboard/releases/tag/v${version}`
    : null;

/** Which version of the app is running, asked once from the server, for the footer. */
@Injectable({ providedIn: "root" })
export class VersionService {
  readonly #version = signal<string | null>(null);

  /** The deployed version, such as 1.0.1; nothing until known, or when the server doesn't say. */
  readonly version = this.#version.asReadonly();

  constructor() {
    inject(HttpClient)
      .get<VersionInfo>("/api/version")
      .pipe(
        map((info) => (info.version === "unknown" ? null : info.version)),
        catchError(() => of(null))
      )
      .subscribe((version) => this.#version.set(version));
  }
}
