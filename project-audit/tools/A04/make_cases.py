#!/usr/bin/env python3
"""A04: build text-fit cases (EN + DE) from the source's layout numbers. Widths in dp at a 360 dp phone.
Assumptions (from source, Components.kt / SettingsScreen.kt / EntrySheet.kt):
  page content 360-2*16 = 328; Card inside page 328-2*16 = 296; Sheet content 360-2*18 = 324;
  BottomPanel content 360-2*14 = 332; M3 AlertDialog on 360 dp: ~312 wide, 24 padding -> 264 content (estimate).
  SoftButton: 8 dp padding each side + FitLabel extra 6 each side; FitLabel shrinks to 60 % then ellipsizes.
  Pill: 14+14 (11+14 with icon, icon 16 + gap 6). Widgets: real font is sans-serif (Roboto); Inter used as an upper bound.
Usage: python3 -I make_cases.py <de.json> > cases.json"""
import json, sys
de = json.load(open(sys.argv[1]))
def D(en, id=None):
    v = de.get(id or en)
    if v is None: v = de.get(en)
    if v is None: raise SystemExit("no German for " + repr(id or en))
    return v
cases = []
def seg(cid, screen, width, opts, size=13, fit=False, ids=None):
    ids = ids or [None] * len(opts)
    cases.append(dict(id=cid, screen=screen, kind="segmented", width=width, size=size, weight=600, fitLabels=fit,
                      en=opts, de=[o if o.isdigit() or o in ("Excel", "CSV", "English", "Deutsch") else D(o, i) for o, i in zip(opts, ids)]))
def row(cid, screen, width, n, labels, size=14, weight=600, pad=8, extra=6, gap=8, group=True, weights=None, ids=None):
    ids = ids or [None] * len(labels)
    cases.append(dict(id=cid, screen=screen, kind="buttonrow", width=width, n=n, size=size, weight=weight, pad=pad, extra=extra, gap=gap,
                      group=group, weights=weights, en=labels, de=[D(l, i) for l, i in zip(labels, ids)]))
def line(cid, screen, width, en, de_, size, weight=400, rule="one-line"):
    cases.append(dict(id=cid, screen=screen, kind="line", width=width, size=size, weight=weight, rule=rule, en=[en], de=[de_]))
def flow(cid, screen, width, labels, size=13, weight=600, chrome=None, gap=6, de_=None):
    cases.append(dict(id=cid, screen=screen, kind="flow", width=width, size=size, weight=weight, chrome=chrome, gap=gap, en=labels, de=de_ or [D(l) for l in labels]))

# ---- Segmented controls (all with a German label; widths by context) ----
seg("SEG-budget-view", "Budget top", 328, ["List", "Chart", "Calendar"])
seg("SEG-cal-mode", "Budget › Calendar", 328, ["Day", "Week", "Month", "Year"])
seg("SEG-money-part", "Money top", 328, ["Accounts", "Goals", "Coming up"], fit=True)
seg("SEG-cat-tabs", "Settings › Categories list", 328, ["Spending", "Money in", "On +"])
seg("SEG-cat-dir", "Categories picker tabs", 328, ["When I spend", "When money comes in"], fit=True)
seg("SEG-cat-income", "Category sheet", 292, ["Income", "Other money in"])
seg("SEG-lend", "+ Lent tab (EntryExtras)", 324, ["I lent", "I borrowed"])
seg("SEG-limit", "Budget limit sheet", 324, ["Spend up to", "Keep at least"])
seg("SEG-export", "Export sheet", 332, ["Excel", "CSV", "PDF report"])
seg("SEG-goal-mode", "New goal sheet", 324, ["To buy", "Savings account", "Every month"], size=12.5, fit=True)
seg("SEG-rec-kind", "Recurring form", 324, ["Payment", "Money in"])
seg("SEG-rec-once", "Recurring form", 324, ["Recurring", "One time"])
seg("SEG-contract-renew", "Recurring form › contract", 324, ["1 month", "12 months"])
seg("SEG-monthstart", "Settings › Budget › My month starts", 296, ["1st of the month", "On a day", "When pay arrives"])
seg("SEG-fxstyle", "Settings › Accounts & currency", 296, ["Both amounts", "Small badge"])
seg("SEG-rateold", "Settings › Accounts & currency", 296, ["1 month", "3 months", "Never"])
seg("SEG-guess", "Settings › Categories › bills guess", 296, ["Ask me", "Only Home", "Trust it"])
seg("SEG-remind", "Settings › Reminders", 296, ["Same day", "1 day before", "3 days before"], ids=["remind.same", "remind.1", "remind.3"])
seg("SEG-lockafter", "Settings › App lock", 296, ["Right away", "1 min", "5 min"])
seg("SEG-theme", "Settings › Look", 296, ["System", "Light", "Dark"])
seg("SEG-caticons", "Settings › Customise", 296, ["Solid", "3D pictures"])
seg("SEG-homeshows", "Settings › Customise", 296, ["Both", "Total", "Accounts"])
seg("SEG-coming", "Settings › Customise", 296, ["Tiles", "Compact", "Dates"])
seg("SEG-rectotal", "Settings › Customise", 296, ["Tiles", "Split bar", "30 days"])
seg("SEG-moneylist", "Settings › Customise", 296, ["Buttons", "Tick off"])
seg("SEG-paid", "Settings › Customise", 296, ["In brackets", "Two lines"])
seg("SEG-backupscope", "Settings › Backup", 296, ["Everything", "This month", "Balances"])
seg("SEG-backupremind", "Settings › Backup", 296, ["Off", "Weekly", "Monthly"])
seg("SEG-safety", "Settings › Backup › safety copies", 296, ["Daily", "Weekly", "Monthly"])
seg("SEG-owed", "Owed sheet", 324, ["I'll pay", "I'll get money"])
seg("SEG-acctkind", "New account sheet", 324, ["Bank", "Cash", "Depot", "Card"])
seg("SEG-cashsavings", "Cash account sheet", 324, ["Spending", "Savings", "Both"], ids=[None, "cash.savings", None])
seg("SEG-aside", "Set aside sheet", 324, ["Everyday", "Savings"], ids=["acct.everyday", "acct.savings"])
seg("SEG-barcode", "Loyalty card form", 324, ["Barcode", "QR code"])

