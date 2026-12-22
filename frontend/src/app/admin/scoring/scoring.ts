import { HttpClient, httpResource } from "@angular/common/http";
import {
  Component,
  computed,
  inject,
  linkedSignal,
  signal,
} from "@angular/core";
import { Router } from "@angular/router";
import { TranslocoDirective, TranslocoService } from "@jsverse/transloco";
import { firstValueFrom } from "rxjs";

import type { Bonus, Rules, Stat } from "../../results/api";
import { CurrentSeason } from "../../results/current-season";
import type { FormulaTerm } from "../../results/stats";
import { formulaOf } from "../../results/stats";
import { LanguageService } from "../../shared/language";
import { AdminAction } from "../action";
import type {
  BonusDraft,
  NewBonusDraft,
  RulesDraft,
  RulesProblem,
  StatDraft,
} from "./scoring-form";
import {
  CUSTOM_AWARDS,
  draftOf,
  EMPTY_BONUS,
  inputOf,
  MAX_BONUS_LABEL,
  newBonusInput,
  newBonusProblem,
  previewOf,
  problemOf,
  RULE_LIMITS,
} from "./scoring-form";

/**
 * The Scoring screen: for one season, which stats are recorded and what each stat, each game's
 * KDA ratio, a win and each bonus are worth. A change applies to the whole season at once; a
 * finished season's rules can't change.
 */
@Component({
  imports: [TranslocoDirective],
  selector: "app-scoring-admin",
  styleUrl: "./scoring.css",
  templateUrl: "./scoring.html",
})
export class ScoringAdminPage {
  protected readonly current = inject(CurrentSeason);
  protected readonly language = inject(LanguageService);
  protected readonly limits = RULE_LIMITS;

  protected readonly rules = httpResource<Rules>(() => {
    const api = this.current.api();

    return api ? `${api}/rules` : undefined;
  });

  /** The rules as typed; starts from what's saved. */
  protected readonly draft = linkedSignal<RulesDraft | null>(() =>
    this.rules.hasValue() ? draftOf(this.rules.value()) : null
  );

  /** Whether the form differs from what's saved. */
  protected readonly changed = computed(() => {
    const draft = this.draft();

    return (
      this.rules.hasValue() &&
      draft !== null &&
      JSON.stringify(draft) !== JSON.stringify(draftOf(this.rules.value()))
    );
  });

  /** A finished season's rules can't change: reopen it on the Seasons screen first. */
  protected readonly locked = computed(
    () => this.current.season()?.finished ?? false
  );

