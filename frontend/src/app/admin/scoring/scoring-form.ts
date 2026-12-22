import type { Rules, Stat } from "../../results/api";

/** One stat's rule as typed: whether it's recorded, and its points as text. */
export interface StatDraft {
  recorded: boolean;
  points: string;
}

/** One bonus as typed: its points and, for an "at least" bonus, its threshold. */
export interface BonusDraft {
  points: string;
  threshold: string;
}

/** A season's rules as typed on the Scoring screen; numbers stay text until they're saved. */
export interface RulesDraft {
  stats: Partial<Record<Stat, StatDraft>>;
  kdaPoints: string;
  pointsPerWin: string;
  bonuses: Record<string, BonusDraft>;
}

/** What `PUT …/admin/seasons/{n}/rules` takes. */
export interface RulesInput {
  stats: { stat: Stat; recorded: boolean; points: number }[];
  kdaPoints: number;
  pointsPerWin: number;
  bonuses: { code: string; points: number; threshold: number | null }[];
}

/** What's wrong with the typed rules, before they're sent. */
export type RulesProblem =
  | { kind: "stat"; stat: Stat }
  | { kind: "kda" }
  | { kind: "win" }
  | { kind: "bonus"; code: string }
  | { kind: "threshold"; code: string };

/** The API's limits. */
export const RULE_LIMITS = { maxPoints: 1000, maxThreshold: 40 };

const DECIMAL = /^-?\d{1,4}(?<decimals>\.\d{1,2})?$/u;
const WHOLE = /^\d{1,4}$/u;

/**
 * A typed number, within `min` and `max`, with up to two decimals unless `whole`; `invalid`
 * otherwise. A comma is a decimal point, as in French.
 */
export const parseRuleNumber = (
  text: string,
  limits: { min: number; max: number; whole?: boolean }
): number | "invalid" => {
  const typed = text.trim().replace(",", ".");
  const pattern = limits.whole ? WHOLE : DECIMAL;

  if (!pattern.test(typed)) {
    return "invalid";
  }

  const value = Number(typed);

  return value >= limits.min && value <= limits.max ? value : "invalid";
};

/** The rules as the form starts: what's saved. */
export const draftOf = (rules: Rules): RulesDraft => {
  const stats: Partial<Record<Stat, StatDraft>> = {};

  for (const rule of rules.stats) {
    stats[rule.stat] = { points: String(rule.points), recorded: rule.recorded };
  }

  const bonuses: Record<string, BonusDraft> = {};

  for (const bonus of rules.bonuses) {
    bonuses[bonus.code] = {
      points: String(bonus.points),
      threshold: bonus.threshold === null ? "" : String(bonus.threshold),
    };
  }

  return {
    bonuses,
    kdaPoints: String(rules.kdaPoints),
    pointsPerWin: String(rules.pointsPerWin),
    stats,
  };
};

const statPoints = (draft: RulesDraft, stat: Stat): number | "invalid" =>
  parseRuleNumber(draft.stats[stat]?.points ?? "0", {
    max: RULE_LIMITS.maxPoints,
    min: -RULE_LIMITS.maxPoints,
  });

const kdaPoints = (draft: RulesDraft): number | "invalid" =>
  parseRuleNumber(draft.kdaPoints, { max: RULE_LIMITS.maxPoints, min: 0 });

const winPoints = (draft: RulesDraft): number | "invalid" =>
  parseRuleNumber(draft.pointsPerWin, {
    max: RULE_LIMITS.maxPoints,
    min: 0,
    whole: true,
  });

const bonusPoints = (draft: RulesDraft, code: string): number | "invalid" =>
  parseRuleNumber(draft.bonuses[code]?.points ?? "0", {
    max: RULE_LIMITS.maxPoints,
    min: 0,
    whole: true,
  });

const thresholdOf = (draft: RulesDraft, code: string): number | "invalid" =>
  parseRuleNumber(draft.bonuses[code]?.threshold ?? "", {
    max: RULE_LIMITS.maxThreshold,
    min: 0,
  });

