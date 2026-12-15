#!/usr/bin/env python3
import json, os
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
def o(key,label,shows,caption,rec=False):
    d={"key":key,"label":label,"shows":shows,"caption":caption}
    if rec: d["rec"]=True
    return d
I=[]
def item(area,title,context,findings,screen,options):
    I.append({"n":len(I)+1,"area":area,"title":title,"context":context,"findings":findings,"screen":screen,"options":options})

A="Partner sharing"
item(A,"Stop sharing one account cleanly",
 "Switching a shared account back to 'Only on this phone' makes the next sync copy all its entries into a second account. Really broken today.",
 ["SEC-001"],"Settings › Share with a partner",
 [o("Today","Current app","Partner page: account list with 'Girokonto · Shared' and 'Gemeinsam · Shared'. User switched Girokonto to 'Only on this phone'. Next to it, Money tab after the next sync: a new account 'Girokonto (2)' appears with 48 entries, Girokonto shows 0,00 €, total unchanged but split over two cards. No message.","Tapping 'Only on this phone' silently splits the account at the next sync."),
  o("A","Partner's copy disappears","Same switch. After tapping it a dialog: 'Stop sharing Girokonto? Anna's copy will be removed at the next sync. Your entries stay here.' [Cancel] [Stop sharing]. Money tab after sync: one Girokonto 2.340,50 €, no '(2)' account. Circle the dialog text.","Clean on both phones; Anna loses her view of the account (her own entries in it come back to her as read-only history).",True),
  o("B","Partner keeps a frozen copy","Same dialog, text: 'Anna keeps a copy that no longer updates.' Anna's Money tab shows 'Girokonto (Paul) · not shared any more' greyed, amount 2.340,50 € frozen. Circle the grey label.","Nothing vanishes on Anna's phone, but an old copy stays in her total until she deletes it.")])
item(A,"Pairing again keeps one account",
 "After 'Remove partner' and pairing again (or after a failed pairing) the shared account and all its entries appear twice and the total counts them twice. Really broken today.",
 ["DATA-003","SEC-004","UX-008"],"Settings › Share with a partner",
 [o("Today","Current app","Money tab after pairing again: two cards 'Gemeinsam 1.710,00 €' and 'Gemeinsam 1.710,00 €', total 'Everything 7.770,00 €' (was 5.910,00 €). No message.","Pairing again doubles the joint account."),
  o("A","Reconnect the old account","Pairing screen after scanning: 'You shared Gemeinsam with Anna before. Reconnect it?' [Reconnect] (preselected). Money tab afterwards: one 'Gemeinsam 1.710,00 €', total 5.910,00 €. Circle the reconnect line.","The app recognises the account and merges instead of copying.",True),
  o("B","Remove asks what to keep","'Remove partner' sheet: radio 'Keep Anna's entries as my own' / 'Delete Anna's entries from this phone'. Pairing again later starts fresh. Circle the two radio rows.","Simpler to build, but a repeat pairing still needs the user to choose correctly.")])
item(A,"Restoring a backup while paired",
 "Restoring a 'This month' or older backup while paired makes the partner's phone delete shared history or overwrite a private entry at the next sync. Really broken today.",
 ["DATA-001","DATA-002"],"dialog",
 [o("Today","Current app","Toast 'Backup restored'. Then Anna's phone after the next sync: Gemeinsam history shows only December, 4 entries gone, balance 140,00 € different. No message on either phone.","The restore silently deletes history on the other phone."),
  o("A","Pause sharing after a restore","After restore a card on the Partner page: 'Sharing paused after a restore. Next sync compares everything first; nothing is deleted on Anna's phone.' [Sync now]. Circle the card.","Restores are safe; one extra tap to resume.",True),
  o("B","Only full backups while paired","Restore picker with 'This month' and 'Balances' backups greyed: 'While you share with Anna, only full backups can be restored.' Circle the grey rows.","Blocks the main trigger, but an older full backup can still overwrite a private entry.")])
