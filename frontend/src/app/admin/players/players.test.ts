import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { Router } from "@angular/router";
import { RouterTestingHarness } from "@angular/router/testing";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import type { Season } from "../../results/api";
import type { Me } from "../../shared/session";
import {
  ALSACE,
  ME,
  openAs,
  rendered,
  SEASONS,
  testProviders,
  text,
  texts,
} from "../../testing";
import type { AdminPlayer, RankOption } from "../api";
import { aliasesFrom, inputFrom } from "./players";

const API = `/api/orgs/${ALSACE.slug}/admin/players`;

const RANKS: RankOption[] = [
  { color: "#D6C07E", id: 25, name: "Radiant" },
  { color: "#9367BE", id: 18, name: "Diamond 3" },
];

const PLAYERS: AdminPlayer[] = [
  {
    aliases: [
      { alias: "Bram", kind: "NICKNAME" },
      { alias: "Bramble#OLD", kind: "PREVIOUS_RIOT_ID" },
    ],
    discordUsername: "bramble.gg",
    expectedEmail: null,
    id: "bramble",
    linked: false,
    played: true,
    rank: RANKS[1] ?? null,
    riotId: "Bramble#EUW",
  },
  {
    aliases: [],
    discordUsername: null,
    expectedEmail: null,
    id: "wren",
    linked: false,
    played: false,
    rank: null,
    riotId: "Wren#EUW",
  },
];

const PLAYER_ONLY: Me = {
  ...ME,
  memberships: [
    {
      name: "Alsace Arena",
      owner: false,
      playerId: null,
      role: "PLAYER",
      slug: ALSACE.slug,
    },
  ],
};

let http: HttpTestingController;

/** Opens the Players page as an admin, with its players and the ranks. */
const openPlayers = async (
  seasons: Season[] = [],
  me: Me = ME
): Promise<RouterTestingHarness> => {
  const harness = await openAs("/org/alsace-arena/admin/players", me, seasons);
  await vi.waitFor(() => {
    harness.detectChanges();
    http.expectOne((request) => request.url === API).flush(PLAYERS);
    http.expectOne("/api/ranks").flush(RANKS);
  });
  harness.detectChanges();

  return harness;
};