/** The first thing wrong with the typed rules; nothing when they can be saved. */
export const problemOf = (
  draft: RulesDraft,
  rules: Rules
): RulesProblem | null => {
  const badStat = rules.stats.find(
    (rule) => rule.countable && statPoints(draft, rule.stat) === "invalid"
  );

  if (badStat) {
    return { kind: "stat", stat: badStat.stat };
  }

  if (kdaPoints(draft) === "invalid") {
    return { kind: "kda" };
  }

  if (winPoints(draft) === "invalid") {
    return { kind: "win" };
  }

  for (const bonus of rules.bonuses) {
    if (bonusPoints(draft, bonus.code) === "invalid") {
      return { code: bonus.code, kind: "bonus" };
    }

    if (
      bonus.award === "AT_LEAST" &&
      thresholdOf(draft, bonus.code) === "invalid"
    ) {
      return { code: bonus.code, kind: "threshold" };
    }
  }

  return null;
};

const numberOr = (value: number | "invalid", fallback: number): number =>
  value === "invalid" ? fallback : value;

/** The request for the typed rules; check `problemOf` first. */
export const inputOf = (draft: RulesDraft, rules: Rules): RulesInput => ({
  bonuses: rules.bonuses.map((bonus) => ({
    code: bonus.code,
    points: numberOr(bonusPoints(draft, bonus.code), bonus.points),
    threshold:
      bonus.award === "AT_LEAST"
        ? numberOr(thresholdOf(draft, bonus.code), bonus.threshold ?? 0)
        : null,
  })),
  kdaPoints: numberOr(kdaPoints(draft), rules.kdaPoints),
  pointsPerWin: numberOr(winPoints(draft), rules.pointsPerWin),
  stats: rules.stats.map((rule) => ({
    points: rule.countable ? numberOr(statPoints(draft, rule.stat), 0) : 0,
    recorded: draft.stats[rule.stat]?.recorded ?? rule.recorded,
    stat: rule.stat,
  })),
});

/** The rules as typed, for the formula preview: a number that isn't valid yet keeps its saved value. */
export const previewOf = (draft: RulesDraft, rules: Rules): Rules => ({
  bonuses: rules.bonuses.map((bonus) => ({
    ...bonus,
    points: numberOr(bonusPoints(draft, bonus.code), bonus.points),
  })),
  kdaPoints: numberOr(kdaPoints(draft), rules.kdaPoints),
  pointsPerWin: numberOr(winPoints(draft), rules.pointsPerWin),
  stats: rules.stats.map((rule) => ({
    ...rule,
    points: rule.countable
      ? numberOr(statPoints(draft, rule.stat), rule.points)
      : rule.points,
    recorded: draft.stats[rule.stat]?.recorded ?? rule.recorded,
  })),
});

/** How an admin's own bonus is won; MVP and SVP are the platform's. */
export type CustomAward = "HIGHEST" | "LOWEST" | "AT_LEAST" | "MANUAL";

export const CUSTOM_AWARDS: readonly CustomAward[] = [
  "HIGHEST",
  "LOWEST",
  "AT_LEAST",
  "MANUAL",
];

export const MAX_BONUS_LABEL = 40;

/** A new bonus as typed. */
export interface NewBonusDraft {
  label: string;
  award: CustomAward;
  /** Empty until one is picked; a ticked bonus has none. */
  stat: Stat | "";
  threshold: string;
  points: string;
}

export const EMPTY_BONUS: NewBonusDraft = {
  award: "HIGHEST",
  label: "",
  points: "10",
  stat: "",
  threshold: "",
};

export type NewBonusProblem = "label" | "stat" | "threshold" | "points";

/** The first thing wrong with a new bonus, checked as the API checks it. */
export const newBonusProblem = (
  draft: NewBonusDraft
): NewBonusProblem | null => {
  const label = draft.label.trim();

  if (label === "" || label.length > MAX_BONUS_LABEL) {
    return "label";
  }

  if (draft.award !== "MANUAL" && draft.stat === "") {
    return "stat";
  }

  if (
    draft.award === "AT_LEAST" &&
    parseRuleNumber(draft.threshold, {
      max: RULE_LIMITS.maxThreshold,
      min: 0,
    }) === "invalid"
  ) {
    return "threshold";
  }

  return parseRuleNumber(draft.points, {
    max: RULE_LIMITS.maxPoints,
    min: 0,
    whole: true,
  }) === "invalid"
    ? "points"
    : null;
};

/** What `POST …/rules/bonuses` takes, for a new bonus that passed `newBonusProblem`. */
export const newBonusInput = (draft: NewBonusDraft) => ({
  award: draft.award,
  label: draft.label.trim(),
  points: Number(draft.points.trim()),
  stat: draft.award === "MANUAL" || draft.stat === "" ? null : draft.stat,
  threshold:
    draft.award === "AT_LEAST"
      ? Number(draft.threshold.trim().replace(",", "."))
      : null,
});
