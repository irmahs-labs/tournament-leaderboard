/**
 * Which legal pages exist, and the contact address: what the routes and the footer need, kept
 * apart from the pages' text (legal-content.ts) so that text only loads with a legal page.
 */
export type LegalPageId = "legal" | "privacy" | "cookies" | "terms";

export const LEGAL_PAGES: readonly LegalPageId[] = [
  "legal",
  "privacy",
  "cookies",
  "terms",
];

export const CONTACT = "tournament-leaderboard@irmahs.dev";
