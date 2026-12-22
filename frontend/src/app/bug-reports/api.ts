/** What the server keeps of a message at most, as `BugReportService.MAX_MESSAGE`. */
export const MAX_MESSAGE = 2000;

/** One report on the platform admin's screen, from `GET /api/platform/bug-reports`. */
export interface BugReport {
  id: number;
  message: string;
  /** The address it was sent from, such as /org/alsace-arena/matches. */
  page: string | null;
  /** The app's version when it was sent. */
  version: string | null;
  /** The browser's User-Agent. */
  browser: string | null;
  createdAt: string;
  /** Who sent it; nothing once their account is gone. */
  email: string | null;
  name: string | null;
}

/** An address on this site, as `BugReportService.PAGE`: a browser reads `/\` as `//` too. */
const PAGE = /^\/(?!\/)[^\\\s\p{Cc}]*$/u;

/**
 * The page a report is about, from the `from` query parameter or a saved report: an address on
 * this site, or nothing for anything else, so a link elsewhere can't put words in the report.
 */
export const reportedPage = (from: string | null | undefined): string | null =>
  from && PAGE.test(from) ? from.slice(0, 300) : null;
