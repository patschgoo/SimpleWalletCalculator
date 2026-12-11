<p align="center">
  <img src="docs/store/feature-graphic.png" alt="SimpleWallet: know what's left to spend" width="820">
</p>

<h1 align="center">SimpleWallet</h1>

<p align="center">
  <b>Know what's left to spend.</b><br>
  A simple, private money tracker for Android: budgets, accounts, goals and bills in one app.
</p>

<p align="center">
  <a href="../../releases/tag/latest"><b>Download the newest APK</b></a>
  &nbsp;·&nbsp; Android 8.0 and newer
  &nbsp;·&nbsp; English and Deutsch
  &nbsp;·&nbsp; Light and dark
</p>

---

SimpleWallet replaces the notes app, the spreadsheet and the mental arithmetic. You log what you spend in a few taps, and the app answers the one question that matters during the month: **how much can I still spend?** Around that number it keeps everything else honest: what each account holds, what is set aside, which bills are still coming, and how far your savings goals are.

There is no sign-up, no bank login and no ads. Your wallet is a file on your phone.

## See it in action

<p align="center">
  <a href="docs/store/simplewallet-preview.mp4"><img src="docs/store/preview.gif" alt="A one-minute tour of SimpleWallet" width="820"></a><br>
  <sub>A one-minute tour. <a href="docs/store/simplewallet-preview.mp4">Open the full-quality video.</a></sub>
</p>

## Screens

| | | | |
|:-:|:-:|:-:|:-:|
| <img src="docs/store/01-home.png" width="200"> | <img src="docs/store/02-add.png" width="200"> | <img src="docs/store/03-budget.png" width="200"> | <img src="docs/store/04-chart.png" width="200"> |
| **Home** | **Add** | **Budget** | **Charts** |
| <img src="docs/store/05-money.png" width="200"> | <img src="docs/store/06-goals.png" width="200"> | <img src="docs/store/07-recurring.png" width="200"> | <img src="docs/store/08-trip.png" width="200"> |
| **Accounts** | **Goals** | **Recurring** | **Travel mode** |

<sub>The pictures and the video are rendered from the app's code with example data.</sub>

## What it does

### One number for the month

Home opens on what is left of your monthly budget, with a bar that drains as you spend and a marker for where you should be today. Under it: a fair amount per day for the rest of the month, the days left, and what stays free after the bills that are still due. Your accounts, the latest entries and everything coming up sit right below.

You choose how the budget works:

- **Spend up to** an amount each month, or
- **Keep at least** an amount of all your money, and spend what is above it.

### Logging takes seconds

Tap **+**, type the amount and what it was for. SimpleWallet guesses the category from the name (Lidl is groceries, Shell is fuel) using a built-in word list in English and German, and it learns from your corrections. The same sheet handles money you received, moves between accounts and money you lent to someone.

Date something in the future, or give it no date yet, and it waits under **Coming up** without touching your balance until you mark it paid.

### Budgets by category

Give any category its own limit. Each bar shows what is left, a dot warns you when you are close, and going over is unmistakable. Recurring payments are listed separately so a rent payment never looks like overspending. Past months stay readable, and you can ask for a warning at 80 % and 100 % of a limit.

### Charts and a calendar

The chart view shows where the month's money went as a donut, then compares every category with the month before, so you see at once what went up and what went down. The calendar view lays past and coming money out by day.

### All your money in one place

Add as many accounts as you have: everyday accounts, savings accounts, cash, a stock depot and credit cards. SimpleWallet adds them up to one net worth.

- **Savings inside an account.** Set part of an account aside and only the rest counts as free.
- **Locked accounts.** Savings and stocks stay out of what you can spend.
- **Cash by the bill.** Count your cash by notes and coins if you like.
- **Stocks.** Depot cash and each position are shown separately, with prices you can refresh.
- **Credit cards.** Card debt comes off the paying account at once, so you never count that money twice.

### Goals

Save for something you want to buy, for a fixed amount every month, or grow a savings account to a target. Set money aside by hand or let a goal fill itself on payday. When you buy the thing, the spending comes out of the goal instead of your monthly budget.

### Recurring payments and income

Subscriptions, rent, insurance and your salary are booked on their day by themselves. You see the total per month and per year, the days until each next payment, and you can share a payment with others so only your part counts.

### Coming up and money owed

One list for everything ahead: recurring payments, planned purchases, money you expect and money people owe you. When Anna pays you back, type her name and SimpleWallet offers to count it as paid back.

### Travel mode and other currencies

Start a trip and pick which set-aside money it may use. You get a trip budget in the local currency, entries typed in that currency, and the amount in your own currency next to it. Your monthly budget stays as it is and comes back when the trip ends. Outside of trips you can pay in other currencies, keep cash in another currency and use the built-in currency calculator. Exchange rates are loaded online or typed in by hand.

### Make it yours

- Light, dark, or follow your phone
- Four accent colours, or mix your own
- Display styles for Coming up (tiles, compact, dates), the money summary and the recurring total
- Your own categories with pictures, colours and limits
- Round amounts, hide amounts with one tap, hide single accounts or entries
- English or Deutsch, switchable at any time

### Small helpers

- A home screen widget with what is left to spend and a **+** button
- A Quick Settings tile and app shortcuts for logging spending, cash or received money
- Payment reminders a few days before something is due
- An app lock with a 4-digit PIN, fingerprint or face
- "Check my data", which points out entries that look wrong

## Your data stays yours

- Everything is stored in one wallet file on your phone. There is no account and no server.
- Backups are files you control: export one any time, or let the app write one every week into a folder you pick (a synced cloud folder takes it off the phone).
- The app goes online for three things only: exchange rates, stock prices, and checking this GitHub page for a new version.
- The PIN is never part of a backup.

## Install

1. Download the newest APK from the [latest release](../../releases/tag/latest).
2. Open it on your phone and allow the installation when Android asks.
3. The first start asks which accounts you have and what is in them. That is all the setup there is.

To update later, open Settings › Backup & about and tap **Check for updates**. It checks only when you tap, downloads the new version and Android asks you to install it. Your data stays.

## Build

- `core/`: pure Kotlin money logic with unit tests (`gradle :core:test`).
- `app/`: Jetpack Compose UI. GitHub Actions builds the APK on every push; only `main` publishes the release.
- Every text shown in the app goes through `tr()` / `trAs()` and needs a German entry in `app/.../ui/Tr.kt`. `GermanTextTest` fails when one is missing.
- `docs/store/`: the screenshots, feature graphic and preview video shown above.

---

<p align="center">Made by patschgo.</p>
