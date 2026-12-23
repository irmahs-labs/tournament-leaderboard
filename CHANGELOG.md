# Changelog

## [1.4.2](https://github.com/irmahs-labs/tournament-leaderboard/compare/v1.4.1...v1.4.2) (2026-12-23)


### Fixes

* five small gaps found by the review ([#141](https://github.com/irmahs-labs/tournament-leaderboard/issues/141)) ([85550b9](https://github.com/irmahs-labs/tournament-leaderboard/commit/85550b99292ef3809d54528c9e96f8a30984e2a5))
* keep a member's profile when an old claim is accepted ([#140](https://github.com/irmahs-labs/tournament-leaderboard/issues/140)) ([51660d4](https://github.com/irmahs-labs/tournament-leaderboard/commit/51660d4d47173fa768c5c73b3d11ff7295a27883))
* keep a removed admin from coming back ([#139](https://github.com/irmahs-labs/tournament-leaderboard/issues/139)) ([b196f54](https://github.com/irmahs-labs/tournament-leaderboard/commit/b196f541e1859da932395163f02e3b83db383c84))

## [1.4.1](https://github.com/irmahs-labs/tournament-leaderboard/compare/v1.4.0...v1.4.1) (2026-12-23)


### Fixes

* answer 400, not 500, to values no form sends ([#124](https://github.com/irmahs-labs/tournament-leaderboard/issues/124)) ([7565416](https://github.com/irmahs-labs/tournament-leaderboard/commit/75654166ddb3955c464943903b541c616e85a6d1))
* clear what a deleted account and old invites leave behind ([#128](https://github.com/irmahs-labs/tournament-leaderboard/issues/128)) ([ef589bb](https://github.com/irmahs-labs/tournament-leaderboard/commit/ef589bb4567345148e36ddaa5ea68c18977b6c39))
* forget an unfinished sign-in after 15 minutes and cap the online count per address ([#127](https://github.com/irmahs-labs/tournament-leaderboard/issues/127)) ([8dc32eb](https://github.com/irmahs-labs/tournament-leaderboard/commit/8dc32eb965f6d9d1d4db1a1e679f5013fb06e787))
* keep only pages on this site in a bug report ([#129](https://github.com/irmahs-labs/tournament-leaderboard/issues/129)) ([498dc5c](https://github.com/irmahs-labs/tournament-leaderboard/commit/498dc5ced00b90d2d3dfa5158cdb040a2c43a4f9))
* let pages run and load only the site's own files ([#125](https://github.com/irmahs-labs/tournament-leaderboard/issues/125)) ([999028f](https://github.com/irmahs-labs/tournament-leaderboard/commit/999028faa02e2da3cc5b987db0fb1298dd5578db))
* update Tomcat, Angular and Vite, and keep updates coming ([#126](https://github.com/irmahs-labs/tournament-leaderboard/issues/126)) ([5df68aa](https://github.com/irmahs-labs/tournament-leaderboard/commit/5df68aa7aa56af37732f07ec60917aba15be35d0))

## [1.4.0](https://github.com/irmahs-labs/tournament-leaderboard/compare/v1.3.0...v1.4.0) (2026-12-22)


### Features

* describe the API in OpenAPI, at /api/openapi ([#111](https://github.com/irmahs-labs/tournament-leaderboard/issues/111)) ([92ff8e0](https://github.com/irmahs-labs/tournament-leaderboard/commit/92ff8e02c39324b6c28a5d2e024fafd7cc71f339))
* let a platform admin choose the organisation on the home page ([#117](https://github.com/irmahs-labs/tournament-leaderboard/issues/117)) ([6c43c53](https://github.com/irmahs-labs/tournament-leaderboard/commit/6c43c531c6c0e69922213dfccb6c666c6cd5d8e1))


### Fixes

* ask a player before linking the profile an admin set their email on ([#114](https://github.com/irmahs-labs/tournament-leaderboard/issues/114)) ([7d699bb](https://github.com/irmahs-labs/tournament-leaderboard/commit/7d699bbf480504d893144ea43dbb55e0be9a4982))
* keep a removed admin out ([#113](https://github.com/irmahs-labs/tournament-leaderboard/issues/113)) ([e38ee05](https://github.com/irmahs-labs/tournament-leaderboard/commit/e38ee05f5d33631cee2ba648ec0e5d96c937a3a5))
* limit and scope a request by its decoded address ([#115](https://github.com/irmahs-labs/tournament-leaderboard/issues/115)) ([1bd643e](https://github.com/irmahs-labs/tournament-leaderboard/commit/1bd643ef885a60f5a1bd032f24bcb18688fc54b2))
* refuse a request over 1 MB before reading it into memory ([#116](https://github.com/irmahs-labs/tournament-leaderboard/issues/116)) ([7d003cf](https://github.com/irmahs-labs/tournament-leaderboard/commit/7d003cf1e28474ed0e446fa8563d5a4ed6ebbac6))
* take 20 players a game at most ([#118](https://github.com/irmahs-labs/tournament-leaderboard/issues/118)) ([568d94c](https://github.com/irmahs-labs/tournament-leaderboard/commit/568d94c36ddab47c280d36b2a6ad94de32963c53))

## [1.3.0](https://github.com/irmahs-labs/tournament-leaderboard/compare/v1.2.0...v1.3.0) (2026-12-04)


### Features

* sort the standings by any number column ([#107](https://github.com/irmahs-labs/tournament-leaderboard/issues/107)) ([e8da1f4](https://github.com/irmahs-labs/tournament-leaderboard/commit/e8da1f46e6c49d085d9ac6353404ad1ab9a8b8ed))


### Fixes

* ignore a session cookie that isn't ours instead of failing every page ([#110](https://github.com/irmahs-labs/tournament-leaderboard/issues/110)) ([b0088cc](https://github.com/irmahs-labs/tournament-leaderboard/commit/b0088ccd66a7c8f574e6cd3b5144b899f0e29ec4))
* say a game is saved after saving it a second time ([#109](https://github.com/irmahs-labs/tournament-leaderboard/issues/109)) ([1064a71](https://github.com/irmahs-labs/tournament-leaderboard/commit/1064a7114770fe11f7d44c907bff9c0dceda28a1))

## [1.2.0](https://github.com/irmahs-labs/tournament-leaderboard/compare/v1.1.0...v1.2.0) (2026-12-02)


### Features

* report a bug from the footer, read by the platform admin ([#104](https://github.com/irmahs-labs/tournament-leaderboard/issues/104)) ([0afe907](https://github.com/irmahs-labs/tournament-leaderboard/commit/0afe9072cf6c2c03f1d7e51085d80e992503bff2))

## [1.1.0](https://github.com/irmahs-labs/tournament-leaderboard/compare/v1.0.1...v1.1.0) (2026-12-02)


### Features

* show the version running in the footer ([#102](https://github.com/irmahs-labs/tournament-leaderboard/issues/102)) ([c329e0f](https://github.com/irmahs-labs/tournament-leaderboard/commit/c329e0fa1221f37bde6731ca105dd2a8f49bb66b))


### Fixes

* rate-limit by the visitor's address, align the privacy policy with the code, and remove the old app ([c5c7dc8](https://github.com/irmahs-labs/tournament-leaderboard/commit/c5c7dc834b7af88b3a8477308be8021272954249))

## [1.0.1](https://github.com/irmahs-labs/tournament-leaderboard/compare/v1.0.0...v1.0.1) (2026-12-02)


### Fixes

* no button cut off at any width: tables wrap, then stack as cards on phones ([#93](https://github.com/irmahs-labs/tournament-leaderboard/issues/93)) ([27b0801](https://github.com/irmahs-labs/tournament-leaderboard/commit/27b08010bf511e68d0fbf5c491b5f9a3afe28e6f))


### Performance

* cache the hashed build files, load pages on demand, and count played matches in one query ([#96](https://github.com/irmahs-labs/tournament-leaderboard/issues/96)) ([2d1ae7f](https://github.com/irmahs-labs/tournament-leaderboard/commit/2d1ae7ffd3ca4abeda3149df2be511dd8e4b4386))
* load an organisation's seasons alongside the organisation ([#97](https://github.com/irmahs-labs/tournament-leaderboard/issues/97)) ([7840ec9](https://github.com/irmahs-labs/tournament-leaderboard/commit/7840ec910585c61d89cccda116e4b29facb41c1a))

## 1.0.0 (2026-11-23)


### Features

* one header row on every page, the organisation as a breadcrumb, and a menu on phones ([028fa2c](https://github.com/irmahs-labs/tournament-leaderboard/commit/028fa2c17bdf3c7a7a5bdfb214adf18aa62cc1b1))
* one header row on every page, the organisation as a breadcrumb, and a menu on phones ([f8bc4ce](https://github.com/irmahs-labs/tournament-leaderboard/commit/f8bc4ce33808d258ce1243369e0ee60716065a02))


### Fixes

* one size for every small button, defined once in the global styles ([4d440a2](https://github.com/irmahs-labs/tournament-leaderboard/commit/4d440a27b18a7817cc6b433b2d18087500007fd9))
* one size for every small button, defined once in the global styles ([000f2d7](https://github.com/irmahs-labs/tournament-leaderboard/commit/000f2d78ab1d3d454b8e4a92c179cf2d01f07678))
* split the header's menu styles into their own stylesheet, under the component style budget ([f5c8cf8](https://github.com/irmahs-labs/tournament-leaderboard/commit/f5c8cf8a029871e14b4c37925840e4b0de1a1320))