item(A,"Partner's entries can't be deleted here",
 "Edit many lets you select and delete Anna's read-only entries, and the delete also removes her own lend on her phone. Really broken today.",
 ["LOGIC-101"],"Entries list (Edit many)",
 [o("Today","Current app","Entries list in select mode, 3 rows ticked incl. 'Paul lent 50,00 € · from Gemeinsam' (Anna's phone shows it as read-only). Bottom bar 'Delete 3'. After sync on Paul's phone: the lend and 'Anna owes you 50,00 €' are gone.","Edit many ignores 'not changeable here'."),
  o("A","Partner rows locked","Same list; Paul's rows show a small lock and can't be ticked; bottom bar 'Delete 2 · 1 from Paul can't be changed here'. Circle the lock and the bar text.","Matches the single-entry rule.",True),
  o("B","Delete only on this phone","Paul's row can be ticked; confirm text 'Paul's entry is hidden here only.' Circle the text.","Keeps flexibility, but the two phones then show different totals.")])
item(A,"Clear pairing pictures and errors",
 "The German picture words on the safety check are cut off, and three failure states only say it didn't work. Really broken today (cut words) and preventive (errors).",
 ["UX-001","UX-008","SEC-007"],"Settings › Share with a partner (pairing)",
 [o("Today","Current app","Pairing check: row of 4 grey 68 dp tiles: sunflower 'Sonnenblu', rainbow 'Regenbo', butterfly 'Schmetterli', owl 'Eule'. Below: 'Same pictures on both phones?' [No] [Yes]. Second phone frame: error 'Sync didn't work' with only [OK].","Words cut; errors give no way forward."),
  o("A","2×2 picture grid + clear errors","Pairing: 2×2 grid of 140 dp tiles, emoji 34 sp, words whole on one line (Sonnenblume, Regenbogen, Schmetterling, Eule). Error frame: 'Anna's phone isn't nearby. Turn on Bluetooth on both phones, or use the shared folder.' [Try again] [Use folder]. Circle grid and error buttons.","Bigger check, room in German, every error has a next step.",True),
  o("B","Shrinking words + clear errors","Same row of 4 tiles, words shrink to fit (Schmetterling at about 10 sp). Same error frame as A.","Smallest change; words get small.")])
item(A,"Partner's salary and my goals",
 "Anna's salary into the joint account fills Paul's payday goals and sets money aside there. Your choice (today's behaviour looks broken).",
 ["LOGIC-103","DATA-006"],"Home",
 [o("Today","Current app","Paul's Home: toast 'Put aside 200,00 € for Urlaub from salary' after Anna's 2.400,00 € salary arrived in Gemeinsam. Goal Urlaub 1.200,00 → 1.400,00 €; Gemeinsam shows 'Set aside 200,00 €'.","Paul's goals react to Anna's income."),
  o("A","Only my own pay fills my goals","Same Home, no toast; Gemeinsam entry 'Anna · Salary 2.400,00 €' with Anna's name tag; Urlaub stays 1.200,00 €. Circle the name tag and unchanged goal.","Goals follow only your own money in.",True),
  o("B","Ask each time","Card on Home: 'Anna's salary arrived in Gemeinsam. Fill your payday goals from it?' [No] [Yes]. Circle the card.","Flexible, one more question per payday.")])
item(A,"Joint account: show money set aside",
 "Goal money and set-aside on a joint account stay on one phone, so the partner sees it as free and can spend it. Your choice.",
 ["PROD-203","DATA-011"],"Money › account sheet (joint account)",
 [o("Today","Current app","Anna's sheet for Gemeinsam: 'Free to spend 2.400,00 €'. Paul's phone, same account: 'Free 1.800,00 € · Set aside 600,00 € (Urlaub)'.","The two phones disagree on what is free."),
  o("A","Send set-aside totals","Anna's sheet: 'Free 1.800,00 € · Paul set aside 600,00 €' in a grey line. Circle the grey line.","Both phones agree; Anna can't change Paul's goals.",True),
  o("B","Keep entries only, add a hint","Anna's sheet: 'Free to spend 2.400,00 €' and small grey line 'Paul may have set money aside on his phone'. Circle the hint.","No new data travels; still two different numbers.")])
item(A,"Shared cash: bills stay right",
 "In a shared cash account, Anna's entries and edits change the balance but not the counted bills, without a word. Really broken today.",
 ["DATA-009","PROD-202","LOGIC-108"],"Home (cash bills card)",
 [o("Today","Current app","Home cash card 'Bargeld 50,00 € counted' while the account shows 30,00 € after Anna's 20,00 € spend. No warning.","Count and balance drift apart silently."),
  o("A","Ask to check after partner entries","Cash card: 'Anna spent 20,00 € from Bargeld. Which bills?' [Check bills]. Circle the card.","Keeps counts right; one tap per partner cash entry.",True),
  o("B","Cash can't be shared","Partner page: Bargeld row greyed 'Cash stays on this phone'. Circle the row.","Simplest; couples can't share a cash box.")])

