# AGENTS.md: crawlclick-android

This is the CrawlClick Android SDK. Read `README.md` for usage. This file holds the rules for an
agent that integrates the SDK into an app or changes it.

## Rules that are not negotiable

1. **No CrawlClick key in an app.** `ccp_` partner keys, receipt signing keys and `cck_`
   conversion keys live on the app's backend only. Never put one in `BuildConfig`, resources,
   `local.properties`, a header or a test fixture. The SDK refuses a backend URL on a
   `crawlclick.com` host and any configured value containing `ccp_` or `cck_`. Do not weaken
   `Guards`.
2. **The app talks only to its own backend**, using the three routes in the README's
   "app-backend contract". The backend uses `@crawlclick/sdk` or the Python `crawlclick` package.
3. **Disclosure is a condition of payment.** Show `disclosure.passage` verbatim, below the answer,
   as its own block. Never truncate it (no `maxLines`, no ellipsis), and never send it through a
   language model, translate it or reword it. The alternative is the claim with
   "Sponsored · advertiser" visibly attached (`DisclosureStyle.LabelAndAdvertiser`).
4. **Confirm only what was shown.** Use `SponsoredPassage`, or `ExposureTracker` with
   `Placements.confirm`. Never confirm at fetch time.
5. **Money is `Long` micro-dollars** (`priceMicros`). Never `Double`.
6. **`decide` must never block or crash the answer.** It returns null on every failure and never
   retries. Keep it that way.

## Source of truth

Fields, statuses and limits come from CrawlClick's decision API contract and docs:
https://docs.crawlclick.com/partners/decide/, `/partners/disclosure/`, `/partners/receipts/` and
`/advertisers/conversions/`. If a change needs a field the docs do not describe, it does not
belong here.

## Working here

- `./gradlew test lint assembleRelease` must pass. Tests are JVM-only and hermetic: use
  `FakeTransport` and `FakeClock` from `crawlclick/src/test`, and never the network.
- Tests live in `crawlclick/src/test/kotlin`. The public API is `explicitApi()`, so every public
  declaration needs a visibility modifier and a KDoc that says why.
- Keep `crawlclick` free of Compose and of HTTP libraries. Compose belongs in
  `crawlclick-compose`, which pins the oldest Compose BOM that has what it uses, so apps are not
  forced onto a newer compileSdk.
- Record user-visible changes in `CHANGELOG.md`.
