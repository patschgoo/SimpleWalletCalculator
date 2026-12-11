# Mockups

All mockups are in **dark mode** (the app's own dark palette from `Theme.kt`). Each mockup shows **Today** (redrawn from the current Compose code; the app could not be run here) next to the proposed options, every option on its own phone. A red outline marks what changed. `suggested` marks the reviewers' pick.

- `img/` – rendered PNGs (open these on a phone).
- `src/` – HTML sources; open in a browser. They share `src/phone.css` (tokens from `Theme.kt`) and load Inter from `app/src/main/res/font/`.
- `index.html` – all mockups on one page, with a pick per mockup and a "Copy my picks" button.

| # | File | Findings |
|---|---|---|
| 1 | 01-coming-up-one-place | UX-2, PROD-6, INT-4 |
| 2 | 02-money-tab-structure | PROD-12, UX-16 |
| 3 | 03-one-way-to-save | PROD-3, UX-3, PROD-1 |
| 4 | 04-settings-diet | PROD-4, UX-11, ARCH-5 |
| 5 | 05-goal-put-in-guard | LOG-1, LOG-2 |
| 6 | 06-quick-add | PROD-5 |
| 7 | 07-limit-alerts | PROD-10 |
| 8 | 08-confirm-recurring | PROD-9 |
| 9 | 09-wallet-recovery | SEC-4, SEC-3, QA-3 |
| 10 | 10-contrast-and-touch | UX-6, UX-8, UX-9, CONS-6 |
| 11 | 11-tablet-landscape | UX-13 |
| 12 | 12-plus-button | UX-1 |
| 13 | 13-correct-balance | PROD-8, PROD-1, RT-17 |
| 14 | 14-refund-received | QA-1 |

To re-render: `node render.js project-audit/mockups/src project-audit/mockups/img 1` with Playwright (script in the audit PR description).
