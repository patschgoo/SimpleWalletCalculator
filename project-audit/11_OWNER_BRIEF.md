# SimpleWallet: how it's doing (audit round 4, 14 Dec 2026)

## In short

The money maths underneath is solid. We simulated three years of daily use on two phones, and every total stayed right. No goal money was counted twice, and old files from earlier versions still open without losing anything. The app has almost doubled since the last audit, though, and most of that new part has never been tried on a phone (nothing since 11 Dec). The problems we found are where new features meet old ones. The most serious is partner sharing, which can damage data on the other person's phone. I'd fix that before your partner pairs a phone.

## Really broken: you can run into these today

**Partner sharing (fix first):**
- **Stopping sharing for one account.** At the next sync, all its entries move into a second copy of the account.
- **Removing the partner and pairing again**, for example after a pairing that failed. The joint account appears twice and your total counts it twice.
- **Restoring a "This month" backup while paired.** Your partner's phone deletes the shared history, including entries your partner made.
- **"Edit many" can delete your partner's entries.** The delete also removes them on your partner's phone.
- **Your partner's salary into the joint account fills your own goals.**

**Everyday money:**
- **Bank import and bank-app payments.** Money in that the app can't sort counts as salary. It then fills your payday goals once per line. This came back from an earlier audit.
- **Cash bills.** Deleting an old cash entry, sending the savings part to the bank, or your partner's cash entries change the balance but not the counted bills. Nothing tells you.
- **Month starts on payday.** Budget is right, but the wrap-up, goals, month review, export, "This month" backups and the 80 % warning still use the calendar month. The warning comes again after every save near month end. You knew about part of this; it is wider than we thought.
- **New installs start in the red.** Setup says recurring payments aren't counted, but they are now (your 14 Dec choice). Someone with rent opens the app on "Over budget". Your partner's new phone would be the first to hit this.
- **Smaller wrong numbers:**
  - Ending a trip takes other purchases out of the trip goal.
  - The year review calls an ETF purchase a loss.
  - Deleting a buy and then its sale leaves 10 shares that don't exist.
  - Paying back borrowed money counts as spending.
  - The week view and the week widget show different numbers.
- **German text breaks your rules in a few places.** Cut-off words on the partner picture check, "…" in Settings summaries, "Einstellungen" instead of "Optionen", buttons of different sizes.

## Preventive: not broken yet, but worth doing

- **Backups with many receipt photos.** After roughly 40–100 photos, a backup becomes too big to restore on a new phone. That is exactly when you'd need it.
- **Help knows nothing about the 14 Dec features**, and "select several" is hidden behind a long press.
- **Other apps can trigger a few actions.** For example "Mark paid", even while the app is locked.

## What I would do next

1. Fix partner sharing so neither phone can duplicate or delete the other's data. Keep partner sharing off until then.
2. Make "money in without a category" count as other money, not salary, and fill goals only from your own pay.
3. Let the cash card say when the bills don't match, instead of drifting quietly.
4. Make the payday month start apply everywhere, and fix the setup text.
5. Spend one evening testing a fresh build on your phone before the next feature. Each fix comes with an automatic test, so it stays fixed.

## Questions only you can answer

My recommendation comes first for each one. Every question also has its own picture on the decision page.

| Question | Why it matters | Options | I recommend |
|---|---|---|---|
| When you stop sharing an account, what happens on your partner's phone? | Today it creates a duplicate | Their copy disappears / a frozen copy stays | **Copy disappears** (cleanest) |
| Pairing again with the same partner | Today the joint account is doubled | Reconnect the old account / Remove asks what to keep | **Reconnect** |
| Restoring a backup while paired | Today it can delete your partner's history | Pause sharing and compare first / only full backups allowed | **Pause and compare** |
| Should your partner's salary fill your goals? | Today it does | Never / ask each time | **Never** |
| Should your partner see money you set aside in a joint account? | Today they see it as free and could spend it | Show the set-aside total / keep entries only | **Show the total** |
| Can a cash box be shared? | Today the bill counts drift | Yes, and the app asks for bills / no | **Yes, and it asks** |
| With a payday month start, should everything follow it? | Today only Budget does | Everything / money only, calendar views stay | **Everything** |
| What counts as "spent this week"? | Two screens disagree | Everyday spending / everything paid | **Everyday** (matches Budget) |
| Which month does a refund lower? | Category rows don't add up | The month it arrives / the purchase's month | **The month it arrives** |
| Shared bills like Spotify Family in your limit | Today the full price counts | Your part only / full price | **Your part** |
| Backups with receipt photos | Big backups can't be restored | Restore any size / photos in their own file / warning only | **Restore any size** |
| Number style for other currencies | Your notes say German style everywhere, the app shows $1,234.50 | German style everywhere / each currency's own style | **German style everywhere** |
| Is the Play Store a goal? | It would need a build without the updater, a privacy page and permission notes | GitHub only / add a Play build | **GitHub only**, unless you plan it |
| One phone test before the next feature? | Nothing since 11 Dec was tried on a phone | Now / every 5 updates | **Now** (one evening) |
| Where should the bank features live in Settings? | They sit under Backup today | Under Accounts / own row / keep | **Under Accounts** |
| Quick log widget: favourites or categories? | Favourites with a fixed price would log in one tap | Favourites first / keep categories | **Favourites first** |
| Setup text: explain that recurring counts, or switch it off for new users? | Switching it off would reverse your 14 Dec choice for new installs | Explain it / off for new users | **Explain it** |

## What I could not check

- **The app itself never ran here.** The tools to build Android apps are blocked in this environment. I checked the money logic by running it directly, with about 400 tests and a three-year simulation, and read the screen code. Text widths were measured with the app's own font in a browser.
- **Partner sharing was never run on two real phones.** Its logic was tested; the Bluetooth and Wi-Fi parts were only read.
- **Widgets on your launcher, and real photo sizes, were estimated.**

## Decision page

There are 30 items, each with "Today" and the options side by side, in dark mode with an EN/DE switch. Each item says "Really broken today", "Preventive" or "Your choice". Page: https://claude.ai/artifact/LAcNH4NzVGaqgT43CPmphn

---

<sub>References: partner items SEC-001, DATA-003, DATA-001, DATA-002, LOGIC-101, LOGIC-103, PROD-203, DATA-009 · money in LOGIC-102 · cash DATA-008, LOGIC-108 · month start LOGIC-106, ARC-001 · setup PROD-201 · wrong numbers RED-101, RED-102, LOGIC-109, PROD-205, LOGIC-121 · German UX-001, UX-003, UX-006, UX-009 · backups SEC-002 · Help PROD-208 · other apps SEC-005 · phone test PROD-214, SYN-102 · questions: see 10_UNRESOLVED_QUESTIONS.md Q1–Q17.</sub>
