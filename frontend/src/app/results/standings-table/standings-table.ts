import {
  booleanAttribute,
  Component,
  computed,
  inject,
  input,
  signal,
} from "@angular/core";
import { TranslocoDirective } from "@jsverse/transloco";

import { LanguageService } from "../../shared/language";
import { RankPill } from "../../shared/rank-pill";
import { RiotId } from "../../shared/riot-id";
import type { Stat, Standing } from "../api";
import type { Column } from "../stats";
import { addsUp, columnsFor, decimalsOf, valueOf } from "../stats";

/** What the table can be sorted by: a stat column, games, wins or total points. */
export type SortKey = Column | "GAMES" | "WINS" | "POINTS";

export interface Sort {
  key: SortKey;
  ascending: boolean;
}

/** Most points first: the standings' own order. */
export const BY_POINTS: Sort = { ascending: false, key: "POINTS" };

/**
 * The standings sorted by one value, highest first unless `ascending`. Players without that
 * value come last either way, and ties keep the standings' own order.
 */
export const sortStandings = (
  standings: readonly Standing[],
  sort: Sort,
  value: (standing: Standing, key: SortKey) => number | undefined
): Standing[] => {
  const direction = sort.ascending ? 1 : -1;

  return standings
    .map((standing, index) => ({
      index,
      standing,
      value: value(standing, sort.key),
    }))
    .toSorted((a, b) => {
      if (a.value === undefined || b.value === undefined) {
        return (
          Number(a.value === undefined) - Number(b.value === undefined) ||
          a.index - b.index
        );
      }

      return direction * (a.value - b.value) || a.index - b.index;
    })
    .map((row) => row.standing);
};

/**
 * Players' standings: position, rank, player, games, one average per recorded stat, wins and
 * total. Used by the season leaderboard, and by a match's tables: its combined one, and one per
 * game (`single`), where each stat is the game's own and Wins says whether the player won. With
 * `totals`, the stats that add up show their totals over the games instead of their averages.
 * Clicking a number column's heading sorts by it, highest first; clicking it again, lowest first.
 */
@Component({
  imports: [RankPill, RiotId, TranslocoDirective],
  selector: "app-standings-table",
  styleUrl: "./standings-table.css",
  templateUrl: "./standings-table.html",
})
export class StandingsTable {
  readonly standings = input.required<Standing[]>();

  /** The stats recorded in these games, as the API lists them. */
  readonly stats = input.required<Stat[]>();

  /** One game's lines rather than totals over several games. */
  readonly single = input(false, { transform: booleanAttribute });

  /** Totals over the games rather than averages, for the stats that add up. */
  readonly totals = input(false, { transform: booleanAttribute });

  protected readonly columns = computed(() => columnsFor(this.stats()));
  protected readonly language = inject(LanguageService);
  protected readonly valueOf = valueOf;
  protected readonly decimalsOf = decimalsOf;

  protected readonly order = signal<Sort>(BY_POINTS);

  /** The standings in the order picked, the standings' own until a heading is clicked. */
  protected readonly rows = computed(() =>
    sortStandings(this.standings(), this.order(), (standing, key) =>
      this.#value(standing, key)
    )
  );

  /** Whether a column shows the players' totals rather than their averages. */
  protected total(column: Column): boolean {
    return this.totals() && !this.single() && addsUp(column);
  }

  /** Sorts by a column, highest first; the same column again flips the order. */
  protected sortBy(key: SortKey): void {
    this.order.update((current) =>
      current.key === key
        ? { ascending: !current.ascending, key }
        : { ascending: false, key }
    );
  }

  /** The heading's aria-sort: how the table is sorted by it, if it is. */
  protected ariaSort(key: SortKey): "ascending" | "descending" | null {
    const current = this.order();

    if (current.key !== key) {
      return null;
    }

    return current.ascending ? "ascending" : "descending";
  }

  #value(standing: Standing, key: SortKey): number | undefined {
    switch (key) {
      case "GAMES": {
        return standing.games;
      }

      case "WINS": {
        return standing.wins;
      }

      case "POINTS": {
        return standing.points;
      }

      default: {
        return valueOf(standing, key, this.total(key));
      }
    }
  }
}
