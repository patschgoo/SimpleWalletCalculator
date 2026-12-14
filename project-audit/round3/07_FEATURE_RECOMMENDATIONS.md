# 07 Feature recommendations

Baseline `9f591de`. These are ordered by value for this owner: one person replacing a German Notes money list who wants "simple, smart, beautiful, few settings". Every visible feature is **awaiting pick** on the decision page, or needs a new item first.

## Add

| # | Feature | Finding | Value | Effort | Decision |
|---|---|---|---|---|---|
| 1 | **Automatic weekly backup to a folder you pick** (it can be a Drive- or Nextcloud-synced folder), and Help says whether Android backup is on | PROD-104 | Protects all history against phone loss. Today nothing leaves the phone by itself | M | Awaiting pick, decision page item 6 |
| 2 | **"Check my data"**: finds and repairs broken money states (free below 0, goals above the balance, cash count mismatch, leftovers of deleted bills) | SYN-03 | Builds trust in the numbers. Answers what no audit could check without the real file | M | Awaiting pick, decision page item 21 |
| 3 | **Month-end forecast**: "End of December ≈ X" on Coming up | PROD-102 | The one answer the Notes list gave that the app does not | S–M | Awaiting pick, decision page item 4 |
| 4 | **Payback closes the debt**: + › Received from Lena offers to close "Lena owes you" | PROD-103 | Removes a double count in a daily path | S–M | Awaiting pick, decision page item 5 |
| 5 | **Trip goal as travel budget** | RED-03 | Money saved for a trip is used on the trip | M | Awaiting pick, decision page item 12 |
| 6 | **Wrap-up can feed a goal or the savings account**, also in Keep mode | PROD-108 | Month end is the natural moment to save | S | Needs an item (not on the page yet; P3) |
| 7 | **Typed cash count** | PROD-110 | 23 coins = 1 field instead of 23 taps | S | Awaiting pick, decision page item 19 |
| 8 | **Restore after "Delete all data" from the setup screen** | INV3-04 | The undo path of the most destructive action becomes visible | S | Part of the backup clean-up (RC-12) |
| 9 | Setup step for pay, rent and subscriptions | PROD-107 | Correct numbers from day one, but only for new users. The owner has finished setup | M | Awaiting pick, decision page item 10. Low value now |

## Remove or simplify

| What | Finding | Why |
|---|---|---|
| Only if the owner wants it: 5 list-style switches and 7 per-screen view defaults | PROD-105 | About 62 choices. The owner picked each of these options earlier, so this is a preference (SUBJECTIVE), not a fix. Decision page item 9 is an offer; "Today" is a fine answer |
| Dead settings fields, `Entry.Goal` mode, stale icon keys, 176 unused German entries | CODE-07 | Less code to keep in sync |
| Two unused lifecycle-compose dependencies | CODE-13 | Smaller build |

## Not recommended now

- **Learned words remember the account** (PROD-109). The owner declined this on 8 Dec. Rejected in the update pass.

- **Bank sync / open banking.** Large privacy and maintenance cost for one user. The Correct-balance flow ("what was the difference?") already covers matching bank figures.
- **Cloud account or multi-device sync.** The folder backup (feature 1) gives most of the safety at a small part of the cost.
- **More chart types.** Fix the existing chart first (RED-04, decision page item 13).