A="Money in and imports"
item(A,"Money in without a category",
 "Bank import and bank notifications store unknown money in with no category, which counts as Income and fills payday goals once per line. Really broken today.",
 ["LOGIC-102","DATA-007","SYN-101"],"Budget (top card) + import list",
 [o("Today","Current app","Import list row 'XY Treuhand · Ruecklastschrift +35,00 € · Money in'. Budget afterwards: 'Income 2.435,00 €' (was 2.400,00), toast 'Put aside 50,00 € for Urlaub'.","A returned direct debit counts as salary."),
  o("A","Unknown = other money in","Row 'XY Treuhand +35,00 € · Other money in'. Budget Income 2.400,00 € unchanged, no goal toast. Circle the row label.","Only real income fills goals; user can change the category later.",True),
  o("B","Ask a category per unknown line","Import list: unknown lines get a red 'Pick a category' chip and Add stays off until all are picked. Circle the chip.","Exact, but slow for a long statement.")])
item(A,"Bank import: see and untick lines",
 "The import list shows only 40 lines, nothing can be unticked, and a transfer you already booked is added again. Really broken today.",
 ["SYN-101","LOGIC-104"],"Settings › Import from your bank (preview)",
 [o("Today","Current app","Preview: '63 entries found · 61 new · 2 already in the app', 40 rows, then 'and 23 more', button 'Add 61 entries'. Row '+500,00 € Umbuchung Tagesgeld' not marked.","You import lines you never saw; a Move is booked twice."),
  o("A","Full list with ticks","Scrolling list of all 63 rows, each with a tick box; '+500,00 € Umbuchung · Already booked as a move · skipped' unticked; button 'Add 60 entries'. Circle a tick box and the skipped move.","Full control; slightly longer screen.",True),
  o("B","Full list, no ticks","All 63 rows visible, the known move marked skipped, no tick boxes.","Fixes the duplicate, but no way to leave out a line.")])
item(A,"Bank app payments: which account",
 "'Add' on a payment from the bank app always books into the default account. Your choice (preventive).",
 ["PROD-206","SEC-008"],"Home (bank notification card)",
 [o("Today","Current app","Home card 'From Sparkasse: REWE −23,45 €' [Skip] [Add]. Add books into 'Girokonto (default)' even though the card is from the DKB app.","Every payment lands in the default account."),
  o("A","Remember account per bank app","Card 'From DKB: REWE −23,45 € · into DKB Visa ▾' [Skip] [Add]. Circle the account chip.","One-time pick per bank app (not per shop, which you declined).",True),
  o("B","Pick each time","Card with account chip always empty: 'Choose account ▾'; Add off until chosen.","Never wrong, one tap more each time.")])

A="Month and budget numbers"
item(A,"Month start used everywhere",
 "With 'My month starts' on payday, wrap-up, goals, month review, export, 'This month' backups and budget warnings still use the calendar month. Really broken today (only if you set a payday start).",
 ["LOGIC-106","PROD-204","ARC-009","DATA-010","ARC-001","LOGIC-105","ARC-007"],"Budget › Chart › Month review",
 [o("Today","Current app","Month review 'December' (25 Nov–24 Dec): 'Out 910,00 €' but 'Your biggest buy: Bread 10,00 €' (the 900,00 € TV is missing). Wrap-up card appears on 1 Jan for a month that ended 24 Dec. Budget warning '80 % of your limit' shown again after every save.","Two month definitions mix."),
  o("A","Everything follows my month","Review 'December · 25 Nov–24 Dec': Out 910,00 €, 'Your biggest buy: TV 900,00 €'. Wrap-up card on 25 Dec. One warning per month. Circle the date range and biggest buy.","One month everywhere, incl. export and partial backups.",True),
  o("B","Money follows my month, calendar views stay","Review, wrap-up, goals, warnings follow the payday month; the calendar page and Excel export keep calendar months, labelled 'Calendar month'. Circle the label.","Calendar stays familiar; two kinds of month remain visible.")])
