import { Component, computed, inject, input } from "@angular/core";
import { toSignal } from "@angular/core/rxjs-interop";
import { NavigationEnd, Router, RouterLink } from "@angular/router";
import { TranslocoDirective } from "@jsverse/transloco";
import { filter, map } from "rxjs";

import { CONTACT, LEGAL_PAGES } from "../legal/legal-pages";
import type { Organization } from "../shared/organization";
import { fullName, SOCIAL_SITES } from "../shared/organization";
import { releaseNotes, VersionService } from "../shared/version";

/** The organisation's name and social links, then three lines: the credit, help, reporting a bug and the legal pages, then GitHub, contact and the version running. */
@Component({
  imports: [RouterLink, TranslocoDirective],
  selector: "app-site-footer",
  styleUrl: "./site-footer.css",
  templateUrl: "./site-footer.html",
})
export class SiteFooter {
  readonly organization = input<Organization | null>(null);

  protected readonly fullName = fullName;

  /** The organisation's social links that are set, in the usual order. */
  protected readonly links = computed(() => {
    const links = this.organization()?.socialLinks;

    return SOCIAL_SITES.flatMap((site) => {
      const address = links?.[site];

      return address ? [{ address, site }] : [];
    });
  });
  /** The version running, linked to its release notes when it's a release. */
  protected readonly version = inject(VersionService).version;
  protected readonly releaseNotes = releaseNotes;

  readonly #router = inject(Router);
  /** The page on screen, which a bug report says it's about. */
  readonly #here = toSignal(
    this.#router.events.pipe(
      filter((event) => event instanceof NavigationEnd),
      map((event) => event.urlAfterRedirects)
    ),
    { initialValue: this.#router.url }
  );
  /** Report a bug, saying from which page; nothing more when it's already open. */
  protected readonly reportFrom = computed(() => {
    const here = this.#here();

    return here.startsWith("/report-a-bug") ? {} : { from: here };
  });

  protected readonly contact = CONTACT;
  protected readonly legalPages = LEGAL_PAGES;
}
