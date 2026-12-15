# 10 Unresolved questions

Questions only the owner can answer. Each one names the findings it affects and what changes with the answer. Short answers are enough (e.g. "Q1: keep Spend", "Q5: no").

## Product decisions

**Q1. Budget mode (PROD-101).** In "Spend up to" mode (the setup default), Set aside never changes "Left to spend". That is how a spending cap works. Do you want to keep "Spend up to" and add one muted line "Free after bills still due" (decision page item 3 A)? Or should the app lead with "Keep at least" (item 3 B)?
→ Affects PROD-101, PROD-102 (forecast), item 3.

**Q2. "Saved" in Budget (LOGIC-011).** Money set aside for goals is set-aside money under the new model. Should Budget's "Saved this month" include it? The synthesis says yes. The only open part is the label, which depends on item 2 (one set of words).
→ Affects LOGIC-011, item 2.

**Q3. Late salary with "Ask me first" (LOGIC-010).** Your November salary is confirmed on 2 December. Should its payday goal money count for November (today: it fills November's Every-month goal, which is then closed at once) or for December?
→ Affects LOGIC-010 (P3).

**Q4. Buying a goal counts in this month's limit (LOGIC-020).** In round 2 you kept this as your decision (LOG-9). Is that still what you want? Example: Japan trip 2.000 € saved over months, then spent in one month → "over budget" that month.
→ Affects LOGIC-020 (P3), RED-03 (trip), item 12.

## Facts about your data and phone (no agent could see them)

**Q5. Old balance corrections (ARC-02).** On 10 December between about 15:50 and 19:50 German time (14:53–18:51 UTC, the PR 57 and PR 59 merges), did you install an update, put money into a goal, and then use "Correct balance" on that account? Only then can goal money be counted twice. If you are unsure, the "Check my data" card (SYN-03) would find it.
→ Decides whether ARC-02 needs a one-time repair or only the version fix.

**Q6. Locked cash (ARC-06).** Before the update of 10 December, did you have a cash account set to not count for spending (for example emergency cash)? If yes, it now counts for spending again, and you need to set it to "Savings" once.
→ Affects ARC-06.

**Q7. Android version of your phone (PERF-2).** On Android 12 or newer the lost-save case is rare. On 8–11, Back can trigger it. The fix is one line either way.

**Q8. Do you use a credit-card account in the app (RED-01)?** If yes, Set aside lets you set aside money the card will take.
→ Confirms RED-01 as P1 for you.

**Q9. Is Google backup on for your phone (PROD-104)?** If not, your data is only on the phone until you export it.

**Q10. Which budget mode do you use today (LOGIC-001, LOGIC-003)?** Past-month rewriting and the silent warning matter only in "Keep at least".

**Q11. Do you use the light theme (UX-007)?** Goal colours fail contrast only in light mode.

**Q12. Do you ever turn the phone sideways on the lock screen (UX-009)?** If not, item 15 can stay "Today".

## Process

**Q13. Keep the previous APK (SYN-02).** Today every merge to main reaches your phone through the updater, and the previous APK is deleted. Is it OK to keep the previous APK downloadable (a dated release; "latest" still moves at once)? It costs you nothing and keeps your "merge right away" rule. (An earlier idea, publishing only after you tried the build, was dropped because it goes against that rule.)

**Q14. Decision page picks.** 24 items are waiting (items 21–24 are new: "Check my data", credit card Correct balance, Budget top card in German, long German button labels): https://claude.ai/artifact/4tX4ZGeVHawQnQ8LNMtgzT. Paste the "Copy my decisions" text when ready.

## New questions from the extra checks (update pass)

**Q15. Goal money in travel mode (RED-03).** You decided that travel mode makes savings spendable. Since 10 Dec goals live inside accounts as set-aside money. While travelling, should money set aside for goals (for example "Japan trip" or "Notgroschen") also become spendable, stay protected, or should you pick per goal when the trip starts (item 12 A)?
→ Affects RED-03, item 12.

**Q16. Safety copies: weekly or monthly (PROD-105, INV3-16)?** In the review round on 8 Dec you picked automatic copies "MONTHLY". The app makes them every 7 days by default (`Settings.safetyEvery = 7`). Weekly is safer and costs only storage. Keep weekly, or change the default to monthly as decided? Also: "Keep 7" means the last 7 copies, so weekly copies cover about 7 weeks.
→ Affects the default only; INV3-16 rewords the page either way.

**Q17. "Ask me first" for incomes (ARC-10, LOGIC-010).** After the update, existing recurring incomes (your salary) are set to "Ask me first", so the salary waits for your tap before it is booked. Is that what you want for the salary, or should existing incomes book by themselves as before?
→ Affects the migration default (Json default `ask = income`).

**Q18. Buying a goal from two accounts (LOGIC-020).** Your goal rule says "Spent logs one OUT". With money set aside in two accounts, the app books one OUT per account. Fine, or do you want one entry?
→ Small; affects how Recent shows a goal purchase.

**Q19. Credit card balance (INV2-01, item 22).** When you correct a credit card's balance, do you type what you owe as a plus number (as on the statement)? Today that books twice the amount as income. Item 22 shows the options.

**Q20. Cash as a source for a savings-account goal (ARC-07).** You decided "No Cash as goal source". Savings-account goals still accept cash as a source. Should that be blocked too (the synthesis says yes)?

## Disagreements between agents, and how they were settled

| Point | Positions | Conclusion (evidence, not a vote) |
|---|---|---|
| D1 ARC-02 vs LOGIC-021 | HIGH DEFECT vs MEDIUM RISK | Mechanism real. Exposure window about 4 h (A10, from git merge times and "only main publishes latest"). Final: MEDIUM RISK, P2. Q5 settles the rest |
| D2 PROD-101 | HIGH DESIGN_ISSUE vs intended behaviour | Behaviour is the definition of a spending cap. The valid part is three unlinked numbers. Final: MEDIUM DESIGN_ISSUE, P2, Q1 |
| D3 PERF-1 | HIGH, is it real? | Confirmed by A06, A10 and SYN. Stays HIGH, P1 |
| D4 LOGIC-010/011/020 | defect vs owner choice | LOGIC-011 kept as an inconsistency (P2). LOGIC-010 and LOGIC-020 are owner questions (Q3, Q4) |
| D5 PERF-2 | does newer coroutines fix it? | No (A10 tested 1.7.3 and 1.9.0). Stays MEDIUM, P1 because the fix is one line |
| D6 Owner decisions (update pass) | A11 flagged 11 findings that go against recorded owner decisions | The synthesis read each memory line. Accepted: PROD-105, UX-013, UX-017 → SUBJECTIVE; PROD-109 REJECTED (owner declined it); parts of UX-001, UX-005/PROD-106, RED-03, PROD-110 and SYN-02 withdrawn. Not accepted: PROD-101 stays a MEDIUM DESIGN_ISSUE (three unlinked "what is left" numbers are not covered by any pick). LOGIC-020 and PROD-101 field "mismatches" are by design: the agent's `type`/`severity` is kept, the synthesis value is in `type_final`/`severity_final` (`02_FULL_AUDIT.md`, owner-decision section) |
| D7 INV2-01 type | A13: DESIGN_ISSUE MEDIUM | Kept. The sign rule is consistent inside core, the trap is in the sheet's wording and default answer; Undo exists. P2, item 22 |
