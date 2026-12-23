# Context graph

A map of the rewrite: what each part is, what it depends on, and what's built so far. Keep it
current: any pull request that adds, removes or reconnects a package, endpoint, table, screen,
workflow or phase updates this file in the same pull request.

Last updated: 2026-12-17, with the API described in OpenAPI.

## System

```mermaid
flowchart LR
    browser[Browser<br/>Angular SPA] -->|HTTPS| cf[Cloudflare]
    cf --> caddy[Shared Caddy<br/>irmahs-labs/proxy]
    caddy -->|proxy network :8080| app[Spring Boot jar<br/>API + Angular files]
    app -->|JDBC as leaderboard_app| db[(Postgres 17<br/>internal network)]
    app -->|OAuth 2 / OIDC| google[Google sign-in]
    flyway[Flyway, as leaderboard_owner] --> db
```

Every answer has a Content-Security-Policy (`security/ContentSecurityPolicy`): pages run and load
only this site's own files. Its nonce lets Cloudflare's bot check through, and `inlineCritical:
false` in angular.json keeps the build from putting a script inside the page.

## Repository

```mermaid
flowchart TD
    root[pom.xml<br/>parent, Spring Boot 4.1, Java 21] --> fe[frontend/<br/>Angular 22]
    root --> be[backend/<br/>Spring Boot]
    fe -->|jar with static/| be
    be --> mig[db/migration<br/>Flyway scripts]
    deploy[deploy/<br/>db-init, rollout.sh, README] --> prod[compose.prod.yaml]
    ci[.github/workflows/ci.yml<br/>mvnw verify + SonarQube Cloud] --> root
    rel[.github/workflows/release.yml<br/>release-please: a release pull request on main; merged, it tags vX.Y.Z and sets version.txt] -->|"starts CI on its pull request"| ci
    ci -->|"after build, on a push to main"| dep[.github/workflows/deploy.yml<br/>dump, rollout.sh: the new app beside the old, then the old stopped; health check through Caddy]
    dep --> prod
```

## Backend packages

`dev.irmahs.leaderboard.*`. An arrow means "imports from".

```mermaid
flowchart LR
    security --> accounts
    accounts --> events
    accounts --> members
    accounts --> organizations
    tenancy --> organizations
    players --> organizations
    players --> ranks
    seasons --> organizations
    matches --> seasons
    scoring --> seasons
    scoring --> stats
    stats --> matches
    stats --> organizations
    stats --> players
    stats --> ranks
    stats --> scoring
    stats --> seasons
    team --> accounts
    team --> members
    team --> organizations
    founding --> accounts
    founding --> members
    founding --> organizations
    platform --> accounts
    bugreports --> accounts
    bugreports --> security
    presence --> security
    platform --> members
    platform --> organizations
    claims --> accounts
    claims --> members
    claims --> organizations
    claims --> players
    rosters --> accounts
    rosters --> matches
    rosters --> members
    rosters --> organizations
    rosters --> players
    rosters --> seasons
    rosters --> events
    notices --> accounts
    notices --> events
    notices --> matches
    notices --> members
    notices --> rosters
    claims --> events
    platform --> events
    seasons --> events
    stats --> events
    team --> events
    team --> security
    organizations --> events
    system
    openapi
```

Packages whose endpoints have refusals of their own also import `openapi`, for `@Refuses`; those
arrows are left out.