# ---- button rows ----
row("ROW-review", "Budget › Chart: review buttons", 296, 2, ["Month review", "Year review"])
row("ROW-trade", "Stock page: Buy / Sell / Dividend (plain Row: no shared size)", 324, 3, ["Buy", "Sell", "Dividend"], group=False)
row("ROW-pair-match", "Partner: Code scanned panel", 332, 2, ["They don't match", "They match"], group=False)
row("ROW-receipt", "Receipt viewer", 332, 2, ["Remove photo", "Done"], group=False)
row("ROW-recovery", "Lock backups dialog: recovery key", 240, 2, ["Copy", "Save as file"])
row("ROW-guess", "I guessed the bills dialog (weights 1/1/1.2, text wraps)", 264, 3, ["Later", "Change", "Looks right"], size=13, pad=4, extra=0, group=False, weights=[1, 1, 1.2])
row("ROW-unsure", "Cash: bills to check row", 296, 2, ["Looks right", "Change"], size=13, pad=4, extra=0, group=False)

# ---- single lines and titles ----
for en in ["Share with a partner", "Accounts & currency", "Reminders & lock", "Backup & about", "Categories", "Look", "Customise…"]:
    line("TITLE-" + en, "Settings page title (22 sp, 272 dp beside Back)", 272, en, D(en), 22, 600, rule="one-line-preferred")
for k, name in [("Sync with %1$s's phone", "Alexandra"), ("Remove %1$s's phone", "Alexandra")]:
    line("PANEL-" + k, "Partner BottomPanel title (18 sp)", 324, k.replace("%1$s", name), D(k).replace("%1$s", name), 18, 600, rule="one-line-preferred")
line("PANEL-paired", "Partner paired card name (16 sp, 296-44-12)", 240, "Alexandra's phone", D("%1$s's phone").replace("%1$s", "Alexandra"), 16, 600, rule="one-line-preferred")
line("SEC-phones-talk", "Partner section label (15 sp)", 320, "How the phones talk", D("How the phones talk"), 15, 600)
# Settings main GroupRow summaries: 12 sp, maxLines 1 + Ellipsis; width 296-40-12-12-16 = 216
sums = [
    ("Budget", "1.500 € a month · recurring counted", D("%1$s a month").replace("%1$s", "1.500 €") + " · " + D("recurring counted")),
    ("Budget (not counted)", "1.500 € a month · recurring not counted", D("%1$s a month").replace("%1$s", "1.500 €") + " · " + D("recurring not counted")),
    ("Accounts", "⚠ 6 accounts · EUR · live rates off", "⚠ " + D("%1$s accounts").replace("%1$s", "6") + " · EUR · " + D("live rates off")),
    ("Share (off)", "Off · share accounts and a budget", D("Off · share accounts and a budget")),
    ("Share (on)", "With Alexandra · 3 shared", D("With %1$s · %2$s shared").replace("%1$s", "Alexandra").replace("%2$s", "3")),
    ("Categories", "38 · pictures, colours, limits, words", D("%1$s · pictures, colours, limits, words").replace("%1$s", "38")),
    ("Reminders & lock", "App lock off · 3 days before · 80 %", D("App lock off") + " · " + D("3 days before") + " · 80 %"),
    ("Look", "Calm · System theme · English", "Ruhig · " + D("System theme") + " · Deutsch"),
]
for n, en, de_ in sums:
    line("SUM-" + n, "Settings main row summary (12 sp, 1 line, …)", 216, en, de_, 12, 400, rule="ellipsis")
