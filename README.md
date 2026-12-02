<div align="center">

# 💸 Kharcha

**An offline, privacy-first expense tracker for Nepal that writes itself.**

Kharcha reads the transaction alerts your bank, wallet and SMS apps already send you, and turns
them into a clean ledger in NPR. It has no internet permission, no login and no cloud.

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Java](https://img.shields.io/badge/Java-8-ED8B00?logo=openjdk&logoColor=white)
![Dependencies](https://img.shields.io/badge/dependencies-0-blue)
![Internet](https://img.shields.io/badge/internet%20permission-none-success)
![Version](https://img.shields.io/badge/version-1.1.0-informational)

</div>

---

## ✨ Why Kharcha?

*Kharcha* (खर्च) means "expense" in Nepali. Tracking money by hand gets tedious, and most
finance apps want your bank login and send your data to someone's server. Kharcha does neither:

- 🔔 **Automatic capture.** It listens for transaction notifications from apps you choose,
  such as NIC Asia, Machhapuchchhre, Global IME, eSewa, Khalti and your SMS app.
- 🔒 **Fully offline.** The APK does not request the `INTERNET` permission, so it cannot send
  your data anywhere.
- 🧮 **Exact accounting.** Amounts are stored as integer paisa, so there are no floating-point
  rounding errors.
- 🧠 **Careful matching.** Duplicate alerts are merged by reference number. Transfers between
  your own accounts are linked instead of being counted as spending.
- 🪶 **Tiny and dependency-free.** The app is plain Java on the Android SDK with no third-party
  libraries. It builds to an APK of about 110 KB.

## 📱 Features

<table>
<tr><td valign="top" width="50%">

### Capture
- Per-app source selection and institution mapping
- Reads SMS, `MessagingStyle` and `InboxStyle` notifications
- English debit/credit/refund parsing and Nepali-digit normalization
- Rejects OTPs, failed or pending payments, and promotions
- Unknown financial alerts are kept for review, not dropped
- Survives app swipes, reboots and updates (foreground service, watchdog job, boot receiver)

</td><td valign="top" width="50%">

### Ledger
- Accounts with opening and derived (**estimated**) balances
- Expenses, income, refunds, borrowed money and fees
- Transfers shown as a single activity, with manual match and unlink
- Reference-based de-duplication that keeps the evidence and can be undone
- Merchant rules, custom categories and notes
- Verification inbox for anything uncertain

</td></tr>
<tr><td valign="top">

### Reports
- KPI tiles with month-over-month change
- Category donut and daily spending bars
- 6-month income/spending trend
- Weekday pattern, top merchants, income sources
- Monthly budget with lakh/crore formatting

</td><td valign="top">

### Data & design
- Full JSON backup/restore with validation and rollback
- Monthly CSV export
- Light and dark themes that follow the system
- Custom line-icon set of about 70 glyphs
- Optional daily review reminder

</td></tr>
</table>

## 📸 Screenshots

<p align="center">
  <img src="docs/screenshots/home.png"     width="19%" alt="Home" />
  <img src="docs/screenshots/activity.png" width="19%" alt="Activity" />
  <img src="docs/screenshots/reports.png"  width="19%" alt="Reports" />
  <img src="docs/screenshots/review.png"   width="19%" alt="Review" />
  <img src="docs/screenshots/settings.png" width="19%" alt="Settings" />
</p>
<p align="center"><sub>Home · Activity · Reports · Review · Settings</sub></p>

## 🚀 Getting started

### 1. Install

Build the APK yourself (see [Building](#-building)), copy `build/Kharcha.apk` to your phone and
open it. Android will ask you to allow installs from that source.

### 2. Set up

1. **Settings → Accounts → Add.** Add each bank or wallet you own, with the last digits of the
   account number. The opening balance must be from **before** the first transaction you record.
2. **Choose bank, wallet & SMS apps.** Select only the relevant apps. Map each one to its
   institution, and map your SMS app to **SMS / detect sender**.
3. **Notification access.** Enable Kharcha. If Android blocks access for a sideloaded app, use
   **App info → ⋮ → Allow restricted settings**.
4. **Keep capture running.** Allow unrestricted battery use. On MIUI/HyperOS (Xiaomi, Redmi,
   POCO), you also need to turn on **Autostart**; see the note below.
5. **Review** your first few captured alerts, and check the amount, account and direction
   against your bank.

> [!IMPORTANT]
> **Xiaomi / Redmi / POCO users:** MIUI silently refuses to restart the notification listener
> after Kharcha's process dies unless **Autostart** is on. Turn it on in **Security →
> Permissions → Autostart**. Kharcha links to that screen from Settings.

> [!NOTE]
> Kharcha never needs your bank login, PIN or OTP. It only sees **new** notifications; it
> cannot read your SMS inbox history.

## 📒 How the accounting works

| Situation | How Kharcha records it |
|---|---|
| Transfer between your accounts | Two linked movements shown as **one** activity. Balances change; income and spending don't. |
| Transfer fee | A separate expense |
| ATM withdrawal | A bank → cash transfer, followed by manual cash expenses |
| Refund | Reduces spending in the month it arrives |
| Borrowed money | Adds to the balance but is not counted as earned income |
| Unverified entries | Included in reports, which are marked as provisional |

<details>
<summary><b>Matching safeguards</b></summary>

- Exact reposts (same source, key and text) are ignored.
- Same account, amount, direction and non-empty reference within 7 days are treated as one
  transaction with two pieces of evidence.
- Equal and opposite movements between two of your accounts within 30 minutes become
  **transfer candidates**. Kharcha links them automatically only when they share a reference
  and there is exactly one unverified candidate.
- Two purchases of the same amount without matching references stay **separate**. Use
  **Mark as duplicate** if they really are the same; you can undo this under
  *Activity → Hidden duplicates*.
- Bank account suffixes must match an account you registered, or the transaction stays
  unassigned.

</details>

## 🔐 Privacy

- **No `INTERNET` permission**, no analytics, no ads, no trackers.
- Data stays in Android's private app storage, and Android's automatic backup is disabled.
- JSON backups contain transaction evidence and are **not encrypted**. Store them somewhere
  private.
- There is no separate app lock or database encryption yet; Kharcha relies on your device's
  screen lock.

## 🛠 Building

You need **JDK 17**, **Android SDK platform 35**, **build-tools 35.0.0**, `zip` and a POSIX
shell. The build doesn't use Gradle or download anything:

```sh
export ANDROID_SDK_ROOT=/path/to/Android/Sdk   # or ANDROID_HOME, defaults to ~/Android/Sdk
export JAVA_HOME=/path/to/jdk17

./tools/test.sh    # host regression tests
./tools/build.sh   # → build/Kharcha.apk
```

The first build generates a signing key at `build/signing/personal.jks`.

> [!WARNING]
> **Back up `build/signing/personal.jks`.** Android only installs an update over the existing
> app if it is signed with the same key. If you lose the key, you have to uninstall, which
> deletes your ledger. The key is git-ignored and must never be committed. Its default password
> (`android`) is only suitable for personal builds.

<details>
<summary><b>Building with Gradle / Android Studio</b></summary>

The repo is also a standard Gradle project and opens in Android Studio.

```sh
./gradlew assembleDebug     # installs separately as com.dharay.kharcha.debug
./gradlew assembleRelease   # signed with build/signing/personal.jks
```

Run `./tools/build.sh` once before `assembleRelease`, so the signing key exists. Both build
paths then produce APKs with the same identity. Set `sdk.dir` in an untracked
`local.properties` if needed.

</details>

## 🧪 Testing

| Command | What it covers |
|---|---|
| `./tools/test.sh` | Host tests (79 checks): parsing, false-positive filtering, paisa precision, account and transfer safeguards, report arithmetic |
| `./tools/build-device-tests.sh` | Builds an instrumentation APK (26 checks): real SQLite capture, dedup, transfer linking, evidence retention, backup rollback |

Run the device tests on a phone or emulator. They use an isolated database
(`kharcha-instrumentation.db`), so your ledger is untouched.

```sh
./tools/build.sh && ./tools/build-device-tests.sh
adb install -r build/Kharcha.apk
adb install -r build/Kharcha-tests.apk
adb shell am instrument -w com.dharay.kharcha.tests/com.dharay.kharcha.DbInstrumentation
```

## 🗂 Project structure

```
app/src/main/java/com/dharay/kharcha/
├── Engine.java              # Pure parser and matching predicates (host-testable)
├── Ledger.java              # Report and balance arithmetic (host-testable)
├── Db.java                  # SQLite ledger: evidence, capture, matching, backup/restore
├── CaptureService.java      # Notification listener: allow-listed intake
├── NotificationPayload.java # Extracts text from SMS, MessagingStyle and InboxStyle notifications
├── KeepAliveService.java    # Foreground service that keeps capture alive
├── Watchdog.java            # Periodic rebind job and boot receiver
├── ReviewReminder.java      # Optional daily review notification
├── MainActivity.java        # Home, activity, review, reports, settings
├── Charts.java              # Donut, bars and trend charts on Canvas
├── Kit.java                 # UI building blocks
├── Glyphs.java              # Custom line-icon set
├── Cats.java                # Built-in and custom categories
├── Fmt.java                 # Lakh/crore money and date formatting
└── T.java                   # Design tokens (light/dark palettes)
tests/
├── EngineTest.java          # Host regression suite
└── android/                 # On-device SQLite instrumentation
tools/                       # Gradle-free build and test scripts
```

## ⚠️ Known limitations

- Parsing has been checked against a limited set of real alerts. The listed institutions are
  sources Kharcha recognizes, **not** certified integrations. Unusual wording, truncated or
  grouped notifications, and missing references may need manual review.
- Only English text is parsed, apart from Nepali-digit normalization.
- Kharcha does not read the SMS inbox or connect to bank APIs. It has no statement import,
  multi-currency support or automatic reconciliation.
- Cash spending has to be entered manually.
- Alerts that never arrive cannot be inferred, so reconcile against bank statements now and then.

## 🤝 Contributing

Parser improvements are the most useful contribution. If Kharcha misreads an alert from your
bank, open an issue with a **redacted** copy of the notification text. Replace account
numbers, names and references with placeholders, and never include OTPs. Please also add a
regression case to `tests/EngineTest.java`.

Code style: `.clang-format` (Google style, 4-space indent, 100 columns).

<div align="center">
<sub>Made in Nepal 🇳🇵, for people who'd rather not type every expense.</sub>
</div>