describe("the admin pages", () => {
  beforeEach(() => {
    localStorage.setItem("lang", "en");
    TestBed.configureTestingModule({ providers: testProviders() });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  it("send someone signed out to sign in, and back", async () => {
    const harness = await RouterTestingHarness.create();
    const navigation = harness.navigateByUrl("/org/alsace-arena/admin/players");

    await vi.waitFor(() => {
      http
        .expectOne("/api/me")
        .flush(null, { status: 401, statusText: "Unauthorized" });
    });
    await navigation;

    expect(TestBed.inject(Router).url).toBe(
      "/sign-in?from=%2Forg%2Falsace-arena%2Fadmin%2Fplayers"
    );
  });

  it("send a player who isn't an admin to the public pages", async () => {
    const harness = await openAs("/org/alsace-arena/admin", PLAYER_ONLY);

    expect(TestBed.inject(Router).url).toBe("/org/alsace-arena");
    expect(rendered(harness).querySelector("header .mode")).toBeNull();
  });

  it("show the admin links in the header, without the season picker", async () => {
    const harness = await openPlayers(SEASONS);
    const page = rendered(harness);

    expect(text(page.querySelector("h1"))).toBe("Players");
    expect(texts(page, "header nav.nav a")).toStrictEqual([
      "Scores",
      "Schedule",
      "Seasons",
      "Scoring",
      "Players",
      "Members",
      "Claims",
      "Branding",
    ]);
    expect(page.querySelector("header select")).toBeNull();
    expect(page.querySelector("header a.home")?.getAttribute("href")).toBe("/");
  });
});

describe("the Site | Admin switch", () => {
  beforeEach(() => {
    localStorage.setItem("lang", "en");
    TestBed.configureTestingModule({ providers: testProviders() });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  it("shows admins which side of the organisation is on screen", async () => {
    const harness = await openAs("/org/alsace-arena/admin/players", ME);
    await vi.waitFor(() => {
      harness.detectChanges();
      http.expectOne((request) => request.url === API).flush(PLAYERS);
      http.expectOne("/api/ranks").flush(RANKS);
    });
    harness.detectChanges();
    const page = rendered(harness);

    expect(texts(page, "header .tabs .mode a")).toStrictEqual([
      "Site",
      "Admin",
    ]);
    expect(text(page.querySelector("header .mode [aria-current]"))).toBe(
      "Admin"
    );

    await harness.navigateByUrl("/org/alsace-arena");
    harness.detectChanges();

    expect(text(page.querySelector("header .mode [aria-current]"))).toBe(
      "Site"
    );
    expect(texts(page, "header nav.nav a")).toStrictEqual([
      "Leaderboard",
      "Matches",
      "Players",
      "My matches",
    ]);
  });
});

const SEVERAL_AND_PLATFORM: Me = {
  ...ME,
  memberships: [
    ...ME.memberships,
    {
      name: "Metz Esport",
      owner: false,
      playerId: null,
      role: "PLAYER",
      slug: "metz-esport",
    },
  ],
  platformAdmin: true,
};

/** Opens a menu of the header the way a click on its summary does. */
const openMenu = (menu: HTMLDetailsElement | null): void => {
  if (menu) {
    menu.open = true;
    menu.dispatchEvent(new Event("toggle"));
  }
};

/** Opens an admin page of Alsace Arena as this person. */
const openAdmin = async (me: Me): Promise<HTMLElement> => {
  const harness = await openAs("/org/alsace-arena/admin/players", me);
  await vi.waitFor(() => {
    harness.detectChanges();
    http.expectOne((request) => request.url === API).flush(PLAYERS);
    http.expectOne("/api/ranks").flush(RANKS);
  });
  harness.detectChanges();

  return rendered(harness);
};

describe("the header's menus", () => {
  beforeEach(() => {
    localStorage.setItem("lang", "en");
    TestBed.configureTestingModule({ providers: testProviders() });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  it("switches to the other organisations one joined from the organisation's name", async () => {
    const page = await openAdmin(SEVERAL_AND_PLATFORM);

    expect(text(page.querySelector("header .switcher .org-name"))).toBe(
      "Alsace Arena"
    );
    expect(
      [...page.querySelectorAll("header .switcher a")].map((link) =>
        link.getAttribute("href")
      )
    ).toStrictEqual(["/org/alsace-arena", "/org/metz-esport"]);
    expect(
      page.querySelector("header .switcher a[aria-current]")?.textContent
    ).toContain("Alsace Arena");
  });

  it("offers the platform's admin in the account menu, to platform admins only", async () => {
    const page = await openAdmin(SEVERAL_AND_PLATFORM);

    expect(texts(page, "header .account-menu .dropdown a")).toStrictEqual([
      "Your account",
      "Platform admin",
    ]);
    expect(text(page.querySelector("header .account-menu button"))).toBe(
      "Sign out"
    );
  });

  it("lists Site | Admin and the side's pages in the phone's menu while it's open", async () => {
    const page = await openAdmin(ME);
    const menu = page.querySelector<HTMLDetailsElement>("header .burger");

    expect(page.querySelector(".burger-panel")).toBeNull();

    openMenu(menu);
    await vi.waitFor(() => {
      expect(texts(page, ".burger-panel .mode a")).toStrictEqual([
        "Site",
        "Admin",
      ]);
    });
    expect(texts(page, ".burger-panel nav.nav a")).toHaveLength(8);

    page.querySelector<HTMLAnchorElement>(".burger-panel nav.nav a")?.click();

    expect(menu?.open).toBeFalsy();
  });
});

describe("the Players page", () => {
  let harness: RouterTestingHarness;
  let page: HTMLElement;

  beforeEach(async () => {
    localStorage.setItem("lang", "en");
    TestBed.configureTestingModule({ providers: testProviders() });
    http = TestBed.inject(HttpTestingController);
    harness = await openPlayers();
    page = rendered(harness);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  const rows = (): (string | undefined)[][] =>
    [...page.querySelectorAll("tbody tr")].map((row) => texts(row, "td"));

  it("lists the players with their Discord, aliases and rank", () => {
    expect(text(page.querySelector("#all-title"))).toBe("All players · 2");
    expect(rows()).toStrictEqual([
      [
        "Bramble#EUW",
        "bramble.gg",
        "Bram, Bramble#OLD",
        "Diamond 3",
        "Edit Bramble#EUW",
      ],
      ["Wren#EUW", "–", "–", "", "Edit Wren#EUW"],
    ]);
  });

  it("searches as you type", async () => {
    const search = page.querySelector<HTMLInputElement>("input[type=search]");

    if (search) {
      search.value = "wren";
      search.dispatchEvent(new Event("input"));
    }

    await vi.waitFor(() => {
      harness.detectChanges();
      http
        .expectOne(
          (request) => request.url === API && request.params.get("q") === "wren"
        )
        .flush([]);
    });
    harness.detectChanges();

    expect(page.querySelector("tbody")).toBeNull();
    expect(text(page.querySelector("section:last-of-type p"))).toBe(
      "No player matches “wren”."
    );
  });

  it("asks for Riot's format for a new or changed Riot ID only", () => {
    const form = page.querySelector<HTMLFormElement>("form.add");
    const riotId = form?.querySelector<HTMLInputElement>("[name=riotId]");

    if (riotId) {
      riotId.value = "Moth";
    }

    form?.requestSubmit();
    harness.detectChanges();

    expect(text(page.querySelector("[role=status]"))).toBe(
      "A Riot ID is a name of 3 to 16 characters, # and a tag of 3 to 5 letters or numbers, such as Kestrel#EUW."
    );

    page.querySelector<HTMLButtonElement>("tbody tr button")?.click();
    harness.detectChanges();
    const editing = page.querySelector("tr.editing");

    const rename = editing?.querySelector<HTMLInputElement>(
      "[aria-label='Riot ID']"
    );

    if (rename) {
      rename.value = "Bramble";
    }

    [...(editing?.querySelectorAll("button") ?? [])]
      .find((each) => text(each) === "Save")
      ?.click();
    harness.detectChanges();

    expect(text(page.querySelector("[role=status]"))).toBe(
      "A Riot ID is a name of 3 to 16 characters, # and a tag of 3 to 5 letters or numbers, such as Kestrel#EUW."
    );
  });

  it("adds a player, then lists them", async () => {
    const form = page.querySelector<HTMLFormElement>("form.add");

    const set = (name: string, value: string): void => {
      const field = form?.querySelector<HTMLInputElement | HTMLSelectElement>(
        `[name=${name}]`
      );

      if (field) {
        field.value = value;
      }
    };

    set("riotId", " Moth#MOTH ");
    set("aliases", "Mo, mo");
    set("rank", "25");
    form?.requestSubmit();

    const request = http.expectOne(
      (each) => each.url === API && each.method === "POST"
    );

    expect(request.request.body).toStrictEqual({
      aliases: [{ alias: "Mo", kind: "NICKNAME" }],
      discordUsername: null,
      expectedEmail: null,
      rankId: 25,
      riotId: "Moth#MOTH",
    });

    request.flush({ ...PLAYERS[1], id: "moth", riotId: "Moth#MOTH" });
    await vi.waitFor(() => {
      harness.detectChanges();
      http
        .expectOne((each) => each.url === API && each.method === "GET")
        .flush(PLAYERS);
    });
    harness.detectChanges();

    expect(text(page.querySelector("[role=status]"))).toBe("Moth was added.");
  });

  it("edits a row, keeping a previous Riot ID's kind", async () => {
    page.querySelector<HTMLButtonElement>("tbody tr button")?.click();
    harness.detectChanges();

    const row = page.querySelector("tr.editing");

    const aliases = row?.querySelector<HTMLInputElement>(
      "[aria-label=Aliases]"
    );

    expect(aliases?.value).toBe("Bram, Bramble#OLD");

    if (aliases) {
      aliases.value = "Bramble#OLD, Thorn";
    }

    [...(row?.querySelectorAll("button") ?? [])]
      .find((button) => text(button) === "Save")
      ?.click();

    const request = http.expectOne((each) => each.method === "PUT");

    expect(request.request.url).toBe(`${API}/bramble`);
    expect(request.request.body).toStrictEqual({
      aliases: [
        { alias: "Bramble#OLD", kind: "PREVIOUS_RIOT_ID" },
        { alias: "Thorn", kind: "NICKNAME" },
      ],
      discordUsername: "bramble.gg",
      expectedEmail: null,
      rankId: 18,
      riotId: "Bramble#EUW",
    });
    request.flush(PLAYERS[0]);
    await vi.waitFor(() => {
      harness.detectChanges();
      http
        .expectOne((each) => each.url === API && each.method === "GET")
        .flush(PLAYERS);
    });
    harness.detectChanges();

    expect(page.querySelector("tr.editing")).toBeNull();
  });

  it.each([
    [409, "Another player already has this Riot ID."],
    [403, "Another admin adds your own Google email."],
  ])("says why a player is refused: %i", async (status, message) => {
    const form = page.querySelector<HTMLFormElement>("form.add");
    const riotId = form?.querySelector<HTMLInputElement>("[name=riotId]");

    if (riotId) {
      riotId.value = "Wren#EUW";
    }

    form?.requestSubmit();
    http
      .expectOne((each) => each.method === "POST")
      .flush(null, { status, statusText: "Refused" });
    await vi.waitFor(() => {
      harness.detectChanges();
      expect(text(page.querySelector("[role=status]"))).toBe(message);
    });
  });
});

describe("a player's aliases", () => {
  it("are read from a line, each once, never the Riot ID", () => {
    expect(
      aliasesFrom(
        " Bram , bram, ,Kestrel#EUW, Old#1",
        [{ alias: "old#1", kind: "PREVIOUS_RIOT_ID" }],
        "Kestrel#EUW"
      )
    ).toStrictEqual([
      { alias: "Bram", kind: "NICKNAME" },
      { alias: "Old#1", kind: "PREVIOUS_RIOT_ID" },
    ]);
  });

  it("make a request with no rank and no Discord when left empty", () => {
    expect(
      inputFrom(
        { aliases: "", discord: "  ", email: " ", rank: "", riotId: "A#1" },
        null
      )
    ).toStrictEqual({
      aliases: [],
      discordUsername: null,
      expectedEmail: null,
      rankId: null,
      riotId: "A#1",
    });
  });
});

const deleteButtons = (page: HTMLElement): HTMLButtonElement[] =>
  [...page.querySelectorAll<HTMLButtonElement>("tbody button")].filter(
    (button) => text(button)?.startsWith("Delete")
  );

describe("deleting a player", () => {
  beforeEach(() => {
    localStorage.setItem("lang", "en");
    TestBed.configureTestingModule({ providers: testProviders() });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
    vi.restoreAllMocks();
  });

  it("is only for a platform admin, and only a player who never played", async () => {
    const admin = rendered(await openPlayers());

    expect(deleteButtons(admin)).toHaveLength(0);
  });

  it("deletes after asking, then lists the players again", async () => {
    const harness = await openPlayers([], { ...ME, platformAdmin: true });
    const page = rendered(harness);
    const confirm = vi.spyOn(globalThis, "confirm").mockReturnValue(true);

    expect(deleteButtons(page).map((button) => text(button))).toStrictEqual([
      "Delete Wren#EUW",
    ]);

    deleteButtons(page)[0]?.click();

    const deleted = await vi.waitFor(() =>
      http.expectOne("/api/platform/organizations/alsace-arena/players/wren")
    );

    expect(confirm).toHaveBeenCalledOnce();
    expect(deleted.request.method).toBe("DELETE");
    deleted.flush(null);
    await vi.waitFor(() =>
      http
        .expectOne((request) => request.url === API)
        .flush(PLAYERS.slice(0, 1))
    );
    await vi.waitFor(() => {
      harness.detectChanges();
      expect(text(page.querySelector("[role=status]"))).toBe(
        "Wren is deleted."
      );
    });
  });
});
