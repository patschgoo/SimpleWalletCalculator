# A13 — Inventory sweep: + sheet, Money tab, account/goal/cash/recurring sheets

- Agent: A13 (inventory sweep, button by button). Finding prefix: **INV2**.
- Baseline: app/core tree = `9f591de` (audit branch `claude/project-thread-wwnwp5`).
- Scope (all under `app/src/main/java/app/simplewallet/ui/`): `EntrySheet.kt`, `MoneyScreen.kt`, `Sheets.kt`, `SetAside.kt`, `GoalsUi.kt`, `CashPockets.kt`, `RecurringScreen.kt`, `EntriesScreen.kt`, `Calculator.kt`, plus the `WalletViewModel.kt` functions they call (`update`, `remember`, `ask`, `showToast`, `updateRatesNow`, `refreshDay`) and the shared components they use (`Components.kt`: Pill, BigButton, SoftButton, IconButtonBox, RoundIcon, InputField, Segmented, Sheet, ToggleRow; `Currencies.kt`: RateDialog, NoRateNote; `MoneyInUi.kt`: CatPills, MoneyInChips).
- **App runtime = BLOCKED** (no Android SDK). Every UI observation is **from source**. Core behaviour behind 4 findings was run in a scratch copy (see "Tests run").
- German labels: looked up in `ui/Tr.kt` (1 649 entries extracted with a small parser). Every label in scope has a German entry; `GermanTextTest` passes.

## Tests run

- Copy at `/tmp/A13-run/repo` (Android plugins stripped), `:core:test` with the scratch test `A13InventoryTest.kt` added. **223 tests, 0 failures** (219 baseline + 4 scratch).
- Scratch source: `agents/A13_INVENTORY_ENTRY_MONEY_scratch_test.kt.txt` (copy it to `core/src/test/kotlin/app/simplewallet/core/A13InventoryTest.kt`).
- Output lines from the run:
  - `A13 card: gap=50000 booked kind=IN amount=50000 cat=income title=Unlogged money in` (INV2-01)
  - `A13 depot: cash now 48800` (INV2-03: core accepts spending from a depot)
  - `A13 shares: paid=1799 owedToYou=3000 yourPart=0` (INV2-08)
  - `A13 save edit: free after income=100000`. I checked a suspected "editing a Set aside entry skips the cap" problem. The ledger clamps the set-aside part to the balance, so no money is trapped. **No finding** (kept as a passing test).

## Counts

| | n |
|---|---|
| Screens / sheets / pages | 27 |
| Dialogs, panels, menus | 19 |
| Inventory rows (sections 1-7: 203; section 8: 7). A row can group a few alike controls, e.g. keypad keys | 210 |
| Rows whose handler and guards are OK. Some of these still carry a note or point to a finding for another aspect (label, a11y) | 172 |
| Rows that point to a new INV2 finding | 36 |
| Rows that point to an existing finding id | 37 |
| New findings (INV2) | 12 (1 MEDIUM, 11 LOW) |
| Not traced (outside file scope) | `ComingUpAdd` / `ComingUpBody` (ComingUpScreen.kt), `CurrencyListDialog` internals, `TxRowCompact` |

Result legend: **OK** = handler reaches the right function with the right ids/arguments, guards hold, result shown. "OK, note" = minor remark, not worth a finding. An id = see that finding.

---

## (a) Inventory

