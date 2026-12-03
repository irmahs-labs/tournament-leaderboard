import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { Router } from "@angular/router";
import type { RouterTestingHarness } from "@angular/router/testing";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import type { Me } from "../../shared/session";
import { SessionService } from "../../shared/session";
import {
  ALSACE,
  answer,
  LEADERBOARD,
  ME,
  openAlsace,
  rendered,
  RULES,
  SEASONS,
  SUMMARY,
  testProviders,
  text,
  texts,
} from "../../testing";
import type { Season } from "../api";

const API = `/api/orgs/${ALSACE.slug}`;

/** The players in the standings, in the order shown. */
const players = (page: HTMLElement): (string | undefined)[] =>
  texts(page, "tbody tr td:nth-child(3)");

describe("the season leaderboard", () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;

  beforeEach(() => {
    // English, whatever the organisation's default.
    localStorage.setItem("lang", "en");
    TestBed.configureTestingModule({ providers: testProviders() });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  const answerSeason = async (season: number): Promise<void> => {
    await answer(harness, `${API}/seasons/${season}/leaderboard`, LEADERBOARD);
    await answer(harness, `${API}/seasons/${season}/summary`, SUMMARY);
    await answer(harness, `${API}/seasons/${season}/rules`, RULES);
  };

  /** Opens the page and answers the season's three requests. */
  const open = async (
    url = "/org/alsace-arena",
    seasons: Season[] = SEASONS,
    season = 3
  ): Promise<HTMLElement> => {
    harness = await openAlsace(url, seasons);

    if (seasons.length > 0) {
      await answerSeason(season);
    }

    harness.detectChanges();

    return rendered(harness);
  };

  /** Says who is signed in before the page opens: nobody when null. */
  const signedIn = async (me: Me | null): Promise<void> => {
    const loading = TestBed.inject(SessionService).load();
    const request = http.expectOne("/api/me");

    if (me) {
      request.flush(me);
    } else {
      request.flush(null, { status: 401, statusText: "Unauthorized" });
    }

    await loading;
  };

  it("invites anyone who isn't a member to join, above the matches played", async () => {
    await signedIn(null);
    const page = await open();
    const join = page.querySelector<HTMLAnchorElement>(".intro-side a.join");

    expect(text(join)).toBe("Join Alsace Arena");
    expect(join?.getAttribute("href")).toBe("/org/alsace-arena/join");
    expect(page.querySelector(".intro-side")?.firstElementChild).toBe(join);
  });

  it("doesn't invite a member", async () => {
    await signedIn(ME);
    const page = await open();

    expect(page.querySelector("a.join")).toBeNull();
  });

  it("shows the most recent season by default", async () => {
    const page = await open();

    expect(text(page.querySelector(".eyebrow"))).toBe(
      "Season 3 · Spike Tournament"
    );
    expect(text(page.querySelector(".played"))).toBe("1 of 8 matches played");
  });

  it("puts the top three first, the best as the season's MVP", async () => {
    const page = await open();

    expect(texts(page, ".podium-card .label")).toStrictEqual([
      "Season MVP",
      "Second",
    ]);
    expect(text(page.querySelector(".mvp .podium-name"))).toBe("Kestrel");
    expect(texts(page, ".mvp .podium-stats span")).toStrictEqual([
      "5,749 pts",
      "33 kills",
      "1 win",
    ]);
    expect(text(page.querySelector(".mvp app-rank-pill"))).toBe("Radiant");
  });

  it("shows the season's numbers", async () => {
    const page = await open();

    expect(texts(page, ".tile-value")).toStrictEqual(["1", "2", "2", "Nov 20"]);
    expect(texts(page, ".tile-note")).toStrictEqual([
      "of 8 this season",
      "2 per match",
      "Match 2",
    ]);
  });

  it("lists every player with an average per recorded stat, K, D and A as one KDA", async () => {
    const page = await open();

    expect(texts(page, "thead th")).toStrictEqual([
      "#",
      "Rank",
      "Player",
      "Games",
      "Avg Perf.",
      "Avg KDA",
      "Avg Plants",
      "Wins",
      "Total",
    ]);
    expect(texts(page, "tbody tr:first-child td")).toStrictEqual([
      "1",
      "Radiant",
      "Kestrel#EUW",
      "2",
      "220",
      "1.58",
      "1.50",
      "1",
      "5,749",
    ]);
    // Wren recorded no plants.
    expect(texts(page, "tbody tr:nth-child(2) td")[6]).toBe("–");
  });

  /** Clicks a column's heading, found by its text. */
  const sortBy = (page: HTMLElement, heading: string): void => {
    const button = [
      ...page.querySelectorAll<HTMLButtonElement>("thead button.sort"),
    ].find((each) => text(each) === heading);

    button?.click();
    harness.detectChanges();
  };

  it("is sorted by total points to begin with", async () => {
    const page = await open();

    expect(players(page)).toStrictEqual(["Kestrel#EUW", "Wren#EUW"]);
    expect(text(page.querySelector("th[aria-sort=descending]"))).toBe("Total");
  });

  it("sorts by a column, the highest first, then the lowest when clicked again", async () => {
    const page = await open();

    sortBy(page, "Avg KDA");

    expect(players(page)).toStrictEqual(["Wren#EUW", "Kestrel#EUW"]);
    // The place stays the player's place in the standings.
    expect(texts(page, "tbody tr td:first-child")).toStrictEqual(["2", "1"]);
    expect(texts(page, "th[aria-sort=descending]")).toStrictEqual(["Avg KDA"]);

    sortBy(page, "Avg KDA");

    expect(players(page)).toStrictEqual(["Kestrel#EUW", "Wren#EUW"]);
    expect(texts(page, "th[aria-sort]")).toStrictEqual(["Avg KDA"]);
  });

  it("highlights the player at the top of the column picked", async () => {
    const page = await open();

    sortBy(page, "Avg KDA");

    expect(text(page.querySelector("tr.leader td:nth-child(3)"))).toBe(
      "Wren#EUW"
    );
  });

  it("keeps players without a value last, whichever way it sorts", async () => {
    const page = await open();

    sortBy(page, "Avg Plants");
    expect(players(page)).toStrictEqual(["Kestrel#EUW", "Wren#EUW"]);

    sortBy(page, "Avg Plants");
    expect(players(page)).toStrictEqual(["Kestrel#EUW", "Wren#EUW"]);
  });

  it("sorts by games and wins too", async () => {
    const page = await open();

    sortBy(page, "Wins");
    sortBy(page, "Wins");
    expect(players(page)).toStrictEqual(["Wren#EUW", "Kestrel#EUW"]);

    sortBy(page, "Games");
    expect(players(page)).toStrictEqual(["Kestrel#EUW", "Wren#EUW"]);
  });

  it("explains how the season counts points", async () => {
    const page = await open();

    expect(texts(page, ".formula li")).toStrictEqual([
      "Performance",
      "+ Kills",
      "− Deaths",
      "+ 10 per bonus",
      "+ 50 per win",
    ]);
    expect(texts(page, ".note")[0]).toBe(
      "Bonuses: Most first bloods (FB), Fewest deaths (LD)."
    );
  });

  it("shows the season picked in the header", async () => {
    const page = await open("/org/alsace-arena?season=1", SEASONS, 1);

    expect(text(page.querySelector(".eyebrow"))).toBe(
      "Season 1 · Spike Tournament"
    );
    expect(texts(page, "header select option")).toStrictEqual([
      "Season 3",
      "Season 1",
    ]);
  });

  it("goes to another season from the header", async () => {
    const page = await open();
    const picker = page.querySelector<HTMLSelectElement>("header select");

    if (!picker) {
      throw new Error("No season picker");
    }

    picker.value = "1";
    picker.dispatchEvent(new Event("change"));

    await vi.waitFor(() => {
      expect(TestBed.inject(Router).url).toBe("/org/alsace-arena?season=1");
    });
    await answerSeason(1);
  });

  it("says when there's no season yet", async () => {
    const page = await open("/org/alsace-arena", []);

    expect(text(page.querySelector(".notice"))).toBe(
      "No season has started yet."
    );
    expect(page.querySelector("header select")).toBeNull();
  });
});
