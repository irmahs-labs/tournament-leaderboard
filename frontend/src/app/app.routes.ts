import type { Routes } from "@angular/router";

import { accountGuard } from "./account/account-guard";
import { adminGuard } from "./admin/admin-guard";
import { HomePage } from "./home/home";
import { OrgShell } from "./layout/org-shell";
import { PlatformShell } from "./layout/platform-shell";
import { LEGAL_PAGES } from "./legal/legal-pages";
import { NotFoundPage } from "./not-found/not-found";
import { platformGuard } from "./platform/platform-guard";
import { seasonsResolver } from "./results/current-season";
import { LeaderboardPage } from "./results/leaderboard/leaderboard";
import { MatchPage } from "./results/match/match";
import { MatchesPage } from "./results/matches/matches";
import { PlayerPage } from "./results/player/player";
import { PlayersPage } from "./results/players/players";
import { organizationResolver } from "./shared/organization";

export const routes: Routes = [
  {
    children: [
      { component: LeaderboardPage, path: "" },
      { component: MatchesPage, path: "matches" },
      { component: MatchPage, path: "matches/:match" },
      { component: PlayersPage, path: "players" },
      { component: PlayerPage, path: "players/:player" },
      {
        canActivate: [accountGuard],
        loadComponent: () => import("./claim/claim").then((m) => m.ClaimPage),
        path: "claim",
      },
      // The link admins share to invite players: the claim page, joining at once.
      {
        canActivate: [accountGuard],
        data: { join: true },
        loadComponent: () => import("./claim/claim").then((m) => m.ClaimPage),
        path: "join",
      },
      {
        canActivate: [accountGuard],
        loadComponent: () =>
          import("./my-matches/my-matches").then((m) => m.MyMatchesPage),
        path: "me/matches",
      },
      { path: "me/seasons", redirectTo: "me/matches" },
      {
        canActivate: [adminGuard],
        children: [
          { path: "", pathMatch: "full", redirectTo: "scores" },
          {
            loadComponent: () =>
              import("./admin/scores/scores").then((m) => m.ScoresAdminPage),
            path: "scores",
          },
          {
            loadComponent: () =>
              import("./admin/players/players").then((m) => m.PlayersAdminPage),
            path: "players",
          },
          {
            loadComponent: () =>
              import("./admin/seasons/seasons").then((m) => m.SeasonsAdminPage),
            path: "seasons",
          },

          {
            loadComponent: () =>
              import("./admin/schedule/schedule").then(
                (m) => m.ScheduleAdminPage
              ),
            path: "schedule",
          },
          {
            loadComponent: () =>
              import("./admin/roster/roster").then((m) => m.RosterAdminPage),
            path: "matches/:match/roster",
          },
          {
            loadComponent: () =>
              import("./admin/scoring/scoring").then((m) => m.ScoringAdminPage),
            path: "scoring",
          },
          {
            loadComponent: () =>
              import("./admin/members/members").then((m) => m.MembersAdminPage),
            path: "members",
          },
          {
            loadComponent: () =>
              import("./admin/branding/branding").then(
                (m) => m.BrandingAdminPage
              ),
            path: "branding",
          },
          {
            loadComponent: () =>
              import("./admin/claims/claims").then((m) => m.ClaimsAdminPage),
            path: "claims",
          },
        ],
        path: "admin",
      },
    ],
    component: OrgShell,
    path: "org/:slug",
    resolve: { organization: organizationResolver, seasons: seasonsResolver },
    runGuardsAndResolvers: "pathParamsChange",
  },
  {
    children: [
      { component: HomePage, path: "", pathMatch: "full" },
      {
        loadComponent: () =>
          import("./sign-in/sign-in").then((m) => m.SignInPage),
        path: "sign-in",
      },
      {
        canActivate: [platformGuard],
        loadComponent: () =>
          import("./platform/platform").then((m) => m.PlatformPage),
        path: "platform",
      },
      {
        canActivate: [platformGuard],
        loadComponent: () =>
          import("./bug-reports/bug-reports").then((m) => m.BugReportsPage),
        path: "platform/bug-reports",
      },
      {
        canActivate: [accountGuard],
        loadComponent: () =>
          import("./bug-reports/report-bug").then((m) => m.ReportBugPage),
        path: "report-a-bug",
      },
      {
        canActivate: [accountGuard],
        loadComponent: () =>
          import("./account/account").then((m) => m.AccountPage),
        path: "account",
      },
      {
        loadComponent: () => import("./help/help-page").then((m) => m.HelpPage),
        path: "help",
      },
      {
        loadComponent: () => import("./join/join").then((m) => m.JoinPage),
        path: "join",
      },
      {
        loadComponent: () => import("./join/join").then((m) => m.JoinPage),
        path: "join/:code",
      },
      ...LEGAL_PAGES.map((page) => ({
        data: { page },
        loadComponent: () =>
          import("./legal/legal-page").then((m) => m.LegalPage),
        path: page,
      })),
      { component: NotFoundPage, path: "not-found" },
      { component: NotFoundPage, path: "**" },
    ],
    component: PlatformShell,
    path: "",
  },
];