### 1. + sheet shell (`EntrySheet`, all modes)

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Open / fill form | EntrySheet.kt:214-260 | `vm.refreshDay()`, Form reset per `Entry` | OK. The form is a plain `remember` (not saveable), but MainActivity handles rotation itself (`configChanges` includes orientation), so rotation keeps it. The first frame shows the previous form for one frame (cosmetic) | – |
| Draft save / restore after process death | 262-264, 230; App.kt:251 | `EntryDraft.save/apply` | **INV2-02** (hand-picked currency lost) | – |
| Back gesture / tap on scrim | 266-270; Components.kt:355-358 | New with text: `vm.ask` → close | OK for New. Edit closes silently (INV2-05 note) | Discard what you typed? / Eingetipptes verwerfen? · Discard / Verwerfen |
| Close (X) | 346-349 | same as above | OK, 48 dp, labelled | Close / Schließen |
| Kind switch Spent·Received·Move·Lent | 338-341 | `f.kind` | OK. role Tab + selected. Lent only for New. Four labels scale down to fit 268 dp | Spent / Ausgabe · Received / Erhalten · Move / Umbuchen · Lent / Verliehen |
| Amount area (tap) | 391 | `f.keypad = true` | OK | – |
| Currency sign tap | 398-402, 405 | `f.pickCurrency` | OK, touch48, label | Change currency / Währung ändern |
| Currency sign long-press | 404, 500-503 | `vm.update(plusStart = FIXED)` | OK (New only; toast with Undo) | Pick the currency new entries start in / – |
| Locked sign tap | 406 | `vm.showToast(lockWhy)` | OK | "%1$s only holds %2$s" etc. |
| Currency chips + More… | 510-516 | `pickCur` 495-504, `CurrencyListDialog` | OK | More… / Mehr… |
| "Back to shown (EUR)" link | 518-527 | `vm.update(plusStart = SHOWN)` | Logic OK. Tap target about 30 dp: **INV2-10** | Back to shown (%1$s) / Zurück zur Anzeigewährung (%1$s) |
| Old-rate dialog: Get today's | 537-544 | `vm.updateRatesNow(code)` | OK. Toast when offline; the dialog has already closed | Get today's / Heutigen laden |
| Old-rate dialog: Keep mine / dismiss | 545-549, 538 | `vm.remember { Ops.setRate }` | OK | Keep mine / Meinen behalten |
| Rate summary row (tap) | 557-569 | `rateOpen` | OK | change·done / ändern·fertig |
| Rate number (InlineNumber) | 574 | `f.rate` (digits , .) | OK, labelled | Rate, e.g. 1,08 / Kurs, z. B. 1,08 |
| Flip rate ⇄ | 578 | inverts `f.rate`, `f.flip` | Logic OK. 40 dp without touch48: **INV2-10** | Flip rate / Kurs umdrehen |
| Today's rate ↻ | 580-582 | `vm.updateRatesNow` | Logic OK. 40 dp: **INV2-10** | Today's rate / Heutiger Kurs |
| Bank charged / credited field | 591-602 | `f.bank` → `convert` 169-170 | OK (rate worked out; fee not added) | Bank charged / Bank hat abgebucht |
| No-rate note: Type rate · Get live rate | 604-605; Currencies.kt:175-184 | `RateDialog`, `updateRatesNow` | OK | Type rate / Kurs eingeben · Get live rate / Aktuellen Kurs holen |
| RateDialog (from note) Save / Cancel / ⇄ / Get today's / Keep my rate | Currencies.kt:143-171 | `vm.remember { Ops.setRate }` | OK. "Get today's rate" feedback is hidden: **INV2-11** | Save / Speichern … |
| Move: "Arrives ≈ … change" / Arrived field | 621-640 | `arrivedFx` 178-185 | OK | Arrived in %1$s / Angekommen auf %1$s |
| Shown-currency flip pill | 643-651 | local `flipView` | OK, labelled | Flip rate |
| What-for / Who? / Note field | 661-676 | `Recognition.guess`, `guessReceived` | OK (sentence-case keyboard; Lent needs a name) | What for? e.g. Lidl, Amazon / Wofür? z. B. Lidl, Amazon · Who? e.g. Hans / Wer? z. B. Hans |
| Category row (Spent) | 678-710 | `CategoryPicker` 1151-1190 | OK, labelled "Category: X, tap to change" | Change / Ändern |
| Category picker cells / More… (n off) | 1155-1187 | `onPick` | OK. Cells have no selected state for TalkBack (folded into INV2-10) | More… (%1$s off) / Mehr… (%1$s aus) |
| Refund chip (Received) | 719-741 | refund-only picker (`backOk`) | OK | Refund · lowers spending in %1$s / Erstattung · senkt Ausgaben für %1$s |
| Received category chips | 742-750; MoneyInUi.kt:36-66 | `f.setInCat` | OK (Pill: role + selected) | – |
| Summary row "From X · today" → Account and date panel | 756-765, 848-852 | AccountPills, DateRow, Done | OK. A depot as default account is hidden here: **INV2-03** | Account and date / Konto und Datum · Done / Fertig |
| Date pills Today·Yesterday·Other day·Later, no date | 768-771; Sheets.kt:85-98 | `f.date`, `f.noDate`, `DatePickDialog` 60-77 | OK ("Later" only for new Spent/Received) | Today / Heute · Yesterday / Gestern · Other day / Anderer Tag · Later, no date / Ohne Datum |
| From / To account pills | 774-781 | `f.acct`, `f.to` | OK. Archived ones shown only if already picked. Depot hidden for Spent/Lent: **INV2-03** | From / Von · To / Nach |
| "Make it recurring →" link | 784-793 | `ui.recurringForm = RecurringForm.new(...)` | Hands a foreign amount over as euros: **INV2-02** | Comes every month, like a paycheck? Make it recurring → / Kommt jeden Monat, wie Gehalt? Als wiederkehrend anlegen → |
| Savings split: None·10·25·50 %·Last | 824-832 | `f.save`, `f.saveTo` | OK. "Last: X" is not masked: **INV2-04** | None / Nichts · Last: %1$s / Zuletzt: %1$s |
| Split amount field / Into pills | 833-834 | `Ops.saveTargets/saveTargetFor` | OK (amount capped at income) | Or type an amount / Oder Betrag eingeben · Into / Auf |
| More options… row → panel | 840-857 | `moreOpen` | OK | More options… / Weitere Optionen… |
| Edit: Hide from lists / Unhide | 862-865 | `Ops.toggleHidden` | OK. Closes without saving other edits (INV2-05 note) | Hide from lists / Ausblenden · Unhide / Einblenden |
| Edit: Delete | 866-871 | `vm.ask` → `Ops.deleteTx` | **INV2-09** (doesn't say what else goes); Undo exists | Delete / Löschen · Delete this entry? / Diesen Eintrag löschen? |
| Hide number pad row | 879-882 | `f.keypad=false` | OK. 40 dp: INV2-10 | Hide number pad to see all options / Ziffernblock ausblenden: alle Optionen |
| Show number pad | 883 | `f.keypad=true` | OK | Show number pad / Ziffernblock zeigen |
| Keypad 0-9 , ⌫ | 885-905 | `Money.press` | OK, labelled. 7 whole digits (**RED-07**). Keys about 40 dp tall when the screen is under 720 dp high (INV2-10) | Delete digit / Ziffer löschen |
| ± Plus / minus | 416-419 | `Money.press('-')` | OK (Correct balance, edit of ADJ/SAVE) | ± Plus / Minus |
| Main button label/enable | 908-966 | `save()` 974-1092 | per mode below | see below |

### 2. + sheet: what each mode saves

| Mode / element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| New Spent (today/past) | 1059-1086 | `Ops.addTx` + `Ops.learn` | OK. Undo, toast | Add −%1$s / −%1$s hinzufügen |
| New Received | 1071-1086 | `Ops.receive(tx, save, saveTo)` | OK. Refund label shows category. **PROD-103** (doesn't close an owed item) | Add +%1$s / +%1$s hinzufügen · Add refund +%1$s / Erstattung +%1$s hinzufügen |
| New Move | 1066-1068 | `Ops.addTx(MOVE)` | OK. Same account → disabled with reason | Move %1$s / %1$s umbuchen · Pick two different accounts / Wähle zwei verschiedene Konten |
| New Lent | 1024-1025 | `Ops.lend` | OK. Needs a name | Lend %1$s / %1$s verleihen · Type who you lent it to / Wem hast du es geliehen? |
| New Spent later / no date | 1051-1057 | `Ops.addPlanned(name, amt, acct, day, cat)` | OK. Note: a hand-picked category is not learned on this path | Add to Coming up · / Vormerken · |
| New Received later / no date | 1051-1057 | `Ops.addOwed(..., refundCat=inCat)` | OK. **LOGIC-019** (dated expected money missing from Budget) | same |
| New in another currency | 1008-1022, 166-175 | `convert`, `Ops.setRate` remembered | OK. Needs a rate first | Needs a rate first / Erst einen Kurs festlegen |
| Edit (Spent/Received/Move/others) | 1027-1050 | `Ops.updateTx`, `followReceivedPart`, lend → owed sync, `learn` | OK. Move edit with From = To: **INV2-06**. **CODE-14** (size) | Save changes / Änderungen speichern |
| Edit of a future-dated entry | 965, 971 | stays an entry | OK (note explains) | Counts on %1$s… |
| Correct balance: amount + hint | 316, 365-366, 921 | `Ops.balanceGap` | Bank OK. Card: **INV2-01**. Amounts not masked: **INV2-04** | Set to %1$s / Auf %1$s setzen · Type the real balance / Gib den echten Kontostand ein |
| Correct balance: In the app / Your bank card | 423-442 | display | OK (goal money "Includes X set aside for goals"). **INV2-04** | In the app / In der App · Your bank / Deine Bank |
| Gap choices Spent it/Got money · Just correct it | 456, 475; GapChoice 1132-1148 | `f.gapEntry` → `Ops.correctBalance` 200-210 | OK. Radio semantics. UI fallback category = core fallback | Spent it / Ausgegeben · Got money / Geld bekommen · Just correct it / Nur korrigieren |
| Gap category chips + More… | 457-474 | `f.gapCat` | OK (sign flip resets it, 319) | More… / Mehr… |
| Set aside in / Release in X | 367, 922, 993-998 | `Ops.asideRoom`, `Ops.putAside` | **UX-002**, **UX-003**. Hint not masked: **INV2-04** | Set aside %1$s / %1$s zurücklegen · Release %1$s / %1$s freigeben |
| Monthly budget: Spend up to / Keep at least | 383-390, 999-1001 | settings | OK (amount > 0) | Spend up to / Höchstens ausgeben · Keep at least / Mindestens behalten |
| Category limit | 380, 912, 927, 1002-1004 | category `limitCents` | Empty amount gives a disabled "No limit": **INV2-06** | Set limit to %1$s / Limit auf %1$s setzen · No limit / Kein Limit |
| Pay off card | 253-257, 379, 925, 1005 | `Ops.payCard(card, amt, today)` | OK (prefilled with what is owed; not capped, hint shows it) | Pay off %1$s / %1$s abbezahlen |
| Monthly savings goal (`Entry.Goal`) | 252, 327, 926, 1006 | – | Unreachable: **CODE-07** | – |

### 3. Money tab (`MoneyScreen.kt`)

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Accounts · Goals · Coming up | 61-64 | `rememberView(MONEY)` | OK (fitLabels, role Tab) | Accounts / Konten · Goals / Ziele · Coming up / Demnächst |
| Trip pill (net worth card) | 74, 379-384 | `vm.ask` → `Ops.setTravel(true)` | OK | Trip / Reise · Start trip / Reise starten |
| Net worth tiles / bars | 76-116 | display | **UX-005**, **PROD-106** (words) | Savings / … |
| Accounts › Manage | 129 | `ui.page = ACCOUNTS` | OK | Manage / Verwalten |
| Account row | 132-148 | `ui.accountOpen` | OK (archived hidden; lock icon hidden in travel mode) | – |
| + Cash in another currency → currency list | 119-128, 150-153 | `Ops.addAccount(CASH, code)` + `updateRatesNow` → `RateDialog` | OK, note: a second "Cash $" can be added | + Cash in another currency / + Bargeld in anderer Währung |
| Money in rows | 166-177 | `ui.recurringOpen` | OK | – |
| + Add (more) money in | 178-182 | `RecurringForm.new(...income)` | OK | + Add money in / + Einnahme hinzufügen |
| Recurring card | 186-200 | `openRecurring` | OK | Recurring / Wiederkehrend |
| Coming up header + list | 216-217 | `ComingUpAdd`, `ComingUpBody` (ComingUpScreen.kt) | Not traced (other file). **UX-006** (listed twice) | – |
| Planned + Add | 223 | `ItemForm.new(default)` | OK | + Add / + Hinzufügen |
| Planned row text | 244, 342 | `ItemForm.edit(pl)` | Paid item editable: **INV2-07** | – |
| Planned Paid / Undo | 238-243 | `Ops.payPlanned(today)` / `unpayPlanned` | OK, toast + Undo | Paid / Bezahlt · Undo / Rückgängig |
| Eye (hide) per row | 239, 282, 336-340 | `Ops.toggleHidden` | OK, 48 dp, labelled | Hide %1$s / %1$s ausblenden |
| "n hidden · Show" | 313-318 | `ui.showHidden` | OK | – |
| Show money owed to you (n) | 253-255 | `ui.owedPeek` | OK | Show money owed to you (%1$s) / „Schuldet dir“ zeigen (%1$s) |
| Owed + Add | 259 | `ItemForm.new(...owed=true)` | OK | + Add / + Hinzufügen |
| Owed Got it / Undo | 281-286 | `Ops.settleOwed(today)` / `unsettleOwed` | OK | btn.gotit / Erhalten |
| Owed row text | 287 | `ItemForm.edit(o)` | Settled item editable: **INV2-07** | – |
| Tick style circle | 348-356 | `onButton` | OK, 48 dp, labelled | – |
| Travel card off row | 393-399 | `askStartTrip` | OK | Start trip › / Reise starten › |
| Travel card top row (end trip) | 404-411, 536-545 | `vm.ask` → `Ops.setTravel(false)` | OK. Switch announces no state: **UX-008** | End trip / Reise beenden |
| Trip budget toggle | 419-421 | settings `tripBudgetOn` | OK (ToggleRow semantics) | Trip budget / Reisebudget |
| Trip budget field + Set | 422-432 | `Ops.setTripBudget` | OK, note: bad input ignored silently | Set / Setzen |
| Trip currency pills / More… | 440-466 | `setTrip` → `applyTrip` or NoRateDialog | OK (budget converted) | Trip currency / Reisewährung |
| NoRateDialog Later · Type it in · Load online | 468-483, 505-525 | toast + Open, `RateDialog`, `updateRatesNow` | OK. Settings path text: **PROD-111** | Later / Später · Type it in / Selbst eintragen · Load online / Online laden |
| Currency calculator row | 484-488 | `ui.page = CALC` | OK, 48 dp | Currency calculator / Währungsrechner |

### 4. Money › Goals (`GoalsUi.kt`)

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| + New goal / empty card | 72-76 | `GoalDialog(null)` | OK | + New goal / + Neues Ziel |
| Goal row (tap) | 124 | `GoalDialog(g)` | Stale goal object: **CODE-01** | – |
| + Set aside | 157 | `GoalMoneyDialog(putIn)` | Dead end when no source exists: **INV2-12** | + Set aside / + Zurücklegen |
| Keep | 158-161 | `Goals.keep` | OK. **LOGIC-009**, **LOGIC-008** (cash) | Keep / Behalten |
| Spent | 162, 476-498 | `Goals.spend` | **LOGIC-020**, **RED-03** | Spent / Ausgegeben |
| Finish | 163 | `Goals.finish` | OK | Finish / Abschließen |
| Done goals Show/Hide | 86 | local | OK | Show / Anzeigen · Hide / Ausblenden |
| Done: Back | 98 | `Goals.finish(false)` | OK, note: no toast/Undo | Back / Zurück |
| Done: Delete | 99 | `vm.ask` → `Goals.delete` | OK. **LOGIC-012** | Delete / Löschen |
| Goal form: Name, Target | 224-227 | local | OK (target in the account's currency for a savings-account goal) | Name, e.g. Japan trip / … · Target amount |
| By (optional): Pick a date / ✕ | 229-233, 323 | `DatePickDialog` | OK. "✕" is read as a symbol: **INV2-10** | By (optional) / Bis (optional) |
| How it fills (3 choices) | 237-241, 505-521 | `mode` | OK (radio semantics). **UX-013** copy | Something to buy / Etwas kaufen · Savings account / Sparkonto · Every month / Jeden Monat |
| Savings-account pills | 242-247 | `acct` | OK | – |
| Keep it set aside in | 248-259 | `macct` | Cash allowed: **LOGIC-008**, **ARC-07** | Keep it set aside in / Zurückgelegt lassen auf |
| Keep it set aside when full | 260-269 | `autoKeepSet` | **UX-008** (no state), **UX-013** | Keep it set aside when it's full / Zurückgelegt lassen, wenn voll |
| On payday amount / When this arrives / From | 271-289 | `Goals.setPayday` | OK | On payday, set aside / Am Zahltag zurücklegen · Any income / Jedes Einkommen · Where it arrives / Wo es ankommt |
| Colour swatches | 291-295 | local | **UX-008** (32 dp, unlabeled), **UX-007** | – |
| Save | 297-313 | `Goals.add` / `Goals.update` + `setPayday` | **CODE-01**. Note: no toast/Undo for create/edit | Save / Speichern |
| Release (in edit form) | 314-318 | `GoalMoneyDialog(putIn=false)` | **UX-001** | Release / Freigeben |
| Delete | 319 | `vm.ask` → `Goals.delete` | OK | Delete / Löschen |
| Outside tap / back | 180-190 | `onClose` | Typed goal lost without asking: **INV2-05** | – |
| Set aside dialog: Amount | 393 | local | OK | Amount / Betrag |
| Source rows + Max | 397-411, 345-363 | `Goals.maxPutIn` | OK (radio semantics; Max touch48). **RED-01** (card debt) | Max %1$s / Max. %1$s · Already in %1$s / Schon auf %1$s |
| Cap note | 419-433 | display | OK | – |
| Set aside X | 434-440 | `Goals.putIn(other)` | OK, toast + Undo | Set aside %1$s / %1$s zurücklegen |
| Release dialog: To pills / Stays in the account | 442-454 | `other` | OK | Stays in the account / Bleibt auf dem Konto |
| "Only X possible · use X" | 457-462 | sets amount | OK. Text link with no role (INV2-10) | Only %1$s possible · use %1$s / Nur %1$s möglich · %1$s nehmen |
| Release button | 463-468 | `Goals.takeOut` | OK | Release / Freigeben |
| Spent dialog: category pills | 486-490 | `cat` | OK, note: lists switched-off categories too (+ hides them) | Category / Kategorie |

### 5. Account sheet, Set aside part, cash pockets

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Account sheet close / back | Sheets.kt:387, 394 | `ui.accountOpen=null` | OK | Close |
| See entries | 402 | `ui.showEntries(account)` | OK | See entries / Einträge ansehen |
| No-rate note | 403 | `RateDialog` | OK | – |
| Card: Paid from pills | 413-415 | `Ops.updateAccount(payFromId)` | OK (no toast) | Paid from / Zahlkonto |
| Card: Pay off card | 416 | `Entry.PayCard` | OK (disabled when nothing is owed or no payer) | Pay off card / Karte abbezahlen |
| Card: pay day pills Off·1·5·…·28 | 417-424 | `Ops.setPayDay` | OK | Off / Aus · On the %1$s / Am %1$s |
| Depot: Cash in depot row | 435-441 | `Entry.SetBalance` | OK (no gap question for a depot) | Cash in depot / Guthaben im Depot |
| Depot: stock row / + Add a stock | 451-464 | `StockForm` | OK | + Add a stock / + Aktie hinzufügen |
| Everyday · Savings | SetAside.kt:51-54 | `Saving.setSavings` | OK, toast + Undo | acct.everyday / Alltagskonto · acct.savings / Sparkonto |
| Free to spend / Set aside figures | SetAside.kt:66-84 | UI maths | **CODE-09**, **ARC-12**, **RED-01** | Free to spend / Frei zum Ausgeben · Set aside / Zurücklegen (**UX-004**) |
| Goal row in account | SetAside.kt:85-108 | `GoalSetAsideDialog(g, a.id)` | OK. Release not here: **UX-001** | – |
| + Name a part (new goal) | SetAside.kt:109-114, 123-124 | `NewGoalDialog` → `onCreated` → `GoalSetAsideDialog` | OK (id `g{nextId}` matches `Goals.add`). **UX-013** | + Name a part (new goal) / + Teil benennen (neues Ziel) |
| Set aside / Release | SetAside.kt:115-121 | `Entry.Aside(a.id, takeOut)` | **UX-002**, **UX-003** | Set aside / Zurücklegen · Release / Freigeben |
| Correct balance | Sheets.kt:473 | `Entry.SetBalance` | Bank OK. Card: **INV2-01** | Correct balance / Stand anpassen |
| Move money | 474 | `Entry.New(MOVE, a.id, first other)` | OK | Move money / Umbuchen |
| Archive account | 477-486 | `Ops.setArchived` | OK (only when `canArchive`; Undo). **RED-02** | Archive account / Konto archivieren |
| Show on Home | 489-491 | `Ops.updateAccount(showOnHome)` | OK (ToggleRow role Switch + state) | Show on Home / Auf Start zeigen |
| Currency row → dialog | 492-511 | `Ops.updateAccount(currency)` + `RateDialog` | OK (empty accounts only, else toast) | Currency / Währung |
| Fee on other currencies → dialog Save/Cancel | 500-531 | `Ops.updateAccount(feePercent)` | OK, note: a value outside 0-20 is ignored without a message | Fee on other currencies / Gebühr bei Fremdwährung |
| Cash: This cash is for Spending·Savings·Both | CashPockets.kt:89-93 | `Cash.setUse` | OK. **PROD-106** (words) | This cash is for / Dieses Bargeld ist für · Spending / Ausgaben · cash.savings / Ersparnis · Both / Beides |
| Keep my last count | 101-103 | `Cash.setKeepCount` | OK | Keep my last count / Letzte Zählung merken |
| Count my cash / Adjust row | 104-118 | `counting=true` | OK | Count my cash / Bargeld zählen · Adjust / Anpassen |
| Counting: Done | 123 | discards the count | **INV2-05** | Done / Fertig |
| Pocket cards | 145-159 | `pocketSaved` | OK, note: no selected state | To spend / Set aside |
| Bills · Coins | 168-171 | `rememberView(CASH)` | OK | Bills / Scheine · Coins / Münzen |
| Piece − / + | 175-180, 280-282 | local counts | OK (40 dp + touch48, labelled "One less/One more"). **PROD-110** | One less / Eins weniger · One more / Eins mehr |
| Save count | 193-200 | `Cash.setCounts` or difference dialog | OK | Save count · cash is %1$s / Speichern · Bargeld %1$s |
| Difference dialog: category, Spent/Received it · Counted wrong · Go back | 201-230 | `Cash.saveCount(asEntry, cat)` | OK (three equal buttons wrap). **ARC-07** | Spent it / Ausgegeben · Counted wrong / Verzählt · Go back / Zurück |
| Move between pockets / ⇄ Other way / pieces / Cancel / Move | 231-260 | `Cash.move` | OK (only what's there) | Move between pockets / Zwischen Fächern verschieben · Move (button) / Verschieben |

### 6. Planned / owed form, stock form, Accounts page (`Sheets.kt`)

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| I'll pay · I'll get money | 140 | `owed` | OK (new only) | I'll pay / Ich zahle · I'll get money / Ich bekomme Geld |
| Name / Amount / Note fields | 141-144 | local | OK (amount filtered). **ADD-06** | Amount in %1$s / … |
| From / To pills | 143 | `accountId` (no depot) | Default depot: **INV2-03** | From / Von |
| Category row (planned) | 145, 219-229 | `plannedCategory` | OK ("None" = bill) | Category (optional) |
| No date / Pick a date | 146-150, 206 | `DatePickDialog` | OK | No date / Kein Datum · Pick a date / Datum wählen |
| Add / Save | 151-157 | `saveItem` → `Ops.addOwed/addPlanned`/map | OK. Editing a done item: **INV2-07**. **ADD-01** (DE cut) | Add planned payment / Geplante Zahlung hinzufügen · Add money owed / Geschuldetes Geld hinzufügen |
| Mark as paid / received (X) | 158-178 | `saveItem` + `payPlanned/settleOwed` | OK (edits saved first) | Mark as paid (%1$s) / Bezahlt (%1$s) |
| Got part of it? + Add part | 179-193 | `Ops.settleOwed(part)` | OK (part < left) | Got part of it? %1$s / Teilbetrag? %1$s · Add part / Buchen |
| Delete | 195-204 | `vm.ask` → `deleteOwed/deletePlanned` | OK (lent case explained) | Delete / Löschen |
| Back / scrim | 136 | `itemForm=null` | Typed form lost without asking: **INV2-05** | – |
| Stock: Name + search hits | 293-326 | `vm.searchStocks` (400 ms debounce) | OK | Name, e.g. Microsoft |
| Stock: linked symbol Change | 327-330 | unlink | OK, note: about 30 dp target | Change / Ändern |
| Stock: Shares / Price | 331-332 | local | OK | – |
| Stock: Pull current price | 333-347 | `vm.pullPrice` | OK (busy state) | Pull current price / Aktuellen Kurs laden |
| Stock: Save / Remove stock | 348-372 | `Ops.upsertStock`, `StockPrices.schedule`; `vm.ask` → `Ops.deleteStock` | OK | Save · Remove stock / Aktie entfernen |
| Accounts page: Back | 552 | `ui.page=null` | OK | Back / Zurück |
| Account row → rename area | 559-595 | `renaming` | OK | – |
| Cancel / Save name | 562-569 | `Ops.updateAccount(name)` | OK, note: a blank name is ignored without a message | Save name / Name speichern |
| Make default | 571-573 | `settings.defaultAccountId` | **INV2-03** (any kind, also a depot) | Make default / Als Standard |
| Archive / Remove | 574-579 | `Ops.setArchived` / `vm.ask` → `Ops.deleteAccount` | OK (mutually exclusive, so at most 2 per row) | Archive / Archivieren · Remove / Entfernen |
| Up / Down arrows | 589-593 | `Ops.moveAccount` | OK (touch48, labelled) | Move %1$s up |
| Archived: Bring back | 613 | `Ops.setArchived(false)` | OK | Bring back / Zurückholen |
| Add account: name, kind, balance, currency, Add | 619-651 | `Ops.addAccount` + opening | OK, note: a currency without a rate isn't prompted (the Money tab cash flow is). The account sheet then shows the no-rate note | Add account / Konto hinzufügen |

### 7. Recurring, Entries, Calculator

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Recurring page: Back / + Add | RecurringScreen.kt:66 | `RecurringForm.new` | OK | + Add / + Hinzufügen |
| Month · Year | 96, 109 | `rememberView(REC_TOTAL)` | OK | Month / Monat · Year / Jahr |
| Sort Next payment · Price | 158-162 | `rememberView(REC_SORT)` | OK | Next payment / Nächste Zahlung · Price / Preis |
| Recurring card | 163-191 | `ui.recurringOpen` | OK | – |
| + Add a payment or money in | 192-196 | `RecurringForm.new` | OK, 48 dp | + Add a payment or money in / + Zahlung oder Einnahme hinzufügen |
| Detail: Close | 218 | – | OK | Close |
| Detail: Resume now (paused row) | 223-230 | `Ops.resumeRecurring` | OK, note: duplicates the Resume button below | Resume now / Jetzt fortsetzen |
| Detail: Ask me first | 257-263 | `AskFirst.setAsk` | OK. **ARC-10** | Ask me first / Erst nachfragen |
| Detail: Skip next | 267-269 | `Ops.skipNext` | OK, Undo | rec.skip / Nächste auslassen |
| Detail: Pause → 1/2/3/6/12 months / Cancel | 271-289 | `Ops.pauseRecurring` | OK. **CODE-03**, **LOGIC-016** | rec.pause / Pausieren |
| Detail: Resume | 270 | `Ops.resumeRecurring` | OK | Resume / Fortsetzen |
| Detail: End | 291-296 | `vm.ask` → `Ops.deleteRecurring` | OK | rec.endYes / Beenden |
| Detail: Edit | 297-299 | `RecurringForm.edit` | OK | Edit / Bearbeiten |
| Form: Payment · Money in / Recurring · One time | 353-354 | local | OK | Payment / Zahlung · Money in / Geld rein · One time / Einmalig |
| Form: Name / Amount / currency pill → Billed in | 355-362, 515-520 | `CurrencyListDialog`, `RateDialog` | OK | Billed in / Abgerechnet in |
| Form: Every − / + , Week·Month·Year | 373-381 | 1..99 | OK | Every / Alle |
| Form: date pill | 382-385, 522 | `DatePickDialog` | OK | Next / Started |
| Form: account pills | 386 | `acct` (no depot) | Default depot: **INV2-03** | Into / From |
| Form: To savings each time + target pills | 387-409 | `Ops.saveTargetFor` | OK (explains when nothing can be saved) | To savings each time (optional) |
| Form: Into goals when it arrives (per goal) | 410-422, 305-315 | `applyGoalPay` (id `r{nextId}` matches `addRecurring`) | OK | Into goals when it arrives |
| Form: Category row | 423-424 | `recurringCategory` | OK | – |
| Form: Shared with rows / remove / + Share | 425-444, 556-558 | `shareList` | Parts above the total accepted: **INV2-08** | + Share with someone / + Mit jemandem teilen · Their part / Ihr Anteil |
| Form: Colour / Note | 445-462 | local | OK (48 dp tall swatches; unlabeled, **UX-008** family) | Colour / Farbe |
| Form: Ask me first | 463-465 | `f.ask` | OK | Ask me first |
| Form: Save / Add | 466-508 | `addPlanned` / `addRecurring + processRecurring` / `updateRecurring` | OK (past dates not booked again; waiting item kept). **ADD-01** | Add recurring money in / Wiederkehrende Einnahme hinzufügen |
| Form: back / scrim | 348 | `recurringForm=null` | **INV2-05** | – |
| Entries page: Back | EntriesScreen.kt:56 | `ui.page=null` | OK | Back |
| Entries: row | 73 | `Entry.Edit` (not GOAL) | **UX-011** | – |
| Entries: empty state / count | 57-64 | display | OK (future-dated entries left out; shown in Coming up) | No entries here yet. / Hier gibt es noch keine Einträge. |
| Calculator: Back | Calculator.kt:74 | – | OK | Back |
| Calculator: From / To currency | 77, 83, 150-160 | `setCur` + `updateRatesNow` → `RateDialog` | OK | Price in / Preis in · Show in / Anzeigen in |
| Calculator: swap ⇄ | 78-82 | `setCur(to, from)`, keeps value | Logic OK. Label "⇄": **INV2-10** | – |
| Calculator: Price list toggle / rows | 104-125 | settings `calcList`, input | OK, 48 dp | Price list / Preisliste |
| Calculator: keypad / Clear | 127-146 | `Money.press` | OK. **RED-07** | Clear / Löschen |
| Calculator: no-rate note | 102 | `RateDialog` | OK | – |

### 8. WalletViewModel functions used by these screens

| Function | file:line | Result |
|---|---|---|
| `update(message, change)` | WalletViewModel.kt:505-516 | OK. Undo restores the snapshot. An older Undo is withdrawn. A no-op change still shows the message without Undo (accurate in every call site checked) |
| `remember(change)` | 536-541 | OK (no message; withdraws an older Undo) |
| `ask(...)` | 91 | OK. Rendered as an AlertDialog window (App.kt:356-366), so it shows above Dialog-based forms |
| `showToast` / ToastBar | 543-551; App.kt:466-492 | In-layout bar. Hidden under Dialog windows: **INV2-11** |
| `updateRatesNow` | 255-272 | OK (offline toast; `onDone(null)`) |
| `refreshDay` | 379-394 | OK (runs on every + open; synchronous) |
| Save path | 461-496 | **PERF-2** (queued write) not re-checked here |

---

## (b) Connections: the same action from every entry point

- **Set aside.** There are four entry points:
  - the account sheet (`Entry.Aside` → `Ops.asideRoom` cap)
  - the goal row and the account goal row (`GoalMoneyDialog` → `Goals.maxPutIn` / `canGive`)
  - + Received split (`Ops.receive`, capped at the income only)
  - the month wrap-up (**PROD-108**)

  The two cap formulas give the same "free" number (`bal − min(saved, bal) − goalIn`). Neither subtracts card debt (**RED-01**). The account sheet caps silently (**UX-003**), while the goal dialog says why. Already reported as **UX-001 / UX-003**.
- **Release.** The account sheet releases only the plain part (**UX-002**). Goal release is only in the goal form (**UX-001**).
- **Correct balance.** It comes from the account sheet (all kinds) and from the depot cash row. The bank and depot paths are fine. The card path is a trap (**INV2-01**).
- **New planned payment.** There are three ways in:
  - + with a later date or no date (`Ops.addPlanned`, category from the chip)
  - Money › Coming up "+ Add" (ItemForm, guessed category)
  - Recurring form "One time" (`Ops.addPlanned`, guessed or picked category)

  All three reach the same core call. Only the + path has foreign-currency text in the name. Consistent enough.
- **Start/End trip.** The Trip pill, the Travel card off-row and the Travel card on-row all go through `askStartTrip` / `askEndTrip`. Consistent.
- **Discarding typed input.** Only the + sheet asks (**INV2-05**).

## (c) Findings (new)

### INV2-01 · MEDIUM · DESIGN_ISSUE · conf HIGH (mechanics), MEDIUM (how often)
**Correct balance on a credit card: typing what you owe as a positive number books twice that amount as income.**
- **Where.** `Sheets.kt:414` (card sheet: "You owe %1$s on this card", positive). `Sheets.kt:473` (Correct balance offered for cards). `EntrySheet.kt:366` (hint "Use ± for an overdrawn account"). `EntrySheet.kt:249` (`gapEntry = true` by default). `Ops.kt:183-210` (`balanceGap`, `correctBalance`; `asksAboutGap` is true for cards).
- **Evidence.** Scratch test `cardCorrectBalanceWithPositiveOwedBooksDoubleAsIncome`: a card that owes 250 € with 250 typed gives gap = +500 €. With the default answer "Got money", it books `IN 500 €, category income, "Unlogged money in"` and the card shows +250 €.
- **Problem.** Card statements and this app's own card sheet show the debt as a positive amount. The sheet asks for a signed balance, and its hint speaks of an "overdrawn account". A user who types the statement figure gets fake income (budget and income numbers wrong) and a card that seems to have credit. The "Your bank: 500 € more" line is a warning, but the pre-selected answer saves it. Undo exists.
- **Recommendation.** Simplest: for `AccountKind.CARD`, label the amount "Owed now" and negate it before `balanceGap`, as `AccountsScreen` already does for new cards (`Sheets.kt:642`). Alternative: when a card's typed value has the opposite sign of its balance, ask "Did you mean −250 €?".
- **Verification.** Rerun the scratch test. After the fix, typing 250 on a card owing 250 gives gap 0.

### INV2-02 · LOW · DEFECT · conf MEDIUM
**The + sheet's hand-picked currency is lost in two handovers: draft restore and "Make it recurring →".**
- **Where.** `EntrySheet.kt:225-230` (`autoCur` then `EntryDraft.apply`). `EntrySheet.kt:286` (`LaunchedEffect(f.acct, f.to, f.kind) { autoCur }`). `EntrySheet.kt:197-205` (`autoCur` resets `foreign` unless `manual`). `EntrySheet.kt:73-91` (the draft doesn't store `manual`/`autoSet`). `EntrySheet.kt:787-788` (`amount = f.amount` handed to `RecurringForm`). `RecurringScreen.kt:357, 497` (income has no currency).
- **Evidence (from source).**
  - After a restore, `manual` is false. The next `autoCur` run (keys change from the defaults to the draft's account/kind, or on first composition) sets `foreign` back to the start currency and clears `rate`. "25" typed in $ comes back as "25 €".
  - "Make it recurring →" copies the raw typed number into a money-in form that is always in the main currency.
- **Problem.** A wrong amount gets booked if the user doesn't notice the symbol change. Both paths are rare: Android must have killed the app mid-entry, or someone types a foreign income.
- **Recommendation.** Store `manual` in the draft and apply the draft after `autoCur` with `manual = foreign != null`. For the recurring handover, pass the converted main amount `mainAmount(e, d)`, or keep the + sheet open when a foreign currency is picked.
- **Verification.** Device test: type $25, kill the process, reopen, and check that the sheet still shows $.

### INV2-03 · LOW · DEFECT · conf HIGH
**A depot can be made the default account. +, planned and recurring forms then start on an account their pickers hide, and spending is booked from the depot's cash.**
- **Where.** `Sheets.kt:571-573` (Make default has no kind check). `Ops.kt:588-590` (`setArchived` deliberately skips depots when choosing a new default). `EntrySheet.kt:217-222, 774` (`usable` hides depots for Spent/Lent, but `f.acct = defaultAccountId`). `Sheets.kt:143`, `RecurringScreen.kt:386` (depot filtered out of the pills). Also, switching + from Received/Move (depot allowed) to Spent keeps the depot.
- **Evidence.** Scratch test `spendingFromADepotIsAccepted`: `Ops.addTx(OUT)` from the default depot is accepted and depot cash drops from 500 € to 488 €. In the panel no pill is highlighted, but Save is enabled.
- **Recommendation.** Offer "Make default" only for BANK/CASH/CARD. In `EntrySheet`, fall back to the first usable account when `f.acct !in usable` after a kind change.
- **Verification.** Make a depot the default and open +. The From line must name a non-depot account.

### INV2-04 · LOW · DEFECT · conf HIGH
**"Hide amounts" doesn't cover the + sheet's Correct balance and Set aside/Release screens.**
- **Where.** `EntrySheet.kt:313` (`fm()` = plain `Money.format`). Used at 365-367 (current balance, depot cash, "X free to set aside" / "X set aside here"), 429, 435, 440, 443 (in the app, goal money, difference), and 831 ("Last: X" savings split, stored value).
- **Contrast.** The same sheet masks the budget hints (`fmt.plain`, 371-379). The account sheet, goals, cash pockets and the widget all mask (`Fmt.small/big/inCur`, `maskAmounts`; App.kt:195-220).
- **Problem.** With amounts hidden, opening Correct balance or Set aside shows the real balance, the goal money and the free money in clear.
- **Recommendation.** Use `fmt.inCur(x, code)` for stored values in `fm()`. Typed amounts can stay visible.
- **Verification.** Turn Hide amounts on, open Correct balance and Set aside, and check that no stored figure is visible.

### INV2-05 · LOW · DESIGN_ISSUE · conf HIGH
**Typed input is discarded without asking everywhere except on the + sheet, and the cash count's "Done" silently throws the count away.**
- **Where.**
  - `CashPockets.kt:123`: "Done"/"Fertig" resets `spend`/`saved` to the base and closes counting, even when `changed`. The save is the separate BigButton.
  - `GoalsUi.kt:180-190`: goal forms close on an outside tap.
  - `Sheets.kt:136`: planned/owed form, back or scrim.
  - `RecurringScreen.kt:348`: recurring form.
  - `EntrySheet.kt:266-269`: only New asks; Edit closes silently.
  - `EntrySheet.kt:862-865`: "Hide from lists" in Edit closes and drops other edits.
- **Problem.** A counted wallet (tens of taps) or a filled goal form is lost by one natural tap. "Done" reads as "save".
- **Recommendation.** In counting, rename "Done" to "Cancel", or ask "Save this count?" when `changed`. Reuse the + sheet's `vm.ask("Discard what you typed?")` in the three forms when something was typed.
- **Verification.** Count a bill, tap Done, and the app asks first. Tap outside a half-filled goal form, and the app asks first.

### INV2-06 · LOW · DEFECT · conf HIGH
**Two + sheet states show a disabled main button that doesn't say why.**
- **Where.**
  - Category limit: `EntrySheet.kt:912` (`ok = amt != null && amt >= 0`) and `927` (label "No limit" when `amt` is null). With the field empty the button reads "No limit"/"Kein Limit" but can't be pressed; you have to type 0. The Goal mode accepts empty (910, 926).
  - Edit of a Move: picking From = the current To removes To from the To pills (778), so nothing is selected. `ok` is false (914), but the label branch at 928 ("Save changes") comes before the Move branch at 932 ("Pick two different accounts").
- **Recommendation.** Treat an empty amount as 0 for CategoryLimit (or label it "Type 0 to remove the limit"). Move the `f.acct == f.to` label check above the Edit branch.

### INV2-07 · LOW · DEFECT · conf HIGH
**Editing a paid planned payment or a settled "owes you" item changes the item but not its booked entry.**
- **Where.** `MoneyScreen.kt:244, 287` (done rows open the form). `Sheets.kt:158` (`open` false, so only Save and Delete). `Sheets.kt:236-246` (`saveItem` maps the planned/owed item only. For a lent item it also rewrites the LEND entry's amount even when the item is done, 241-243).
- **Problem.** Money › Coming up then shows "Paid from X · −NEW" while the balance used the old amount. For a fully paid-back lend, changing the amount reopens a remainder while the item stays done.
- **Recommendation.** Make done items read-only (show "Undo" to change them), or update the linked entry too.

### INV2-08 · LOW · DEFECT · conf HIGH
**Shared recurring payment: friends' parts above the total are accepted, so they "owe" more than was paid.**
- **Where.** `RecurringScreen.kt:425-444` (no check). `RecurringScreen.kt:556-558` (`shareList`). `Ops.kt:268-278` (`addShareOwed` per share). `Ledger.kt:517` (`yourPart` clamps at 0, which hides it).
- **Evidence.** Scratch test `sharesAboveTheTotalCreateMoreOwedThanPaid`: Spotify 17,99 € with Max 15 € and Lena 15 € books owed of 30 € and shows "you pay 0".
- **Recommendation.** Disable Save (or warn) when `theirs > total`. Clamp in `shareList`.

### INV2-09 · LOW · DESIGN_ISSUE · conf HIGH
**Deleting an entry doesn't say what else goes with it.**
- **Where.** `EntrySheet.kt:866-871`: the confirm shows only the entry name. `Ops.kt:60-79`:
  - deleting a lend also removes its "owes you" item and every repayment entry
  - deleting income removes its savings part
  - deleting a planned/owed payment entry reopens the item
- **Contrast.** The planned/owed form's own Delete explains the lend case (`Sheets.kt:199`).
- **Recommendation.** Use the same body text per kind ("Also removes the 50 € paid back by Hans"). Related: **ARC-04**, **LOGIC-013** (shared payments, the opposite case). Undo exists, so LOW.

### INV2-10 · LOW · DESIGN_ISSUE (accessibility) · conf HIGH
**Small or unnamed controls in these screens that UX-008 / the A04 touch-target check did not list.**
- `Components.kt:343-347` `RoundIcon` is 40×40 dp without `touch48()`. Used for "Flip rate" and "Today's rate" on the + sheet (`EntrySheet.kt:578, 580`).
- "Back to shown (EUR)" (`EntrySheet.kt:522-526`) is a text link of about 30 dp height. "Hide number pad" row (879) is 40 dp. Keypad keys are about 40 dp tall when `screenHeightDp < 720` (885).
- Symbols read aloud as symbols:
  - "✕" (clear goal date, `GoalsUi.kt:232`)
  - "⇄" (calculator swap, `Calculator.kt:78`; RateDialog `Currencies.kt:159`)
  - "Only X possible · use X" link with no role (`GoalsUi.kt:460`)
- `BigButton` (`Components.kt:262-275`) has no Button role and no disabled state. A disabled Save is read as plain text, so TalkBack users get no reason why nothing happens. CategoryPicker cells and cash pocket cards have no selected state.
- **Recommendation.** Add `touch48()` to `RoundIcon` and use `semantics { role = Button; if (!enabled) disabled() }` in `BigButton`. Give the symbol buttons `semanticsLabel(tr("Clear date"))` / `tr("Swap currencies")` and add `selected` to the picker cells.

### INV2-11 · LOW · SUSPECTED_DEFECT · conf MEDIUM
**"Get today's rate" inside the rate dialog reports success or "Are you online?" in a toast drawn under the dialog.**
- **Where.** `Currencies.kt:161` calls `vm.updateRatesNow`, whose result is `showToast` (WalletViewModel.kt:263, 267). `ToastBar` is part of the activity layout (App.kt:466-492), while `AlertDialog` is its own window above it.
- **Problem.** Offline, the tap seems to do nothing. Online, only the number changes. Reached from the + sheet, account sheet, Money tab, recurring form and calculator.
- **Recommendation.** Show the result inside the dialog (a line under the field), or close the dialog on success.
- **Verification.** Device test in airplane mode.

### INV2-12 · LOW · DESIGN_ISSUE · conf MEDIUM
**A goal can offer "+ Set aside" while no account can give to it; the dialog then shows an empty "From" and a disabled button with no reason.**
- **Where.** `GoalsUi.kt:157` (shown when `room > 0`). `GoalsUi.kt:397-411` (no rows when `Goals.sources` is empty and `canStay` is false). `Goals.kt:123-128` (sources exclude cash, cards and foreign accounts; a savings-account goal on a fully-saved account has no "already here" row).
- **Example.** A wallet with only cash and a card, or one bank account plus a savings-account goal on a WHOLE-savings account.
- **Recommendation.** Hide the button when `Goals.sources(d, g).isEmpty() && !canStay`, or show one line: "No account can give to this goal (cash and cards can't)".

## Existing findings re-checked in this scope (not re-filed)

Confirmed still present, from source: UX-001, UX-002, UX-003, UX-004, UX-005, UX-006, UX-007, UX-008, UX-011, UX-013, CODE-01, CODE-07 (Entry.Goal unreachable), CODE-09, CODE-11 (`other = …` written during composition, GoalsUi.kt:398, 447), CODE-14, ARC-07, ARC-10, ARC-12, LOGIC-008, LOGIC-009, LOGIC-012, LOGIC-019, LOGIC-020, PROD-103, PROD-106, PROD-108, PROD-110, PROD-111, RED-01, RED-02, RED-03, RED-07, ADD-01, ADD-06.

## Flags for other specialists

- **ComingUpScreen owner:** `ComingUpAdd` / `ComingUpBody` are used on Money › Coming up but live outside my files. Not inventoried here.
- **A04 (UI/UX):** INV2-10 adds to UX-008. INV2-01's sign convention for cards should be decided in a mockup.
- **A03 (logic):** INV2-08 core clamp. INV2-07 linked-entry consistency, same family as ARC-04.

## Limitations

- Static review only for every UI statement: no device, emulator or screenshot.
- Text fit is judged from string lengths and layout constraints, not measured.
- Window layering (INV2-11) and the effect ordering in INV2-02 are reasoned from Compose semantics, not observed.