item(A,"Setup tells the truth",
 "Setup says recurring payments are not counted, but they are by default, so a new user with rent starts on 'Over budget'. Really broken today (new installs, e.g. your partner's phone).",
 ["PROD-201"],"Setup step 2",
 [o("Today","Current app","Setup: 'Spend up to' – 'A fixed amount you may spend each month. Recurring payments are not counted.' Limit 800 €, rent 900 €. Home after setup: 'Over budget −113,99 €' in red.","The promise and the number contradict."),
  o("A","Say they count, show the result","Text 'Recurring payments like rent count in this amount.' Under the field: 'After rent 900 €: you'd have −100 € · raise it?' [Raise to 1.700 €]. Circle the line.","Honest and helps pick a real limit.",True),
  o("B","New installs start with recurring off","Same old text; on new installs 'Count recurring payments in my limit' starts off. Circle the setting.","Text becomes true, but this reverses your 14 Dec default (D-07) for new users.")])
item(A,"One number for 'this week'",
 "Week view says 'Paid this week 60 €', the week ring widget says 30 €, Budget agrees with the widget. Really broken today (the rule is your choice).",
 ["LOGIC-121","ARC-005"],"Budget › Calendar › Week + widget 2x2 ring",
 [o("Today","Current app","Week view 'Paid this week 60,00 €' (shop 50, Spotify 10, refund ignored). Widget ring 'This week 30,00 €'.","Same week, two numbers."),
  o("A","Everyday spending only","Both show 'Spent this week 30,00 €'; week view lists bills separately 'Bills 10,00 €'. Circle both numbers.","Matches Budget; bills shown apart.",True),
  o("B","Everything paid","Both show 'Paid this week 60,00 €' incl. bills, refund netted to 40,00 €.","Shows all money out; differs from Budget's spent.")])
item(A,"Refund: which month it lowers",
 "A refund for last month's purchase lowers this month's Spent but not the category rows, so rows don't add up (20 € vs 100 €). Your choice.",
 ["LOGIC-113","LOGIC-123"],"Budget (category rows)",
 [o("Today","Current app","Budget December: 'Spent 20,00 €'; rows: Groceries 100,00 €, Clothes 0,00 €. (Jacket 80 € bought in November, refunded 3 Dec.)","Total and rows disagree."),
  o("A","Lowers the month it arrives","December: Spent 20,00 €; rows Groceries 100,00 €, Clothes −80,00 € shown as 'refund −80,00 €'. Circle Clothes row.","Rows add up; this month looks cheaper.",True),
  o("B","Lowers the purchase's month","December: Spent 100,00 €, rows add up; November drops to 'Spent 1.120 € (−80 refund in Dec)'. Circle November.","True to the purchase; changes a closed month.")])
item(A,"Shared bills and savings plans",
 "With recurring counted in the limit, a savings plan makes 'Left' jump when it books, and a shared Spotify Family counts at full price. Really broken today (part of the rule is your choice).",
 ["LOGIC-112"],"Home (hero)",
 [o("Today","Current app","Home 15 Dec 'Left to spend 400,00 €'; 21 Dec after the 100 € ETF plan booked 'Left to spend 500,00 €'. Spotify Family 17,99 € counted fully although 4 people pay a part.","Left jumps up after a payment."),
  o("A","Your part only, plans steady","15 and 21 Dec both 'Left 400,00 €'; Budget line 'Recurring 4,50 € Spotify (your part)'. Circle the two numbers.","Steady number, counts only what you pay.",True),
  o("B","Steady plans, full price for shared","Plan fixed as A; Spotify still 17,99 €.","Simpler, but shared bills look bigger.")])
item(A,"Paying back borrowed money",
 "Paying back on + counts as spending and leaves 'Pay back Anna' open; deleting the borrow leaves it too (Free after bills −500 €). Really broken today.",
 ["PROD-205","LOGIC-111"],"+ sheet Spent",
 [o("Today","Current app","+ Spent 'Anna 200,00 €'. Afterwards Budget Spent +200,00 € and Coming up still 'Pay back Anna 500,00 €'.","Paying back is double-counted."),
  o("A","Pay-back switch like lending","+ Spent to Anna shows 'You owe Anna 500,00 € · count this as paying back' (on). After: Coming up 'Pay back Anna 300,00 €', Spent unchanged. Circle the switch.","Same as 'owes you' for lending; part payments work.",True),
  o("B","Only from Coming up","Coming up item 'Pay back Anna 500,00 €' gets [Pay part]; + Spent unchanged.","Less on +, but paying on + stays wrong.")])

