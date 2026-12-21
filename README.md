# CrawlClick for Android

[![CI](https://github.com/crawlclick/crawlclick-android/actions/workflows/ci.yml/badge.svg)](https://github.com/crawlclick/crawlclick-android/actions/workflows/ci.yml)
[![License](https://img.shields.io/github/license/crawlclick/crawlclick-android)](LICENSE)

Show CrawlClick sponsored placements in an Android chat app, and keep CrawlClick Earn clicks for
conversion reporting, from Kotlin and Jetpack Compose.

| Module | Coordinates (pending) | What it has |
|---|---|---|
| `crawlclick` | `com.crawlclick:crawlclick` | `Placements`, `Fill`, `ClickCapture`, `BackendConversions`, `ExposureTracker`, `Guards`. Kotlin + coroutines; no other dependency. |
| `crawlclick-compose` | `com.crawlclick:crawlclick-compose` | `SponsoredPassage`, a composable that shows a placement with its disclosure and confirms it once it has been seen. |

minSdk 24, compileSdk 36. Apache-2.0.

> **Status.** The partner decision API and the conversion postback are built and tested but not yet
> open to outside callers ("Coming" on the [status page](https://docs.crawlclick.com/start/status/)).
> CrawlClick issues partner keys and the decision service URL when they open. This SDK runs against
> them unchanged.

## Your app never holds a CrawlClick key

Every CrawlClick credential is a server secret. That includes the `ccp_…` partner key, your
Ed25519 receipt signing key and the `cck_…` conversion key. Anything in an APK can be extracted,
so none of them may be in an app.

This SDK therefore never calls CrawlClick. It talks only to **your own backend**, which holds the
keys and uses [`@crawlclick/sdk`](https://github.com/crawlclick/crawlclick-js) or
[`crawlclick`](https://github.com/crawlclick/crawlclick-python) for Python. The SDK enforces what it
can:

- It refuses a backend URL on `crawlclick.com` or any subdomain.
- It refuses any configured URL or header value containing `ccp_` or `cck_`.
- It requires `https`. Plain `http` is allowed only for `localhost` and `10.0.2.2`, for local
  development.

### The app-backend contract

Your backend serves these routes. [`examples/partner-chat`](https://github.com/crawlclick/examples)
is a complete reference backend for them.

| Route | Body | Your backend… |
|---|---|---|
| `POST /crawlclick/decide` | `{"query", "topics", "url", "safe"}`, all optional | calls CrawlClick's `POST /v1/decide` with your partner key and returns its `200` body unchanged. |
| `POST /crawlclick/confirm` | `{"decision_id": "…"}` | signs `crawlclick-receipt-v1\n<decision_id>` with your receipt key, posts `/v1/decide/receipts` with the decision API's retry rules, and answers `{"outcome": "recorded" \| "duplicate" \| "budget_exhausted" \| "expired" \| "refused" \| "gave_up"}`. |
| `POST /crawlclick/conversion` (optional) | `{"click_id": "<32 hex>"}` | reports it to `POST /v1/conversions` with your conversion key. |

Add your app's own authentication with a custom `Transport`, or with the default transport's
`headers` callback.

## Install

The modules are not on Maven Central or JitPack yet. Until they are, build from source with a
composite build:

```bash
git clone https://github.com/crawlclick/crawlclick-android ../crawlclick-android
```

```kotlin
// settings.gradle.kts
includeBuild("../crawlclick-android")
```

```kotlin
// app/build.gradle.kts
dependencies {
    implementation("com.crawlclick:crawlclick-compose:0.1.0") // brings in com.crawlclick:crawlclick
}
```

Gradle substitutes the included build's modules for those coordinates. This README will give the
published coordinates once the modules are released.

## Show a placement in a chat answer

```kotlin
val placements = Placements("https://api.your.app")

// After your own answer is ready. decide() returns null on no fill, a timeout (400 ms by
// default), any error, or a request over the API's limits. It never throws and never retries.
val fill: Fill? = placements.decide(DecideRequest(query = userQuestion, topics = listOf("crm")))
```

```kotlin
@Composable
fun Answer(answer: String, fill: Fill?, placements: Placements) {
    Column {
        Text(answer)
        // Below the answer, as its own block, never between your own sentences.
        fill?.let { SponsoredPassage(it, placements) }
    }
}
```

`SponsoredPassage` shows `disclosure.passage` exactly as written, for example
`Sponsored: Acme CRM sets up in 5 minutes for two-person teams.`, with no line limit and no
ellipsis. Pass `style = DisclosureStyle.LabelAndAdvertiser` to show the claim under a visible
`Sponsored · acme.example` line instead. Both styles are allowed by the
[disclosure rules](https://docs.crawlclick.com/partners/disclosure/). Tapping it opens
`landing_url`.

**Disclosure is a condition of payment.** Never give the passage to a language model, and never
reword, translate, shorten or blend it into your answer. If you can't show it as written, don't
show the placement and don't confirm it.

### When is a placement confirmed?

Only confirmed serves are billed and paid, and you must confirm only what you showed.
`SponsoredPassage` calls `placements.confirm(fill)` once the passage has been **at least half
visible for one second without interruption**. That threshold is this SDK's own definition of
"shown", not a CrawlClick rule. It keeps a placement that was fetched but scrolled past, or never
rendered, from being confirmed. You can build your own rule with `ExposureTracker`.

`confirm` is idempotent per decision. A second call sends nothing. It also sends nothing once
`expires_at` has passed. It retries once on a transport failure and never otherwise, because your
backend owns the retries towards CrawlClick.

| `ConfirmResult` | Meaning |
|---|---|
| `Confirmed(outcome)` | Your backend answered with an outcome. |
| `AlreadyConfirmed` | Confirmed before, or a confirm is in flight. |
| `Expired` | `expires_at` has passed. |
| `BackendError(status)` | Your backend answered something other than `200` with an outcome. |
| `TransportFailed` | Your backend was unreachable after one retry. Calling again is safe while the decision is live. |

## Keep an Earn click for conversion reporting (advertiser apps)

When a person taps an offer in the CrawlClick Earn app, CrawlClick sends them to your campaign's
landing URL with `cc_click` added: 32 hexadecimal characters. If that URL opens your app through an
[App Link](https://developer.android.com/training/app-links), keep the click until the person
converts:

```kotlin
val clicks = ClickCapture(SharedPreferencesClickStore(context))

override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    clicks.capture(intent) // stores cc_click if the link has a valid one
}

override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    clicks.capture(intent)
}

// When the person converts, within your own attribution window:
clicks.pending(maxAgeMillis = 30L * 24 * 60 * 60 * 1000)?.let { click ->
    // Send click.clickId to your backend with the order, or use BackendConversions.
    val result = BackendConversions("https://api.your.app").send(click.clickId)
    if (result is ConversionSendResult.Sent) clicks.consume(Long.MAX_VALUE)
}
```

The app never reports a conversion to CrawlClick itself. Links without `cc_click` didn't come from
the Earn app and aren't reported. See
[Conversion postback](https://docs.crawlclick.com/advertisers/conversions/) for what your backend
sends and how CrawlClick answers.

## Sample app

`sample/` shows a placement under an answer and captures App Link clicks. It expects the
[`examples/partner-chat`](https://github.com/crawlclick/examples) backend on the host machine at
port 8787, which the emulator reaches as `10.0.2.2`:

```bash
./gradlew :sample:installDebug
```

## Develop

```bash
./gradlew test             # JVM unit tests: fake transport, fake clock, no network
./gradlew apiCheck         # fail if public API changed without updating .api dumps (run ./gradlew apiDump to update)
./gradlew lint assembleRelease
```

JDK 17 or later. Tests never touch the network or need a device.

## Links

[Developer docs](https://docs.crawlclick.com) ·
[Decision API](https://docs.crawlclick.com/partners/decide/) ·
[Disclosure](https://docs.crawlclick.com/partners/disclosure/) ·
[Receipts](https://docs.crawlclick.com/partners/receipts/) ·
[`llms.txt`](https://docs.crawlclick.com/llms.txt) ·
[Security](https://github.com/crawlclick/.github/blob/main/SECURITY.md)

CrawlClick bills and pays for confirmed serves. It never promises a click, a conversion, a
citation or a ranking. Prices and partner terms are at
[www.crawlclick.com/pricing](https://www.crawlclick.com/pricing/).

## Releasing

1. Record changes under `## [Unreleased]` in [CHANGELOG.md](CHANGELOG.md).
2. To release, rename that section to `## [X.Y.Z] - YYYY-MM-DD` (the current `## 0.1.0 (unreleased)` heading must become `## [0.1.0] - YYYY-MM-DD` for the first release) and merge it.
3. Tag and push: `git tag vX.Y.Z && git push origin vX.Y.Z`.

The release workflow publishes a GitHub Release with that changelog section as its notes, and fails if the section is missing.
