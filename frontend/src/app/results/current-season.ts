import { httpResource } from "@angular/common/http";
import { computed, inject, Injectable, signal } from "@angular/core";
import type { ResolveFn } from "@angular/router";

import type { Organization } from "../shared/organization";
import type { Season } from "./api";

/**
 * The organisation on screen, its seasons, and the one picked in the header (`?season=` in the
 * address; the most recent one otherwise).
 */
@Injectable({ providedIn: "root" })
export class CurrentSeason {
  readonly #organization = signal<Organization | null>(null);
  readonly #requested = signal<number | null>(null);
  /** The organisation an address names, known before the organisation itself has loaded. */
  readonly #expected = signal<string | null>(null);
  /**
   * Only the slug, so that showing the same organisation again doesn't ask for its seasons; taken
   * from the address as soon as navigation starts, so the seasons load alongside the organisation.
   */
  readonly #slug = computed(
    () => this.#expected() ?? this.#organization()?.slug
  );
  /** Whether the organisation on screen is the one the seasons are for: not while switching. */
  readonly #current = computed(() => {
    const slug = this.#slug();

    return slug !== undefined && this.#organization()?.slug === slug;
  });
  readonly #list = httpResource<Season[]>(() => {
    const slug = this.#slug();

    return slug ? `/api/orgs/${encodeURIComponent(slug)}/seasons` : undefined;
  });

  readonly organization = this.#organization.asReadonly();

  /** The address of the organisation's admin API, such as `/api/orgs/alsace-arena/admin`. */
  readonly adminApi = computed(() => {
    const slug = this.#slug();

    return slug ? `/api/orgs/${encodeURIComponent(slug)}/admin` : undefined;
  });

  /** Newest first, as the header's picker lists them; the API lists them oldest first. */
  readonly seasons = computed<Season[]>(() => {
    const newestFirst: Season[] = [];

    if (!this.#current()) {
      return newestFirst;
    }

    for (const season of this.#list.hasValue() ? this.#list.value() : []) {
      newestFirst.unshift(season);
    }

    return newestFirst;
  });

  /** Whether the list has arrived (or failed), so "no season yet" can be told apart from loading. */
  readonly settled = computed(
    () => this.#list.status() === "resolved" || this.#list.status() === "error"
  );

  readonly failed = computed(() => this.#list.status() === "error");

  readonly season = computed<Season | null>(
    () =>
      this.seasons().find((season) => season.number === this.#requested()) ??
      this.seasons()[0] ??
      null
  );

  /** The address of the picked season's API, such as `/api/orgs/alsace-arena/seasons/3`. */
  readonly api = computed(() => {
    const org = this.#organization();
    const season = this.season();

    return org && season && this.#current()
      ? `/api/orgs/${encodeURIComponent(org.slug)}/seasons/${season.number}`
      : undefined;
  });

  /** Asks for the seasons again, after one is started or edited. */
  reload(): void {
    this.#list.reload();
  }

  /** Called by the organisation's shell whenever the organisation or `?season=` changes. */
  use(organization: Organization, requested: number | null): void {
    this.show(organization);
    this.pick(requested);
  }

  /**
   * Shows the organisation an address names, or the same one again after its admins changed how
   * it looks (its seasons' address doesn't change, so they aren't asked for again).
   */
  show(organization: Organization): void {
    this.#organization.set(organization);
  }

  /** Starts loading the seasons of the organisation an address names, before it has loaded. */
  expect(slug: string): void {
    this.#expected.set(slug);
  }

  /** The season asked for in the address, or nothing for the most recent one. */
  pick(requested: number | null): void {
    this.#requested.set(requested);
  }
}

/**
 * Runs beside the organisation's resolver: tells the seasons which organisation is coming, so
 * their request starts at once instead of waiting for the organisation to load.
 */
export const seasonsResolver: ResolveFn<true> = (route) => {
  const slug = route.paramMap.get("slug");

  if (slug) {
    inject(CurrentSeason).expect(slug);
  }

  return true;
};