A="Cash and backups"
item(A,"Cash count says when it's unsure",
 "Deleting an old cash entry, saving to the bank, or bulk moves change the cash balance but not the bills, silently. Really broken today.",
 ["DATA-008","LOGIC-107","LOGIC-108","RED-106"],"Home (cash bills card)",
 [o("Today","Current app","Home: Bargeld balance 10,00 €, bills card 'Counted 60,00 € · 1×50, 1×10'. No hint.","Count and balance differ by 50 € with no word."),
  o("A","Card asks to check","Cash card: 'Bills don't match by 50,00 € · Check'. Circle the line.","Uses the existing card; nothing guessed silently.",True),
  o("B","Fix quietly by guessing","Card shows 'Counted 10,00 € · I guessed the bills' in grey.","Numbers agree, but may be wrong bills.")])
item(A,"Backups with receipt photos restore",
 "Backups carry every receipt photo, but restore refuses files over 20 MB: after about 40-100 photos a backup can't be restored on a new phone. Preventive.",
 ["SEC-002","DATA-014"],"Settings › Backup & about",
 [o("Today","Current app","Backup row 'Last backup today · 24,3 MB'. New phone, Restore: toast 'This file can't be restored'.","Grows silently past the restore limit."),
  o("A","Restore any size","Backup row 'Last backup today · 24,3 MB · 87 receipts'; restore works. Circle the size line.","Fix in restore; photos stay in one file.",True),
  o("B","Photos in their own file","Two rows: 'Backup 0,9 MB' and 'Receipt photos 23,4 MB · save separately'.","Small backups; two files to keep."),
  o("C","Warn near the limit","Backup row red at 15 MB: 'Backup getting large · photos make it hard to restore'.","Cheapest; doesn't fix the limit.")])

A="Fixes without new choices"
item(A,"Fix the wrong numbers",
 "Wrong amounts on existing screens that will just show the right number. Really broken today: trip end takes another goal's purchase and the partner's spending from the trip goal; year review calls an ETF buy a loss; deleting buy then sale makes 10 ghost shares; export shows buys as money in; Coming up widget ignores date style; partner's buys shown as 'your biggest buy'; favourite price not converted after a currency switch; shares field reads 0.125 as 125.",
 ["RED-101","RED-102","LOGIC-109","LOGIC-115","ARC-006","RED-103","LOGIC-114","LOGIC-120","RED-107","DATA-012","RED-105"],"several (before/after pairs)",
 [o("Today","Current app","Four small frames: Japan trip goal after trip end '300,00 €' (should be 800,00 €); Year review 'Your money went down by 500,00 €'; Stock 'iShares 10 shares · 1.000,00 €' after deleting both trades; Export row 'Buy ETF +100,00 €'.","Each number is wrong today."),
  o("A","Fix all","Same frames with right numbers: Japan trip 800,00 €; 'Your money grew by 0,00 € · 500,00 € moved into shares'; Stock 0 shares; Export 'Buy ETF −100,00 €'. Circle each number.","All corrected.",True),
  o("B","Fix only the really broken ones","Trip, review, ghost shares and export fixed; widget date style, partner biggest buy and favourite price stay.","Less work now; small errors stay.")])
item(A,"Fix the hidden bugs",
 "Behind-the-scenes fixes, nothing to see: budget warning repeats with payday month start; bank switch stored twice; morning auto backup of a damaged file; other apps can trigger 'Mark paid'/'Looks right' (even while locked); Edit many account move leaves the savings part; split silently dropped; fuel payments ('Tankstelle') ignored by bank notifications; one wrong clock freezes the shared budget; moved-out entries come back; damaged locked backup crashes; CSV export formula escaping; widget taps dropped with a draft open; TalkBack gaps.",
 ["ARC-001","ARC-003","ARC-004","SEC-005","ARC-012","ARC-002","LOGIC-110","LOGIC-119","SEC-008","LOGIC-118","SEC-006","DATA-004","DATA-005","SEC-010","SEC-009","UX-018","UX-014"],"list card",
 [o("Today","Current app","A list card titled 'What goes wrong today' with the 13 problems in plain words, each marked 'Really broken' or 'Preventive'.","Nothing visible to choose."),
  o("A","Fix all","Same list, all ticked green.","Everything fixed with tests.",True),
  o("B","Fix only the really broken ones","Only rows marked 'Really broken' ticked; preventive ones left grey.","Less work; risks stay.")])