# Partner pictures: 4 equal columns, 12 sp Medium, maxLines 1, no overflow handling
pics = "Bear Apple Cloud Bike Fish Moon Guitar Cactus Fox Anchor Lemon Rocket Turtle Key Sunflower Balloon Bee Mushroom Boat Owl Cherries Bell Penguin Rainbow Pretzel Elephant Star Pizza Butterfly Hat Octopus Tree".split()
for w in pics:
    line("PIC-" + w, "Partner pairing pictures (page card: 4 x 68 dp)", 68, w, D(w), 12, 500, rule="clip")
# Goal Money menu hints: DropdownMenu max 280; text room ~ 280-12-24-12-12 = 220; 12 sp, maxLines 1, clip
for lab, hint in [("Set aside", "Put money into this goal"), ("Spent", "You bought it"), ("Keep", "Keep this month's money"), ("Finish", "Mark the goal as done"), ("Release", "Money becomes free again")]:
    line("MENU-" + lab, "Goal Money ▾ menu hint (12 sp, max 220)", 220, hint, D(hint), 12, 400, rule="clip")
# Stock page: gain line Row(EvenText no weight + Text) - how much room is left for the gain text
line("STOCK-gainline", "Stock page 'Bought for … · avg …' (13 sp) in 324 dp", 324, "Bought for 1,234.56 € · avg 12.35 € · +123.45 € (+10.0%)",
     D("Bought for %1$s · avg %2$s").replace("%1$s", "1.234,56 €").replace("%2$s", "12,35 €") + " · +123,45 € (+10,0 %)", 13, 400, rule="one-line-preferred")
# + sheet (Received): "Refund for a purchase? Pick it" row: 324-28 padding-18 icon-16 chevron-2*10 gaps = 242; 14 sp SemiBold, 1 line + Ellipsis
line("REFUND-row", "+ Received: refund-from-purchase row", 242, "Refund for a purchase? Pick it", D("Refund for a purchase? Pick it"), 14, 600, rule="ellipsis")
# Bottom nav: 5 slots of (360-16)/5
for en, de_ in [("Home", D("Home")), ("Budget", D("Budget")), ("Money", D("Money")), ("Settings", D("Settings", "tab.settings"))]:
    line("NAV-" + en, "Bottom nav label (12 sp, ellipsis)", 68.8, en, de_, 12, 600, rule="ellipsis")
# ---- widgets (real font Roboto; Inter = upper bound). autosize min in brackets ----
line("W-small-title", "Main widget 2x1 (100 dp): title 12 sp (min 9)", 100 - 14 - 32, "Left · Dec", D("Left · %1$s").replace("%1$s", "Dez"), 12, 500, rule="autosize:9")
line("W-left-title-4", "Main widget 4x1 (215 dp): title 13 sp (min 9)", 215 - 28 - 48, "Left to spend in December", D("Left to spend in %1$s").replace("%1$s", "Dezember"), 13, 500, rule="autosize:9")
line("W-left-title-over", "Main widget 4x1: over title", 215 - 28 - 48, "Over budget in September", D("Over budget in %1$s").replace("%1$s", "September"), 13, 500, rule="autosize:9")
for wdp in (215, 272):
    btn = (wdp - 30) / 3 - 8 - 14 - 4
    for en in ["Spend", "Cash", "Received"]:
        line(f"W-big-{en}-{wdp}", f"Buttons widget at {wdp} dp: label 12 sp (min 9)", btn, en, D(en), 12, 500, rule="autosize:9")
for wdp, n in ((215, 3), (272, 4)):
    tile = (wdp - 12) / n - 4
    for en in ["Groceries", "Eating out", "Family & friends", "Phone & internet", "Coffee & snacks", "Hair & beauty", "Hobbies & fun", "Sport & fitness", "Fees & bank"]:
        import re
        cde = re.search(r'"' + re.escape(en) + r'" to "([^"]*)"', open(sys.argv[2]).read()).group(1)
        line(f"W-ql-{en}-{wdp}", f"Quick log {n} tiles at {wdp} dp: 11 sp (min 8, then …)", tile, en, cde, 11, 500, rule="autosize:8")
line("W-cash-label", "Cash strip 150 dp: label 11 sp (min 8)", 150 - 20 - 32, "In your wallet", D("In your wallet"), 11, 400, rule="autosize:8")
line("W-locked", "Any money widget, locked (message 40 dp min)", 100 - 20, "Unlock to see", D("Unlock to see"), 12, 400, rule="wrap")
# ---- + sheet extras chips (FlowRow in 324 dp): Note, Tag, Receipt, Favourite, Same price each time, Split ----
flow("FLOW-extras", "+ sheet chips under the account (FlowRow, 324 dp)", 324, ["Note", "Tag", "Receipt", "Favourite", "Same price each time", "Split"],
     chrome=[47, 47, 47, 47, 28, 47])
flow("FLOW-export", "Export: which months (FlowRow, 332 dp)", 332, ["December", "November", "2026", "Everything", "Pick…"], chrome=[28] * 5,
     de_=["Dezember", "November", "2026", D("Everything"), D("Pick…")])
json.dump(cases, sys.stdout, ensure_ascii=False, indent=1)
