# Changelog

## [Unreleased]

## 0.1.0 (unreleased)

First version.

- `Placements`: `decide` (400 ms budget, null on any failure, never retries) and `confirm`
  (idempotent per decision, skipped after `expires_at`, one transport retry) against the app's own
  backend.
- `Fill` and `Disclosure`, mirroring the decision API's `200` body. A fill that cannot be shown with
  its disclosure intact parses as no fill.
- `ClickCapture` with `SharedPreferencesClickStore` and `InMemoryClickStore`, for `cc_click` from
  CrawlClick Earn App Links. `BackendConversions` hands a click to the backend.
- `ExposureTracker`: a placement counts as shown after it has been at least 50% visible for 1 s.
- `Guards`: refuses CrawlClick hosts and `ccp_`/`cck_` values in app configuration.
- `crawlclick-compose`: `SponsoredPassage`, with the passage and label-and-advertiser styles.
- `sample/` app.