A="Settings, Help and look"
item(A,"Help knows the new features",
 "Help has no answer for partner sharing, favourites, split, borrowed, month start, export, bank import, Edit many; long-press actions can't be found. Preventive.",
 ["PROD-208","UX-002"],"Settings › Help",
 [o("Today","Current app","Help search 'Partner' → 'No answers found'. Recent list with no hint.","New features are invisible."),
  o("A","New answers + long-press hint","Help search 'Partner' → 'How do I share with my partner?'. Under Recent, once: 'Hold an entry to select several' [Got it]. Circle both.","Finds features; one-time hint.",True),
  o("B","New answers only","Help answers added; no hint under Recent.","Less on screen; Edit many stays hidden.")])
item(A,"Where bank features live",
 "Bank import and reading bank notifications are filed under 'Backup & about'. Your choice (you like many settings, D-03).",
 ["PROD-210","UX-016"],"Settings tab",
 [o("Today","Current app","Settings › Backup & about › Export & import: Export, Import from your bank, Payments from bank app notifications.","Bank features sit with backups."),
  o("A","'From your bank' under Accounts","Settings › Accounts & currency gets section 'From your bank' with Import and Notifications; Export stays in Backup. Circle the section.","Found where accounts are.",True),
  o("B","New top row 'Bank & export'","Settings tab gets an 8th row 'Bank & export'.","Most visible; one more row."),
  o("C","Keep as is","Unchanged.","No change.")])
item(A,"A lighter + sheet",
 "The + sheet grew: favourites row, five extra chips on three lines in German, and 'Refund for a purchase?' on every Received entry (cut with '…'). Preventive.",
 ["PROD-212","UX-011","UX-005"],"+ sheet Spent / Received",
 [o("Today","Current app","+ Received: 'Erstattung für einen Kauf? Auswäh… ›' row always shown. + Spent chips: 'Notiz · Tag · Beleg' / 'Favorit · Immer gleicher Preis' / 'Aufteilen' (3 lines).","Taller sheet, cut text."),
  o("A","Two chip rows, refund row fits","Chips 'Notiz · Tag · Beleg' / 'Favorit · Aufteilen'; 'Same price each time' becomes a small switch under the amount once starred. Received: 'Erstattung zu einem Kauf? Wählen ›' on one line, only when the category isn't Income. Circle both.","Shorter sheet, nothing cut.",True),
  o("B","3×2 chip grid","Equal chips in a 3×2 grid; refund row on two lines 'Refund for a purchase?' / 'Pick it'.","Tidy grid; sheet stays tall.")])
item(A,"German labels fit, buttons equal",
 "Cut-off and wrong German words: 'Einstellungen'/'Backups' instead of your words, Settings summaries ending in '…', '1 Einträge', month-start pills on two lines, recovery-key buttons shrunk, unequal button rows, an empty gap above the Home number. Really broken today (your rules).",
 ["UX-003","UX-006","UX-007","UX-010","UX-013","UX-004","UX-009","UX-019","UX-020","PROD-207"],"Settings tab + dialogs",
 [o("Today","Current app","Settings tab 'Budget · 1.500 € im Monat · mit Wiederkehrend…'; month start pills 'Am 1. des / Monats', 'An einem / Tag', 'Wenn Gehalt / kommt'; recovery key dialog buttons 'Kopieren' 'Als Datei speichern' at 10 sp; bank card 'Überspringen' and 'Hinzufügen' different widths; '1 Einträge'; Home with an empty 16 dp band above 'Left to spend'.","Breaks your text rules."),
  o("A","Short words, one line, equal","'Budget · 1.500 € im Monat'; pills 'Am 1.' · 'Fester Tag' · 'Zahltag'; buttons 'Kopieren' · 'Als Datei' at 14 sp; bank buttons equal and full width; '1 Eintrag'; 'Optionen', 'Sicherungen'; no gap above the Home number. Circle each fix.","Your glossary, nothing cut; a test keeps it so.",True),
  o("B","Allow two lines","Summaries on two lines, month start as a 3-row radio list with full text, buttons stacked full width.","Full wording; taller screens.")])