| Package | Holds |
|---|---|
| `accounts` | `AppUser`, `GoogleProfile`, `AccountService` (sign-in, initial memberships, platform admins, deleting an account unless it owns an organisation, then every session of it, on every device, and the Discord username on its player profiles), `AccessProperties`, `InvitationService` + `InvitationController` (player profiles whose expected email is the account's: listed in `/api/me`, and nothing is linked, nor shown to the admins, until the person accepts; accepting joins and links, declining clears the email), `IdentityService` (the account's Riot ID and Discord: changed on every linked profile at once, given to a profile when it's linked, taken from the first one), `MeController` (`GET` and `DELETE /api/me`, signing out after a deletion; `PUT /api/me/identity`; `/api/me` lists active memberships and, apart, suspended ones) |
| `members` | `OrganizationMember` (role ADMIN or PLAYER, one owner), `Membership` |
| `organizations` | `Organization` (with its `SocialLinks`), `OrganizationService` (`requireActive`, `recordActivity`), `OrganizationView`, `BrandingService` (names, language, accent, places per match, links checked by `SocialSite`; the logo, told apart by its bytes), `OrganizationLogo`, the public org and logo endpoints, `BrandingController` |
| `security` | `SecurityConfig` (CSRF for SPAs, 401 on `/api/**`, Google sign-in ending on the Angular `/sign-in`), `GoogleUserService` (verified email only), `OrgAccess` (`@orgAccess.isAdmin`: the organisation's admins, and platform admins, who run every organisation; `/api/orgs/*/me/**` needs sign-in, even to read), `SessionConfig` (sessions in the database through Spring Session JDBC, so deploys don't sign anyone out; 15 minutes to finish signing in, then 30 days after the last request; an attribute a new version can't read signs that person out instead of failing), `ForeignSessionCookieFilter` (before Spring Session: hides a JSESSIONID that isn't a Base64 UUID, such as another irmahs.dev app's, which made the session lookup fail with a 500 on every page), `ClientAddress` (the visitor's address: Cloudflare's CF-Connecting-IP, else the connection's, since Caddy trusts no proxy and X-Forwarded-For is Cloudflare's; an IPv6 one counts as its /64 network), `RateLimit` (so many requests per address in a window of time, in memory), `RateLimitFilter` + `RateLimitProperties` (per address and minute, before Spring Security: 30 Google sign-in starts and ends, 120 API changes, 1,200 API reads; 429 with Retry-After beyond; `OnlineCount` holds 200 open pages at most per address), `RequestSizeFilter` (413 for a body over 1 MB, before anything reads it into memory); no request is saved for after sign-in (`NullRequestCache`), so a signed-out call keeps no session |
| `tenancy` | `OrganizationScopeFilter` + `OrganizationScopedTransactionManager`: sets `app.organization_id` per transaction for row-level security |
| `players` | `Player`, `PlayerAlias`, `AliasKind`, `RiotIds` (Riot's Name#TAG format, required for a new or changed Riot ID: adding a player, renaming one, a new player on Scores, creating one's profile, My account; one saved before stays as it is), `PlayerAdminService` (search, add, edit, a Google email expected in advance seen by admins only, which an admin can't set to their own while another admin exists (403); `rerank` for a linked player; a linked player's Riot ID and Discord are refused to admins (409) and the list marks them `linked`; rename keeps the old Riot ID as an alias), `PlayerController` (the public list: Riot ID and aliases; Discord only for admins and members claiming) |
| `ranks` | `Rank`, public rank list |
| `seasons` | `Season` (rules, bonuses, shape, KDA points), `Stat` (`isCountable`; `PLACE` and `HONOURS` among them), `StatRule` (recorded, points per unit), `SeasonBonus`, `BonusAward` (HIGHEST, LOWEST, MANUAL, TOP_WINNER, TOP_LOSER, AT_LEAST), `PlatformDefaults`, `Points` (points as the API writes them), `RulesSnapshot` (a season's rules on their own), `NextSeasonRules` (rules kept for the next season, as JSON) and `NextSeasonRulesController`, `SeasonService` (public), `SeasonAdminService` |
| `matches` | `Match` (planned day, time, place, reply-by date, places, automatic moves, lock, called off), `Game` and their repositories; `lockById` locks a match's row for every roster change |
| `scoring` | `ScoringService` (the only place points are computed: per game, a match or season adding up its games; a stat not recorded doesn't count), `BonusCalculator` (HIGHEST/LOWEST, MVP/SVP from the place, AT_LEAST; ties all win; nothing from a stat not recorded) |
| `stats` | `GameStat`, `StatLine`, `PlayerTally`, `SeasonResultsService` (public results; each standing carries the player's current rank), `ScoresService` (Enter scores, 20 players a game at most), `RulesAdminService` (the Scoring screen: changes a season's rules and works out every saved game's automatic bonuses again; adds the admins' own bonuses, coded from their name, and removes bonuses with their awards; a finished season's rules can't change) |
| `founding` | `FoundingService` (anyone signed in creates an organisation and owns it: address checked and not reserved, 3 owned at most except for platform admins, 409 when taken), `FoundingController` |
| `bugreports` | `BugReport` (bug_reports), `BugReportService` (anyone signed in sends one: message up to 2,000 characters, the page when it's an address on this site, the build's version and the browser's User-Agent; 5 an hour per account, in memory; the platform admin lists them with who sent them and deletes each once dealt with; they go with the account), `BugReportController` (`POST /api/bug-reports`; `GET /api/platform/bug-reports`, `DELETE /api/platform/bug-reports/{id}`) |
| `platform` | `PlatformService` (platform admins only: every organisation with its owner, members, activity and whether the home page features it; choosing the one it features, one at a time; suspending and reactivating; deleting one once its name is typed, asking again when it has games or other admins; deleting a player who never played, in any organisation), `Deletions` (games and admins per organisation; deleting an organisation with its games, players, seasons and members, or a player with their aliases, claims and answers, through JDBC), `PlatformController` |
| `claims` | `PlayerClaim` (player_claims), `ClaimService` (join as a player; claim an unclaimed player with a note; cancel; creating one's own profile with no admin (the account's Riot ID and Discord when it has them; refused while a claim waits or the Riot ID is taken); the admins' queue; accepting links the member and declines the other claims for that player, and is refused for a member already linked; one still waiting is cancelled when its member accepts an invitation (the event `InvitationAccepted`); nobody accepts their own while another admin exists, the only admin's is marked self-approved; the linked player edits their own details), `ClaimController` |
| `rosters` | `Attendance` (match_attendance: CONFIRMED, WAITING or DECLINED, from the app, an admin or the waiting list), `MatchPlaces` (a match's places and waiting list, for the three services below: locks the match's row, writes an answer down; when a place frees up (a confirmed player leaves, a place is added, automatic moves or the match back on, the roster unlocked) the first player waiting takes it unless locked or decided by hand, publishing `MovedUp`), `ScheduleService` (the season's schedule; planning, calling off; places, set with the plan, never below those confirmed; a match planned, moved or called off publishes `MatchChanged`), `RosterService` (a match's roster with every player of the organisation who hasn't answered, as available; an admin moving anyone, even without an account or once locked, never past the places; locking; reordering the waiting list; reminding those who haven't answered, by an admin or by `ReplyByReminders` two days before the reply-by date, once per match, publishes `Reminded`), `MyMatchesService` (a player's upcoming matches in every season under way and their answer: a place while there is one and nobody waiting, the waiting list after that, first come first served), `RosterController` |
| `events` | What other packages tell `notices` about, published in the same transaction as the change: `AdminChanged` (scores, seasons, rules, branding, members), `ClaimSent`, `ClaimAnswered`, `MatchChanged`, `OrganizationStatusChanged`; and `AccountDeleted`, for `team` to revoke invites |
| `notices` | `NoticeStore` (notifications, through JDBC: a jsonb of details), `NoticeKind`, `NoticeService` (turns events into notices for the players linked to an account, or the admins but not the one who made the change; a match change waits 10 minutes and replaces one not shown yet, so a planned then moved match is one notice; read notices are forgotten after 90 days, unread ones after a year), `NoticeController` (`GET /api/me/notifications`, the latest 50 and the unread count; `POST /api/me/notifications/read`) |
| `team` | `Invite` (organization_invites; only a hash of the code), `InviteCodes` (8 characters without look-alikes, SHA-256), `TeamService` (the Members screen: roles, removal, ownership (handed on by the owner, or by a platform admin, also for an organisation without one), admin invites, revoked once the admin who made them, or the person they are for, is removed, made a player or deletes their account, and deleted a week after they expire), `JoinService` (what a code is for; using it, its row locked), `MembershipController` (leaving an organisation, never as its owner), `CodeLookupLimit` (10 lookups a minute per address, from `ClientAddress`, in memory) |
| `presence` | `OnlineCount` (open pages, in memory only; changes sent at most once a second, a heartbeat every 25 s), `GET /api/online` as server-sent events |
| `openapi` | `OpenApiConfig` (the API described in OpenAPI 3.1 by springdoc, from the controllers and, through therapi, their Javadoc: a method's first sentence is its summary, `@param` describes a parameter or a record's field; adds what endpoints share: sign-in and CSRF, common refusals, tags, `/api/logout`), `@Refuses` (a refusal particular to one endpoint). `OpenApiIT` fails when an endpoint or parameter isn't described, or the description is wrong about who needs to sign in |
| `system` | `/api/version` (the build's version, shown in the footer); `UnknownPageResolver` (a browser on an address nobody serves gets the app's Not found page with a 404; the API and files keep JSON problems); `SpaController` forwards the Angular router's addresses (`/org/**` (the claim page included), `/not-found`, `/platform`, `/platform/bug-reports`, `/report-a-bug`, `/account`, `/join`, `/join/*`, `/sign-in`, `/help`, `/legal`, `/privacy`, `/cookies`, `/terms`) to `index.html` ; `StaticAssetCaching` lets browsers and Cloudflare keep the build's hashed scripts, stylesheets and fonts for a year, while `index.html` and the translations stay uncached; `StrictRequests` answers 400 to values no form sends (a null in a list, a zero character, a date outside the years 1 to 9999) |

## API

Admin routes need `@orgAccess.isAdmin(#slug, authentication)` and a CSRF token on changes.

```mermaid
flowchart LR
    subgraph public[Public GET]
        v["/api/version"]
        oa["/api/openapi, /api/openapi.yaml: this API in OpenAPI"]
        on["/api/online (event stream)"]
        r["/api/ranks"]
        fe["/api/featured: the organisation a platform admin chose, 204 without one or while it's suspended"]
        o["/api/orgs/{slug}"]
        lo["/api/orgs/{slug}/logo: kept a year, its address changes with it"]
        sl["…/seasons"]
        sr["…/seasons/{n}/rules"]
        lb["…/seasons/{n}/leaderboard, /summary"]
        ml["…/seasons/{n}/matches, /matches/{m}"]
        ps["…/seasons/{n}/players/{id}: a player's season match by match"]
        pl2["/api/orgs/{slug}/players"]
    end
    subgraph signedin[Signed in]
        me["/api/me: GET, DELETE (delete my account); /api/me/identity: PUT (Riot ID and Discord everywhere); /api/me/invitations/{player}: POST (accept), DELETE (decline)"]
        lv["/api/orgs/{slug}/membership: DELETE (leave)"]
        acc["/api/invites/{code}/accept: POST"]
        fo["/api/orgs: POST, create an organisation"]
        cl["/api/orgs/{slug}/membership: POST (join); /claim: GET, POST, DELETE; /claim/players: GET; /claim/player: PUT (my rank here); /players/me: POST (create my profile)"]
        mm["/api/orgs/{slug}/me/matches: GET; /matches/{id}/attendance: PUT"]
        nt["/api/me/notifications: GET; /read: POST"]
        pl["/api/platform/organizations: GET; /{slug}/status: PUT; /{slug}/featured: PUT; /{slug}: DELETE; /{slug}/players/{id}: DELETE (platform admins)"]
        bug["/api/bug-reports: POST, 5 an hour; /api/platform/bug-reports: GET, /{id}: DELETE (platform admins)"]
    end
    jv["/api/invites/{code}: GET, public, 10 a minute"]
    subgraph admin["Admin: /api/orgs/{slug}/admin"]
        ap["players: GET ?q, POST, PUT /{id}"]
        br["branding: PUT; logo: PUT (the image as the body), DELETE"]
        cq["claims: GET ?status=, POST /{id}/accept, POST /{id}/decline"]
        tm["members: GET, PUT /{user}/role, DELETE /{user}, POST /{user}/ownership; invites: POST, DELETE /{id}"]
        as["seasons: POST, PUT /{n}"]
        ru["seasons/{n}/rules: PUT ?apply=current|next, POST /platform-defaults, POST /bonuses, DELETE /bonuses/{code}"]
        nx["next-season-rules: GET, DELETE"]
        sc["seasons/{n}/matches/{m}/games/{g}: GET, PUT, DELETE, /previous-roster"]
        bc["seasons/{n}/bonus-check: POST"]
        sch["seasons/{n}/schedule: GET; /schedule/{m}: PUT; matches/{id}/roster: GET, PUT and DELETE /{player}; /waiting: PUT (order); /remind: POST; /lock: POST, DELETE"]
    end
    r --> ranks
    oa --> openapi
    on --> presence
    o & lo & br --> BrandingService
    sl & sr --> SeasonService
    lb & ml & ps --> SeasonResultsService
    pl2 --> players
    me --> AccountService
    nt --> NoticeService
    lv --> TeamService
    fe --> BrandingService
    fo --> FoundingService
    cl & cq --> ClaimService
    mm --> MyMatchesService
    sch --> ScheduleService & RosterService
    pl --> PlatformService
    bug --> BugReportService
    tm --> TeamService
    jv & acc --> JoinService
    ap --> PlayerAdminService
    as --> SeasonAdminService
    sc & bc --> ScoresService
    ru --> RulesAdminService
    nx --> NextSeasonRules
```

## Data model

Flyway: `V2026_11_10_1__schema.sql` (all tables), `V2026_11_13_1__row_level_security.sql`
(policy `organization_isolation` on players, seasons, matches, organization_members,
organization_invites and organization_logos), `V2026_11_18_1__drop_avatar_url.sql` (the Google
picture isn't kept: data minimisation), `V2026_11_19_1__weighted_scoring.sql`,
`V2026_11_19_2__social_links.sql` (six `*_url` columns on organizations, https only),
`V2026_11_20_1__player_claims.sql` (player_claims, one waiting per member, with the same policy),
`V2026_11_20_2__expected_email.sql` (players.expected_email, once per organisation), `V2026_11_20_3__account_identity.sql` (app_users.riot_id and discord_username, filled from each linked account's first profile), `V2026_11_20_4__rank_colours.sql` (a colour per Valorant tier, for ranks that had none), `V2026_11_20_5__jpeg_logos.sql` (organization_logos also takes image/jpeg), `V2026_11_20_6__sessions.sql` (spring_session and spring_session_attributes, Spring Session's own schema), `V2026_11_20_7__season_sign_ups.sql` (seasons.signup_open; season_registrations, with the same policy; dropped by `V2026_11_23_1__drop_season_sign_ups.sql` once sign-ups were replaced by answering each match), `V2026_11_22_1__match_schedule.sql` (matches' start time, place, reply-by date, places, lock and status; match_attendance, with the same policy), `V2026_11_22_2__waiting_list_moves.sql` (matches.auto_promote), `V2026_11_22_3__notices.sql` (notifications, with the same policy; matches.reminded_at), `V2026_11_23_1__drop_season_sign_ups.sql` (drops season_registrations and seasons.signup_open), `V2026_12_02_1__bug_reports.sql` (bug_reports, deleted with the account that sent them; no organisation, so no policy), `V2026_12_22_1__featured_organization.sql` (organizations.is_featured, one at most: the home page's example, Alsace Arena to start with), `V2026_12_23_1__invited_emails_out_of_notices.sql` (takes the invited emails out of the notices about invites; new ones leave them out).

```mermaid
erDiagram
    organizations ||--o{ organization_members : has
    app_users ||--o{ organization_members : is
    app_users ||--o{ bug_reports : sends
    organizations ||--o{ organization_invites : sends
    organizations ||--o| organization_logos : shows
    spring_session ||--o{ spring_session_attributes : holds
    organizations ||--o{ players : has
    ranks ||--o{ players : "current rank"
    players ||--o{ player_aliases : "also known as"
    players |o--o| organization_members : "linked to"
    players ||--o{ player_claims : "claimed in"
    app_users ||--o{ player_claims : sends
    organizations ||--o{ seasons : runs
    seasons ||--o{ season_stat_rules : records
    seasons ||--o{ season_bonuses : awards
    seasons ||--o{ matches : has
    matches ||--o{ match_attendance : "answered for"
    players ||--o{ match_attendance : answers
    matches ||--o{ games : has
    games ||--o{ game_stats : "one line per player"
    players ||--o{ game_stats : plays
    game_stats ||--o{ game_stat_bonuses : wins
    season_bonuses ||--o{ game_stat_bonuses : "won as"
```

Mapped as collections rather than
entities: `season_stat_rules` (a map on `Season`) and `game_stat_bonuses` (a many-to-many on
`GameStat`).

## Frontend

`frontend/src/app`, organised by feature like the backend: `shared/` for what every feature uses,
`layout/` for the two shells, then one folder per feature. Solid arrows exist; dashed ones are
planned.

```mermaid
flowchart TD
    app[App<br/>starts ThemeService, LanguageService, SessionService] --> routes[app.routes.ts]
    routes -->|"/org/:slug, organizationResolver"| shell[OrgShell<br/>accent, language, title, season]
    routes -->|"/, /account, /platform, /platform/bug-reports, /report-a-bug, /sign-in, /help, /join, /join/:code, /legal, /privacy, /cookies, /terms, /not-found, **"| platform[PlatformShell<br/>platform name and red]
    platform --> home[HomePage /<br/>what it does, create an organisation, the featured one]
    home -->|"GET /api/featured, POST /api/orgs"| foundApi["/api/featured, /api/orgs"]
    platform --> padmin[PlatformPage /platform, platformGuard<br/>counts, search, every organisation, choose the one on the home page, suspend or reactivate, delete (asking again when not empty)]
    padmin -->|"GET, PUT …/status, PUT …/featured, DELETE"| platformApi["/api/platform/organizations"]
    padmin --> bugs[BugReportsPage /platform/bug-reports, platformGuard<br/>every report, newest first, with who, page, version and browser; delete once dealt with]
    bugs -->|"GET, DELETE"| bugApi["/api/platform/bug-reports"]
    platform --> report[ReportBugPage /report-a-bug, accountGuard<br/>what went wrong, sent with the page it came from]
    report -->|POST| sendBugApi["/api/bug-reports"]
    platform --> acct[AccountPage /account, accountGuard<br/>profile, invitations to accept or decline, Riot ID and Discord for every organisation, sign out, organisations and leaving, deleting the account]
    acct -->|"PUT /api/me/identity, POST and DELETE /api/me/invitations/{player}, DELETE /api/me, DELETE …/membership"| accountApi["/api/me, /api/orgs/{slug}/membership"]
    platform --> si[SignInPage<br/>Google, your organisations, sign out, create one]
    platform --> legal[LegalPage<br/>legal notice, privacy, cookies, terms]
    platform --> help[HelpPage /help<br/>questions for players, admins and one's account, each opening on its own]
    platform --> nf[NotFoundPage<br/>or, for its members, 'this organisation is suspended']
    platform --> join[JoinPage /join/:code<br/>what the code is for, sign in with the invited account, accept; or type a code]
    shell --> header[SiteHeader<br/>skip link; one top row on every page: the platform's mark and name, the organisation as a breadcrumb switching to the others one joined (or My organisations), online count, season, one EN / FR button, a light/dark pill switch, a notices bell with the unread count opening NoticesPanel over the page (every organisation's notices, newest first, each linking to its page; opening it marks them read), Sign in or the account menu (Your account, Platform admin, Sign out); inside an organisation a second row of tabs keeping ?season= (My matches for members; Scores, Schedule, Seasons, Scoring, Players, Members, Claims and Branding on admin pages) and a Site | Admin switch for admins; on a phone the tabs, the season, language and theme go in a menu]
    shell --> footer[SiteFooter<br/>org name and its social links; credit, Help, Report a bug (saying from which page) and the legal pages, GitHub, Contact and the version running (from /api/version, linked to its release notes) on three centred lines]
    platform --> header
    platform --> footer
    shell -->|"organisation, ?season="| current[CurrentSeason]
    current -->|GET| seasonsApi["…/seasons"]
    header -->|season picker| current
    si -->|"leaves for"| google["/oauth2/authorization/google"]
    google -->|"back to /sign-in, then the page sign-in began on"| si
    header -->|event stream| online[OnlineService] -->|GET| onlineApi["/api/online"]
    header --> notices[NoticesService<br/>every 60 s while signed in] -->|GET, POST read| ntApi["/api/me/notifications"]
    header --> session[SessionService] -->|GET /api/me, POST /api/logout| meApi["/api/me"]
    shell --> lb["LeaderboardPage<br/>top three, tiles, how points are counted; Join for non-members"]
    lb --> table[StandingsTable]
    lb --> current
    lb -->|GET| lbApi["…/seasons/{n}/leaderboard, /summary, /rules"]
    table --> pill[RankPill]
    lb --> pill
    shell -->|"/org/:slug/players"| plp["PlayersPage<br/>a card per player, search, sort, rank filter"]
    lb -->|Join| clp
    madm -->|"shares /org/:slug/join"| clp
    shell -->|"/org/:slug/claim and /org/:slug/join, accountGuard"| clp["ClaimPage<br/>join (at once on /join), pick your profile, note, wait or cancel; or create one; already linked: to My matches"]
    shell -->|"/org/:slug/me/matches, accountGuard (/me/seasons redirects)"| mym["MyMatchesPage<br/>the upcoming matches of every season under way, by season: I'm in, Can't make it"]
    mym -->|"GET, PUT attendance"| mmApi["…/me/matches, …/matches/{id}/attendance"]
    mys -->|"GET, PUT"| mmApi["…/me/matches, …/matches/{id}/attendance"]
    shell -->|"/org/:slug/players/:player?season="| pp["PlayerPage<br/>standing, the player ahead, averages, points per match, matches; on one's own, You and My rank"]
    shell -->|"/org/:slug/matches"| mt["MatchesPage<br/>a card per match, its MVP"]
    mt --> current
    mt -->|GET| mtApi["…/seasons/{n}/matches"]
    shell -->|"/org/:slug/matches/:match?season="| md["MatchPage<br/>MVP, stat leaders, games, overall or one game, averages or totals"]
    md --> current
    md --> table
    md -->|GET| mdApi["…/seasons/{n}/matches/{m}"]
    shell -->|"/org/:slug/admin, adminGuard"| guard[adminGuard<br/>admins and platform admins; others to sign-in or the public pages]
    guard --> sadm["ScoresAdminPage /admin/scores?season=&match=&game=<br/>one game at a time, previous game's players, check bonuses"]
    sadm -->|"GET, PUT, DELETE, /previous-roster, POST bonus-check"| scoresApi["…/admin/seasons/{n}/matches/{m}/games/{g}"]
    sadm -->|GET| sadmApi["…/seasons/{n}/rules, /matches; …/admin/players"]
    sadm --> current
    guard --> padm["PlayersAdminPage /admin/players<br/>add, search, edit inline; a platform admin deletes one who never played"]
    padm -->|GET ?q, POST, PUT| playersApi["…/admin/players"]
    padm -->|DELETE| platformApi
    padm -->|GET| ranksApi["/api/ranks"]
    padm --> pill
    guard --> seadm["SeasonsAdminPage /admin/seasons<br/>list, edit inline (close, reopen), start the next season"]
    seadm -->|POST, PUT /n| seasonsAdminApi["…/admin/seasons"]
    guard --> scadm["ScoringAdminPage /admin/scoring?season=<br/>Record switches, points per stat, KDA, win, bonuses (add, remove), formula preview, apply to this season or the next only"]
    scadm -->|"GET …/rules, PUT, POST /platform-defaults, POST and DELETE /bonuses"| recordApi["…/admin/seasons/{n}/rules"]
    guard --> madm["MembersAdminPage /admin/members<br/>the players' join link to copy, invite an admin, waiting invites, roles, remove, ownership"]
    madm -->|"GET, PUT, POST, DELETE"| teamApi["…/admin/members, …/admin/invites"]
    seadm --> suadm
    guard --> schadm["ScheduleAdminPage /admin/schedule?season=<br/>every match: plan, edit, call off, how full"]
    schadm -->|"GET, PUT"| schApi["…/admin/seasons/{n}/schedule"]
    schadm --> rosadm["RosterAdminPage /admin/matches/:match/roster<br/>confirmed, waiting list (reorder), can't make it, every available player (searchable); move anyone, places, automatic moves, remind, lock"]
    rosadm -->|"GET, PUT, DELETE, POST; places through the schedule"| rosApi["…/admin/matches/{id}/roster, /lock"]
    guard --> cadm["ClaimsAdminPage /admin/claims<br/>Waiting, Accepted, Declined; accept, decline with a reason"]
    guard --> badm["BrandingAdminPage /admin/branding<br/>names, language, logo, accent with its contrast, places per match, social links"]
    badm -->|"PUT, DELETE; then CurrentSeason.show"| brandApi["…/admin/branding, …/admin/logo"]
    seadm --> current
    scadm --> current
    resolver[organizationResolver] -->|GET| orgApi["/api/orgs/{slug}"]
    shell --- resolver
```

| Folder | Holds |
|---|---|
| `shared/` | `ThemeService` (dark or light, the accent's CSS variables), `colour.ts` (WCAG contrast and mixing, the palettes, readable rank colours), `LanguageService` (EN or FR; numbers, dates, plurals and Valorant rank names, such as Immortel, in the language on screen), `VersionService` (the version running, asked once from `/api/version`; `releaseNotes` links a release to its GitHub notes), `OnlineService` (the header's count of open pages), `SessionService` (who is signed in, `canAdmin`, `meOrSignIn` for the guards, one `/api/me` request at a time, Google sign-in with a safe return address, sign-out), `organization.ts` (`organizationResolver`, `fullName`, `initials`), `storage.ts` (local and session storage that survives being blocked), `RankPill`, `riot-id.ts` (`RiotId`, a Riot ID with everything from its first # in a lighter grey, used wherever one is shown in full; `splitRiotId`; `isRiotId`, checking as the API does) |
| `layout/` | `OrgShell` (an organisation's pages), `PlatformShell` (sign-in and Not found), `SiteHeader`, `SiteFooter`, page layout |
| `results/` | The public results: `api.ts` (the API's shapes), `CurrentSeason` (the organisation's seasons, newest first, the one picked with `?season=`, `reload()` after an admin change, `adminApi` (the admin pages' API address), `show()` for the organisation after Branding saves it; its seasons are fetched by slug only; `seasonsResolver` passes the slug from the address so they load alongside the organisation, not after it), `stats.ts` (stat columns with K, D and A folded into KDA, decimals, the points formula without bonuses nobody can win, Riot ID name and tag), `StandingsTable` (a season's or a match's averages or totals, or one game's lines; clicking a number column's heading sorts by it, highest first, then lowest), `leaderboard/`, `matches/` (`MatchesPage`), `players/` (`PlayersPage`; `players-list.ts`: cards, search, sorts, tiers), `player/` (`PlayerPage`, `barsOf`, `kdaOf`), `match/` (`MatchPage`, `match-stats.ts`: a game's lines as standings, the stat leaders) |
| `admin/` | `adminGuard`, `api.ts` (the admin API's shapes), `players/` (`PlayersAdminPage`: aliases typed as one line, a previous Riot ID keeps its kind), `action.ts` (`AdminAction`: one change at a time, then a status line), `seasons/` (`SeasonsAdminPage`, `problemOf` checking details as the API does), `scoring/` (`ScoringAdminPage`; `scoring-form.ts`: the rules as typed, `problemOf` and `inputOf`, `previewOf` for the formula, `newBonusProblem` and `newBonusInput`; locked for a finished season), `members/` (`MembersAdminPage`, the invite message to copy), `claims/` (`ClaimsAdminPage`), `schedule/` (`ScheduleAdminPage`, `planProblem`, `planInput`), `roster/` (`RosterAdminPage`, `availableMatching`, `MOVES`), `branding/` (`BrandingAdminPage`, `problemOf` and `linkAllowed` checking as the API does), `scores/` (`ScoresAdminPage`; `scores-form.ts`: lines as typed, stat boxes parsed with a decimal comma, an empty place taken from the line's number, the request) |
| `home/` | `HomePage` (the form kept in session storage across Google sign-in), `slugFrom`, `foundingProblem` |
| `bug-reports/` | `ReportBugPage` (Report a bug), `BugReportsPage` (the platform admin's list), `api.ts` (`BugReport`, `reportedPage`: only an address on this site) |
| `platform/` | `PlatformPage`, `platformGuard` (platform admins only; others see Not found), `matching` (search by name, address or owner's email) |
| `account/` | `AccountPage` (Riot ID and Discord for every organisation, typing DELETE to delete), `accountGuard` (signed in only) |
| `claim/` | `ClaimPage` (claim a profile, or create one), `api.ts` (claims' shapes, `matchingPlayers`) |
| `my-matches/` | `MyMatchesPage`, `bySeason`, `api.ts` |
| `sign-in/` | `SignInPage` |
| `join/` | `JoinPage`, `stepOf` (sign in, accept, wrong account, expired, used, revoked, accepted), `tidyCode` |
| `help/` | `HelpPage` and `help-content.ts`: the questions and answers, in English and French |
| `legal/` | `LegalPage` and `legal-content.ts`: the legal notice, privacy policy, cookie policy and terms, in English and French, one route each; `legal-pages.ts` holds the page list and contact address, so the footer and routes don't load the texts |
| `not-found/` | `NotFoundPage` |
| `testing.ts` | Fixtures and helpers shared by the tests (`openAlsace`, `answer`, `text`) |
| `styles.css` | The template's tokens for both themes, Barlow fonts (bundled from `@fontsource`), shared classes (`.panel`, `.pill`, `.heading`, `.lede`, `.label`, buttons) |
| `public/i18n/` | `en.json`, `fr.json` |
| `public/` | `robots.txt`, and `llms.txt` describing the public API for AI agents |

A component used by several features lives in `shared/` (`RankPill`, `RiotId`); one used by several pages of a
single feature lives in that feature (`StandingsTable` in `results/`).

Not on the leaderboard yet: Export CSV and Export poster (phase 11).

## Phases

```mermaid
flowchart LR
    p0[0 Setup ✓] --> p1[1 Schema, import, public API ✓] --> p2[2 Sign-in and admin API ✓]
    p2 --> p3[3 Angular shell and public pages ✓] --> p4[4 Angular admin ✓] --> p5[5 Deploy pipelines ✓] --> p6[6 Cutover ✓]
    p6 --> p7[7 Open the platform<br/>release 2 ✓]
    p7 --> p8[8 Scoring rules editor ✓] --> p9[9 Players and claims ✓] --> p9b[9b Deploys players<br/>don't notice ✓]
    p9b --> p10[10 Seasons, matches<br/>and waiting lists ✓] --> p10b[10b Help ✓]
    p10b --> p11[11 Exports and poster] --> p12[12 Moderation] --> p13[13 Merge tool and scan]
```

✓ done · ▶ next. Every merge into `main` that passes CI deploys production, and the main
ruleset lets a pull request merge only once Build and test (quality gate included) has passed.
Until 2026-11-22 that branch was `migration`, now retired. The full plan, with each phase's exit criterion, is the migration plan page
kept with the project designs.

Phases 7, 8, 9, 9b, 10 and 10b are built. Phase 10 has creating one's own profile, the
schedule and match rosters with players' answers, automatic moves up the waiting list, notices
with reminders, and deleting an empty organisation; 10b the Help page. Not built yet:
exports (11); moderation (12); merging duplicate players (13).