  protected readonly action = new AdminAction((status) =>
    this.#transloco.translate(
      {
        400: "adminScoring.invalid",
        409: "adminScoring.finished",
      }[status] ?? "adminScoring.failed"
    )
  );

  protected readonly customAwards = CUSTOM_AWARDS;
  protected readonly maxBonusLabel = MAX_BONUS_LABEL;

  /** Where a save goes: this season, worked out again, or the next season only. */
  protected readonly applyTo = signal<"current" | "next">("current");

  /** The rules saved for the next season; nothing (204) when none are. */
  protected readonly nextRules = httpResource<Rules | null>(() => {
    const admin = this.current.adminApi();

    return admin ? `${admin}/next-season-rules` : undefined;
  });

  /** The bonus being added, as typed. */
  protected readonly newBonus = signal<NewBonusDraft>(EMPTY_BONUS);

  /** The stats a new bonus can compare: the ones the season records. */
  protected readonly recordedStats = computed<Stat[]>(() =>
    this.rules.hasValue()
      ? this.rules
          .value()
          .stats.filter((rule) => rule.recorded)
          .map((rule) => rule.stat)
      : []
  );

  readonly #http = inject(HttpClient);
  readonly #router = inject(Router);
  readonly #transloco = inject(TranslocoService);

  /** The formula as typed, pill by pill, in the language on screen (re-read when it changes). */
  protected formula(): FormulaTerm[] {
    const draft = this.draft();

    return draft && this.rules.hasValue()
      ? formulaOf(
          previewOf(draft, this.rules.value()),
          (key, params) => this.#transloco.translate(key, params),
          (value) => this.language.points(value, 2)
        )
      : [];
  }

  protected pickNewBonusAward(value: string): void {
    const award = CUSTOM_AWARDS.find((each) => each === value);

    if (award) {
      this.typeNewBonus({ award });
    }
  }

  protected pickNewBonusStat(value: string): void {
    this.typeNewBonus({
      stat: this.recordedStats().find((each) => each === value) ?? "",
    });
  }

  protected typeNewBonus(change: Partial<NewBonusDraft>): void {
    this.newBonus.update((draft) => ({ ...draft, ...change }));
  }

  /** Adds the new bonus; the season's saved games are worked out again with it. */
  protected async addBonus(event: Event): Promise<void> {
    event.preventDefault();
    const api = this.#api();
    const draft = this.newBonus();
    const problem = newBonusProblem(draft);

    if (!api) {
      return;
    }

    if (problem) {
      this.action.refuse(
        this.#transloco.translate(`adminScoring.newBonusProblems.${problem}`, {
          max: String(MAX_BONUS_LABEL),
          maxPoints: String(RULE_LIMITS.maxPoints),
          maxThreshold: String(RULE_LIMITS.maxThreshold),
        })
      );

      return;
    }

    const done = await this.action.run(async () => {
      this.rules.set(
        await firstValueFrom(
          this.#http.post<Rules>(`${api}/bonuses`, newBonusInput(draft))
        )
      );

      return this.#transloco.translate("adminScoring.bonusAdded", {
        label: draft.label.trim(),
      });
    });

    if (done) {
      this.newBonus.set(EMPTY_BONUS);
    }
  }

  /** Forgets the rules saved for the next season. */
  protected async discardNext(): Promise<void> {
    const admin = this.current.adminApi();

    if (!admin) {
      return;
    }

    await this.action.run(async () => {
      await firstValueFrom(this.#http.delete(`${admin}/next-season-rules`));
      this.nextRules.reload();

      return this.#transloco.translate("adminScoring.nextDiscarded");
    });
  }

  /** Removes a bonus after asking: every award of it goes too. */
  protected async removeBonus(bonus: Bonus): Promise<void> {
    const api = this.#api();
    const season = this.current.season();

    if (
      !api ||
      !season ||
      // oxlint-disable-next-line no-alert -- a plain confirmation is enough for an admin action
      !confirm(
        this.#transloco.translate("adminScoring.removeConfirm", {
          code: bonus.code,
          season: season.name,
        })
      )
    ) {
      return;
    }

    await this.action.run(async () => {
      this.rules.set(
        await firstValueFrom(
          this.#http.delete<Rules>(
            `${api}/bonuses/${encodeURIComponent(bonus.code)}`
          )
        )
      );

      return this.#transloco.translate("adminScoring.bonusRemoved", {
        code: bonus.code,
      });
    });
  }

  protected statDraft(stat: Stat): StatDraft {
    return this.draft()?.stats[stat] ?? { points: "0", recorded: false };
  }

  protected bonusDraft(code: string): BonusDraft {
    return this.draft()?.bonuses[code] ?? { points: "0", threshold: "" };
  }

  protected toggle(stat: Stat, recorded: boolean): void {
    this.#updateStat(stat, { recorded });
  }

  protected typeStatPoints(stat: Stat, points: string): void {
    this.#updateStat(stat, { points });
  }

  protected typeKda(kdaPoints: string): void {
    this.draft.update((draft) => draft && { ...draft, kdaPoints });
  }

  protected typeWin(pointsPerWin: string): void {
    this.draft.update((draft) => draft && { ...draft, pointsPerWin });
  }

  protected typeBonus(code: string, change: Partial<BonusDraft>): void {
    this.draft.update(
      (draft) =>
        draft && {
          ...draft,
          bonuses: {
            ...draft.bonuses,
            [code]: { ...this.bonusDraft(code), ...change },
          },
        }
    );
  }

  protected pickSeason(value: string): void {
    void this.#router.navigate([], {
      queryParams: { season: value },
      queryParamsHandling: "merge",
    });
  }

  /** Saves the rules; the whole season's points follow at once. */
  protected async save(): Promise<void> {
    const draft = this.draft();
    const api = this.#api();
    const season = this.current.season();

    if (!draft || !api || !season || !this.rules.hasValue()) {
      return;
    }

    const rules = this.rules.value();
    const problem = problemOf(draft, rules);

    if (problem) {
      this.action.refuse(this.#explain(problem));

      return;
    }

    if (this.applyTo() === "next") {
      await this.action.run(async () => {
        await firstValueFrom(
          this.#http.put<Rules>(api, inputOf(draft, rules), {
            params: { apply: "next" },
          })
        );
        this.draft.set(draftOf(rules));
        this.nextRules.reload();

        return this.#transloco.translate("adminScoring.savedForNext", {
          season: season.name,
        });
      });

      return;
    }

    await this.action.run(async () => {
      this.rules.set(
        await firstValueFrom(this.#http.put<Rules>(api, inputOf(draft, rules)))
      );

      return this.#transloco.translate("adminScoring.saved", {
        season: season.name,
      });
    });
  }

  /** Replaces the season's rules with the platform's, after asking. */
  protected async useDefaults(): Promise<void> {
    const api = this.#api();
    const season = this.current.season();

    if (
      !api ||
      !season ||
      // oxlint-disable-next-line no-alert -- a plain confirmation is enough for an admin action
      !confirm(
        this.#transloco.translate("adminScoring.defaultsConfirm", {
          season: season.name,
        })
      )
    ) {
      return;
    }

    await this.action.run(async () => {
      this.rules.set(
        await firstValueFrom(
          this.#http.post<Rules>(`${api}/platform-defaults`, null)
        )
      );

      return this.#transloco.translate("adminScoring.defaultsDone", {
        season: season.name,
      });
    });
  }

  #updateStat(stat: Stat, change: Partial<StatDraft>): void {
    this.draft.update(
      (draft) =>
        draft && {
          ...draft,
          stats: {
            ...draft.stats,
            [stat]: { ...this.statDraft(stat), ...change },
          },
        }
    );
  }

  #api(): string | undefined {
    const admin = this.current.adminApi();
    const season = this.current.season();

    return admin && season
      ? `${admin}/seasons/${season.number}/rules`
      : undefined;
  }

  #explain(problem: RulesProblem): string {
    const limits = { ...this.limits };

    switch (problem.kind) {
      case "stat": {
        return this.#transloco.translate("adminScoring.problems.stat", {
          ...limits,
          stat: this.#transloco.translate(`stats.long.${problem.stat}`),
        });
      }

      case "bonus": {
        return this.#transloco.translate("adminScoring.problems.bonus", {
          ...limits,
          code: problem.code,
        });
      }

      case "threshold": {
        return this.#transloco.translate("adminScoring.problems.threshold", {
          ...limits,
          code: problem.code,
        });
      }

      default: {
        return this.#transloco.translate(
          `adminScoring.problems.${problem.kind}`,
          limits
        );
      }
    }
  }
}
