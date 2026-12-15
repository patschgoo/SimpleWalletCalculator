# 10 Unresolved questions — round 4

Each question lists the recommended answer, the decision-page item, and the findings it affects. The owner answers through the page's "Copy my picks".

## Owner questions

| # | Question | Options | Recommended | Item | Findings |
|---|---|---|---|---|---|
| Q1 | When you stop sharing an account, what happens on the partner's phone? | The copy disappears / a frozen copy stays | Copy disappears | 1 | SEC-001 |
| Q2 | Pairing again: reconnect the old shared account, or let Remove ask what to keep? | Reconnect / Remove asks | Reconnect | 2 | DATA-003 |
| Q3 | Restoring a backup while paired | Pause sharing and compare / allow only full backups | Pause and compare | 3 | DATA-001, DATA-002 |
| Q4 | Should the partner's salary in a joint account fill your payday goals? | Never / ask each time | Never | 6 | LOGIC-103 |
| Q5 | Should the partner see money you set aside in a joint account? | Send the totals / entries only with a hint | Send the totals | 7 | PROD-203 |
| Q6 | Can cash accounts be shared? | Yes, and the app asks for bills / no | Yes, and it asks | 8 | DATA-009 |
| Q7 | Month start on payday: does everything follow it, or do the calendar and export stay calendar months? | Everything / money only | Everything | 12 | LOGIC-106 |
| Q8 | What does "spent this week" include? | Everyday only / everything paid | Everyday only (matches Budget) | 14 | LOGIC-121 |
| Q9 | Does a refund lower the month it arrives in, or the purchase's month? | Arrival month / purchase month | Arrival month | 15 | LOGIC-113 |
| Q10 | A shared recurring bill (Spotify Family): count your part or the full price? | Your part / full price | Your part | 16 | LOGIC-112 |
| Q11 | Backups with receipt photos: restore any size, photos in their own file, or warn? | A / B / C | Restore any size | 19 | SEC-002 |
| Q12 | Number style for other currencies (your profile says German style always) | German style everywhere / each currency's own | German everywhere | 28 | LOGIC-122 |
| Q13 | Is the Play Store a goal? | GitHub only / add a Play build | GitHub only | 29 | PROD-209 |
| Q14 | One phone test round before the next feature? | Now / every 5 PRs | Now | 30 | PROD-214 |
| Q15 | Where should the bank features live in Settings? | Under Accounts / new top row / keep | Under Accounts | 23 | PROD-210 |
| Q16 | Quick log widget: favourites first, or categories (your pick)? | Favourites first / keep categories and fix the names | Favourites first | 27 | PROD-211 |
| Q17 | Setup: say recurring counts, or start new installs with it off? | Say it counts / off for new installs (reverses D-07 for them) | Say it counts | 13 | PROD-201 |

## Open technical questions (no owner answer needed)

- **Real receipt photo sizes on the owner's phone.** These set how soon SEC-002 bites. Check `filesDir/receipts` on a CI build.
- **Real comdirect and Volksbank CSV headers** (LOGIC-117). Needs sample files.
- **Nearby on Android 12–15** with the declared permissions. Needs two phones.
- **Does the owner use the same cloud folder for auto backups and the partner file?** (SEC-003)
- **Does the owner's launcher use a narrower font than Inter?** Widget fit results are upper bounds (UX-017).
- **Profile item still `UNCONFIRMED`:** the monthly goal button wording beyond "Keep / Behalten". No finding depends on it.
- **Profile §11 "old Settings › X texts in Help":** A04 found one stale path, now part of PROD-208.
