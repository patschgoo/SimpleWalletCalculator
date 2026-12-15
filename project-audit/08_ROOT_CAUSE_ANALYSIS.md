# 08 Root cause analysis — round 4

Nine clusters. The machine-readable form is the `clusters` array in `FINDINGS.json`. The main pattern this round: **every new feature re-answered an old question in its own place.** Examples: which month a date is in, what counts as spent, whose entry this is, what a missing category means. Each answer was right for its own feature, and together they disagree.

## RC-01 Partner sync has no stable identity (P0)

- **Symptoms:** SEC-001, DATA-003 (+SEC-004), DATA-001, DATA-002, LOGIC-101, DATA-004, DATA-005, SEC-006, DATA-012, LOGIC-114, RED-103, UX-008, SEC-011, SEC-007, PROD-203 (+DATA-011).
- **Components:** core `Partner.kt` (refresh, apply, findLocal, stamps, tombstones), `PartnerUi.kt`, the restore paths in `WalletViewModel`, `Bulk.delete`.
- **Why it exists:**
  - Share ids are `<phone>:<local id>`, and local ids get reused after a restore.
  - "No longer in my packet" is read as "deleted".
  - A new pairing issues new ids for the same account.
  - `share` state travels in backups, but the key does not.
  - The merge was designed for two phones that never restore, re-pair or stop sharing. It was never run on two phones.
- **Fundamental fix:**
  - Add a pairing generation id, and give each entry an owner and an origin.
  - Make stop-sharing an explicit message.
  - After a restore or re-pair, run a full compare that deletes only explicit tombstones.
  - Refuse edits and deletes of foreign or read-only entries in every path.
  - Last-writer-wins and the crypto stay as they are.
- **Fixes made unnecessary:** separate patches for SEC-004, DATA-001, DATA-002, DATA-004 and LOGIC-101.

## RC-02 Two month definitions (P1)

- **Symptoms:** LOGIC-106 (+PROD-204, ARC-009), ARC-001 (+LOGIC-105), DATA-010, ARC-007, RED-104.
- **Why it exists:** BudgetPeriod arrived in PR #91, but earlier code calls `YearMonth.from(today)` in Ops wrap-up, Goals, Review, Export, the BudgetAlerts prune, the backup scope and the raise-limit prompt. The owner knew about three of these places; there are seven.
- **Fundamental fix:** one `BudgetPeriod.monthOf(date)` everywhere, plus a source-scan test that forbids calendar-month calls outside it.
- **Fixes made unnecessary:** ARC-001, ARC-009, PROD-204, DATA-010 and ARC-007 as separate patches.

## RC-03 "No category" means income (P1)

- **Symptoms:** LOGIC-102 (+DATA-007), LOGIC-103 (+DATA-006), SYN-101, LOGIC-104.
- **Why it exists:** `Goals.isIncome` treats `categoryId == null` as income so that very old entries keep working. The new paths (CSV, notifications, partner apply) create null-category money in. Payday filling also never asks whose money it is.
- **Fundamental fix:**
  - Income only with an explicit Income-type category; migrate old nulls once.
  - New paths default to "Other money in".
  - Payday filling uses only this phone's own entries.
- **Fixes made unnecessary:** DATA-007 and DATA-006 as separate patches. It also covers round 3 INV3-15, which has the same rule underneath.

## RC-04 Blind reversal of cash bills (P1)

- **Symptoms:** DATA-008 (+LOGIC-107), LOGIC-108, DATA-009 (+PROD-202), RED-106.
- **Why it exists:** `Ops.undoBills` reverses an entry's bills as if nothing had happened since. Several paths change a cash balance with `bills = null` (save to bank, partner apply, Bulk). `Cash.unsure` only lists GUESS/NONE marks, so nothing tells the user. D-14 explicitly calls silent drift a defect.
- **Fundamental fix:** one core rule. Any cash balance change that can't be mapped to exact bills creates an unsure mark carrying the difference, and the existing Home card asks the user.
- **Fixes made unnecessary:** separate per-path bill guessing.

## RC-05 Linked-entry rules live in the + sheet (P2)

- **Symptoms:** ARC-011, ARC-002 (+LOGIC-110), LOGIC-111, LOGIC-109, LOGIC-119, LOGIC-123, PROD-205, LOGIC-120, RED-109, RED-107, RED-108, RED-105.
- **Why it exists:** `EntrySheet.save` grew the rules for the savings part, owed, refund, split and borrow. `Bulk`, delete and trades were written later against core alone. This is round 3 ARC-12/CODE-09, still open and grown.
- **Fundamental fix:** move each rule into a core Ops function with a test, and have every path call it.
- **Fixes made unnecessary:** separate Bulk patches (ARC-002), the delete-borrow patch (LOGIC-111) and the refund caps in the UI (LOGIC-123).

## RC-06 Every surface computes "spent" itself (P2)

- **Symptoms:** LOGIC-112, LOGIC-113, LOGIC-121 (+ARC-005), LOGIC-115, RED-101, RED-102, PROD-201, LOGIC-122.
- **Why it exists:** `monthStats` is shared by Home, Budget, the main widget and Review. The week view, week widget, export, trip end, recurring-in-limit and the year net-worth calculation each walk entries themselves. Some rules (refund month, shared recurring, week) were never decided.
- **Fundamental fix:** `Stats.of(range)` in core, used by every surface, plus three owner rules (items 14, 15, 16).
- **Fixes made unnecessary:** separate patches for the week widget, export totals and trip end.

## RC-07 Features outgrow Help, Settings and testing (P1 for the process)

- **Symptoms:** PROD-214, PROD-208 (+UX-002), PROD-210 (+UX-016), PROD-212, PROD-211, UX-014, PROD-209, SYN-102.
- **Why it exists:** the owner's rule is "merge as soon as the build passes". CI runs only core tests, and the app layer has none. Nothing has been tried on a phone since PR #63, with 33 PRs since then.
- **Fundamental fix:** a "finish" step per feature (Help answer, Settings place, core test, phone check every N PRs), and adopt the audit probes. This touches the owner's process rule, so it is put to the owner as a question (item 30).

## RC-08 Background surfaces bypass the app layer (P2/P3)

- **Symptoms:** ARC-010, ARC-003, ARC-004, SEC-005 (+ARC-012), ARC-006, ARC-008, SEC-012, SEC-003, UX-018.
- **Why it exists:** widgets, receivers and jobs read `wallet.json` directly with the lossy `read()`, set display globals, and keep side flags in prefs. Round 3 ARC-05/ARC-09/ARC-11 are still open.
- **Fundamental fix:** a `WalletRepository` (see `04`).

## RC-09 Owner text rules are not enforced by tests (P2/P3)

- **Symptoms:** UX-001, 003, 004, 005, 006, 007, 009, 010, 011, 013, 015, 017, 019, 020.
- **Why it exists:** GermanTextTest checks only that a translation exists. The glossary and fit rules depend on memory, and the bundled Inter font draws about 10 % wider than estimates assume.
- **Fundamental fix:**
  - Glossary test (UX-019).
  - A fit check for every row or pill string in German at 360 dp with Inter, reusing A04's `tools/A04/measure.js`.