item(A,"Pure black outlines",
 "In pure black, outlines of unselected pills and dividers are almost invisible (1.3:1). Polish.",
 ["UX-015"],"Budget (pills) in pure black",
 [o("Today","Current app","Pure black screen; unselected pills 'Week · Month · Year' outlines #1E2024, barely visible.","Hard to see what can be tapped."),
  o("A","Soft grey outlines","Outlines #3A3D44 (about 1.9:1). Circle the pills.","Visible, still quiet.",True),
  o("B","Clear grey outlines","Outlines #5A5F69 (about 3:1).","Clearly visible, less 'black'.")])

A="Ideas and questions"
item(A,"Quick log widget with favourites",
 "The Quick log widget offers categories; favourites (name, account, price) could make logging one tap. Your choice (upgrade idea).",
 ["PROD-211","UX-017"],"widget 5x2 Quick log",
 [o("Today","Current app","Quick log 5x2: 8 category tiles 'Lebensmittel', 'Familie & Fr…', 'Tanken', …; tap opens + with the category.","Category first, then typing."),
  o("A","Favourites first","Tiles show starred favourites 'Bäcker 3,50 €', 'Kaffee 2,80 €', 'Tanken', with categories after. Tap with a fixed price books at once and shows 'Logged · Undo'. Circle a price tile.","One tap for repeat buys.",True),
  o("B","Keep categories, fix names","Categories as today, long names on two lines 'Familie &' / 'Freunde'.","Your current pick, nothing cut.")])
item(A,"Number style in other currencies",
 "Your profile says German number style for every currency; the app shows $1,234.50, 1'234.50 CHF, ¥1,235, and 'Rounding 1 €' shows 0,40 € as '0 €'. Your choice.",
 ["LOGIC-122"],"Money (accounts list)",
 [o("Today","Current app","Accounts: 'USD Konto $1,234.50', 'Schweiz 1'234.50 CHF', 'Bargeld 0 €' (really 0,40 €).","Mixed styles; small amount shown as 0."),
  o("A","German style everywhere","'USD Konto 1.234,50 $', 'Schweiz 1.234,50 CHF', 'Bargeld ≈ 0,40 €'. Circle all three.","One style, small amounts never 0.",True),
  o("B","Each currency its own style","As today, but 'Bargeld ≈ 0,40 €'.","Bank-like per currency.")])
item(A,"Play Store or GitHub only",
 "If the app should go to the Play Store, the self-updater, a privacy policy and permission notes are needed. Your choice.",
 ["PROD-209"],"Settings › Backup & about (Updates)",
 [o("Today","Current app","'Update available 1.97 · Install' (from GitHub).","GitHub only."),
  o("A","Stay on GitHub","Unchanged; README updated. Circle 'Install'.","No extra work.",True),
  o("B","Add a Play build","Play build: no Install row, 'Updates come from Google Play'; new 'Privacy' row.","Reach more people; extra build and policy work.")])
item(A,"Phone test before new features",
 "Nothing since mid-December has been tried on a phone; 25 core bugs were found this round. Your choice (process).",
 ["PROD-214","SYN-102"],"checklist screen",
 [o("Today","Current app","Flow: feature merged → next feature. No phone check.","Bugs found by audits, not by use."),
  o("A","One test round now","A 20-minute checklist on the phone (Home, +, cash, partner with two phones, backup restore) after the P0/P1 fixes, before the next feature. Circle the checklist.","Catches what tests can't; one evening.",True),
  o("B","Test after every 5 PRs","Same checklist, every 5 merged PRs.","Regular, lighter.")])

json.dump(I,open(os.path.join(ROOT,"mockups","items-spec.json"),"w"),ensure_ascii=False,indent=1)
print(len(I))
for it in I:
    assert 2<=len(it["options"])-1<=3, it["n"]
    assert sum(1 for x in it["options"] if x.get("rec"))==1, it["n"]
    assert it["options"][0]["key"]=="Today"
    assert len(it["title"].split())<=6, it["title"]
