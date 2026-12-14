# A14 — Inventory sweep: Settings and the rest (round 3, prefix INV3)

Agent A14 · audit_version 5 · baseline 9f591de · read-only · app runtime BLOCKED (no Android SDK). Every UI observation below is **from source**. Core behaviour was exercised with one scratch JVM test (appendix `A14_INVENTORY_SETTINGS_REST_test.kt.txt`).

**Scope.** `ui/SettingsScreen.kt` (Settings tab, 7 SET_* pages, every switch, choice, (i) preview, dialog, backup/restore/safety copy, Delete all data, update row, About), `LookPreview.kt`, `ViewsUi.kt`, `CategoriesScreen.kt`, `MoneyInUi.kt`, `Currencies.kt` (rates page, rate dialog, currency lists), `PayApps.kt`, `PayCards.kt`, `LearnedWords.kt`, `Rows.kt`, `Components.kt` (every shared control checked once), `Theme.kt`, plus `StockPrices.kt` and `BackupSharedReceiver.kt` and the WalletViewModel functions they call (`update`, `remember`, `ask`, `showToast`, `refreshRates`, `updateRatesNow`, `refreshStocks`, `saveToDownloads`, `saveTo`, `exportFile`, `importText`, `safetyCopies`, `makeSafetyCopy`, `restoreSafety`, `deleteAll`, `markBackedUp`, plus `AppLock` and `Updater` calls made from these screens).

**Method.** For each composable I followed every handler to its vm or core function. I checked guards, Back handling, the EN/DE label (looked up in `Tr.kt` with a parser that copies the `hashMapOf` rule: the later of two duplicate keys wins), touch size, TalkBack semantics and theme tokens. Owner decisions in AGENT_COMMON are not reported as defects. Existing findings are cited by id and not filed again.

**Tests run.** I made a copy in `/tmp/A14-run/repo` and ran the full `:core:test` with my scratch test added: **220 tests, 0 failed** (219 at baseline plus mine). Scratch output:
```
A14 in_tax present=true asIncome=false
A14 before delete: msgs=[] held=0 countsAsIncome=false
A14 after delete: tx category=income msgs=[payday|1|20000] held=0 isAccountGoal=true new entries=[SAVE:20000:a1]
```
For contrast I ran `/tmp/A14-run/contrast.py` (WCAG ratios); a copy is appended, as comments, to the same appendix file.

Legend for the Result column: **OK** = nothing found from source. **INV3-nn** = my finding. Other ids = an existing finding that covers the element (re-checked against today's code). EN / DE labels come from `Tr.kt`.

---

## 1. Inventory

### S1 Settings tab (`SettingsScreen.kt:83-139`)
| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| (?) Help button, 48 dp, role Button + label | 96 | `ui.page = HELP` | OK | Help / Hilfe |
| Row Budget (summary: limit + recurring) | 118 | `openPage(SET_BUDGET)` | OK; DE summary cut: UX-014 | Budget / Budget |
| Row Accounts & currency (⚠ when a rate is missing) | 120 | `openPage(SET_ACCOUNTS)` | OK | Accounts & currency / Konten & Währung |
| Row Categories | 122 | `openPage(SET_CATEGORIES)` | OK | Categories / Kategorien |
| Row Reminders & lock | 124 | `openPage(SET_PRIVACY)` | UX-014 (lock state cut), ADD-08 (summary words differ from the pills) | Reminders & lock / Erinnerungen & Sperre |
| Row Look (style · theme · language) | 126 | `openPage(SET_LOOK)` | OK | Look / Aussehen |
| Row Backup & about (last backup · version / update ready) | 128 | `openPage(SET_BACKUP)` | UX-014 | Backup & about / Sicherung & Info |
| GroupRow (shared): ≥64 dp, merged text, no role | 143-153 | — | OK | — |
| Switch Hide amounts (ToggleRow: role Switch + state) | 134 | `setSettings(hideAmounts)` → save → widget update | OK | Hide amounts / Beträge verbergen |
| Six rows plus about 62 choices behind them | 116-130 | — | PROD-105 (owner decision: 6 rows) | — |

### S2 Settings › Budget (`189-220`)
| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Back (PageHeader, 48 dp, label) and system Back | 164; App.kt:341 | `ui.page = null` pops `pageParents` | OK | Back / Zurück |
| NavRow Monthly budget (Keep mode / Spend mode) | 195, 197 | `ui.entry = Entry.Limit` | OK (Limit-sheet text: UX-012) | Monthly budget / Monatsbudget |
| Switch Count recurring payments in my limit (Spend mode only) | 199-201 | `vm.update(limitCountsRecurring)` | OK (maths: LOGIC-018) | … / Wiederkehrende Zahlungen im Limit mitzählen |
| Section label Rounding | 205 | — | ADD-08 ("Runden") | Rounding / Runden |
| Segmented Everyday amounts (12,49 € / 12,00 €) | 209 | `roundSmall` | OK | — |
| Segmented Balances and totals (Exact / 1 € / 10 € / 100 €) | 215 | `roundBig` | OK; live example line 217 OK | Exact / Genau |

### S3 Settings › Accounts & currency (`225-408`)
| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| NavRow Accounts | 289 | `openPage(ACCOUNTS)` | OK | Accounts / Konten |
| Switch Pay & cards | 291 | `payCards` | OK | Pay & cards / Bezahlen & Karten |
| Switch Go online for rates and prices | 300-307 | `liveRates` → `refreshRates(force)`, `refreshStocks()`, `StockPrices.schedule(on && linked)` | OK (update is synchronous, so the schedule reads the new value) | … / Kurse online abrufen |
| "Rates fetched …" line | 308-310 | — | OK | — |
| Warning "No rate yet: …" | 315 | `Ops.missingRates` | OK | No rate yet: %1$s / Noch kein Kurs: %1$s |
| Edit (next to Main currency) | 319 | opens "quick" list | INV3-03 (list reorders while you tap) | Edit / Bearbeiten |
| Main currency chips (OneRowChips + "+N") | 323-324 | `switchMain` → `updateRatesNow(code)` → confirm dialog or RateDialog | INV3-02 (goes online with Live data off); main-currency maths: ARC-01 / CODE-02 / LOGIC-004 | — |
| "+N" → PickedListDialog Main currency | 273 | `switchMain`, then close | OK | Main currency / Hauptwährung |
| Dialog Switch main currency? (confirm / cancel) | 239-250 | `Ops.switchMainCurrency` + `refreshRates(force)`, toast with Undo | OK | Switch to %1$s / Zu %1$s wechseln; Cancel / Abbrechen |
| RateDialog when no rate can be fetched | 257 | `Ops.setRate` → `doSwitch` | OK | see S10 |
| Show amounts in chips + "+N" → all-currencies list | 331-333, 272 | `setShow` → `updateRatesNow` / RateDialog → `showIn`, toast with Undo | INV3-02 | Show amounts in / Beträge anzeigen in |
| Switch + compares with the shown currency (only while shown ≠ main) | 338-341 | `plusFollowsShown` | OK | … / + vergleicht mit der Anzeigewährung |
| Drop-down New entries start in → BottomChoices (Main / Shown / Last used / Choose…) | 344-366 | `plusStart`; Choose… → CurrencyListDialog "plusFixed" | OK; drop-down row about 42 dp: INV3-14 | New entries start in / Neue Einträge starten in |
| Hint "Hold the sign on + to make a currency the default" | 368 | EntrySheet.kt:401-404 long-press exists | OK | — |
| Switch Favourite currencies on + | 370-372 | `multiCurrency` + `refreshRates()` | OK | … / Lieblingswährungen bei + |
| Edit (On +) / "+ Add" pill / chips / "+N" → PickedListDialog → full list | 376-382, 274, 281-283 | toggles `currencies`; on close `refreshRates(force)` | INV3-03; duplicate German key "On +": CODE-12 | On + / Bei + |
| Switch Also for recurring payments | 384 | `fxRecurring` | OK | … / Auch für wiederkehrende Zahlungen |
| (i) In lists, entries in another currency show → LookPreviewDialog fx | 386, 706 | `setLook(fxStyle)` | OK; (i) is 40 dp: INV3-14 | … / In Listen zeigen Einträge in anderer Währung |
| Segmented Both amounts / Small badge | 387 | `fxStyle` | OK | Beide Beträge / Kleines Zeichen |
| NavRow Exchange rates (⚠ n) | 393-395 | `openPage(RATES)` | OK | Exchange rates / Wechselkurse |
| Segmented Ask when my rate is older than (1 month / 3 months / Never) | 399 | `rateOldMonths` | OK | 1 Monat / 3 Monate / Nie |
| NavRow Currency calculator | 403 | `openPage(CALC)` | OK (calculator not in my scope) | Währungsrechner |
| QuickSwitch Button on Travel card + (i) | 404, 712 | `calcTravel` / preview | UX-008 (no switch semantics) | Knopf auf der Reisekarte |
| QuickSwitch Button on Home + (i) | 405, 717 | `calcHome` / preview | UX-008 | Knopf auf Start |

### S4 Settings › Categories (`412-435`)
| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| NavRow Categories | 419 | `openPage(CATEGORIES)` | OK | Kategorien |
| Switch Recognise category from text | 425 | `recognise` | INV3-08 (recurring forms ignore it) | … / Kategorie aus dem Text erkennen |
| NavRow Learned words (only when some exist) | 426-429 | `openPage(LEARNED)` | OK | Gelernte Wörter |
| Switch + opens on the type you used last | 431 | `plusRemembers` | OK | … / + startet mit der zuletzt genutzten Art |

### S5 Settings › Reminders & lock (`439-514`)
| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Switch Payment reminders | 456-459 | on: `askNotifyNow` (schedule + permission); off: `PaymentReminders.schedule(false)` | OK | Zahlungserinnerungen |
| Warning when notifications are blocked | 461, 475 | `canNotify` | OK | — |
| Segmented How early (Same day / 1 / 3 days before) | 465 | `remindDays` | ADD-02 (EN "3 days before" wraps) | Am Tag / 1 Tag davor / 3 Tage davor |
| Switch Also money you expect | 467 | `remindIncome` | OK | Auch Geld, das du erwartest |
| Switch Warn me about my budget | 470-473 | `budgetWarnOn` + `askNotifyNow` | OK (alert maths: LOGIC-003, UX-016) | Warnen, wenn das Budget knapp wird |
| Segmented Warn me at (80 % / 100 % / Both) | 479 | `budgetWarnAt` | OK | Beides |
| Switch Also for category limits (example or "Budget › Edit limits") | 482 | `budgetWarnCats` | OK ("Edit limits" exists, BudgetScreen.kt:173) | Auch für Kategorie-Limits |
| Switch App lock (on → PinSetupDialog; off → PinCheckDialog) | 488-490, 451-452 | `lock.setPin` / `turnOff`, `applySecure`, toast | OK | App-Sperre |
| Switch Fingerprint or face | 492 | `lock.changeBio` (no PIN check) | INV3-09 | Fingerabdruck oder Gesicht |
| Segmented Lock after (Right away / 1 min / 5 min) | 496 | a longer wait asks for the PIN | OK | Sofort / 1 Min. / 5 Min. |
| Switch Amounts in reminders on the lock screen | 499 | turning on asks for the PIN | OK | Beträge in Erinnerungen auf dem Sperrbildschirm |
| Switch Mark paid without unlocking | 500 | turning on asks for the PIN | OK (intent trust: PERF-3) | Ohne Entsperren als bezahlt markieren |
| Switch Hide content in recent apps | 501 | `changeHideRecents` (off has no PIN check) | INV3-09 | Inhalt in der App-Übersicht verbergen |
| NavRow Change PIN | 502 | PIN check → PinSetupDialog → toast "App lock is on" | INV3-10 | PIN ändern |
| Switch Show hidden items (UI state only) | 510 | `ui.showHidden` | OK | Ausgeblendetes zeigen |
| PIN strength, biometric class, lockout | — | AppLock | PERF-13 | — |

### S6 Settings › Look (`518-591`)
| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Segmented Theme (System / Light / Dark) | 528 | `theme` | OK | System / Hell / Dunkel |
| Segmented Language (English / Deutsch) | 534-536 | `withCategoryLanguage` | OK | — |
| Style tiles Calm / Compact / Colourful (StyleMini) | 542-556 | `applyStyle`, toast with Undo; tapping the current style does nothing | UX-008 (✓ in the label, no selected state) | Ruhig / Kompakt / Bunt |
| Custom note | 557 | — | OK | Eigener |
| Accent swatches ×4 + Own → AccentPicker | 563-579 | `accent` / `accent="custom", hue, bright` | UX-008 (no selected state); ADD-03 (names cut at 1.3×); INV3-07 (own colour can be unreadable) | Akzentfarbe; Own / Eigene |
| AccentPicker: Shade and Brightness sliders, Use this colour, Cancel | LookPreview.kt:287-325 | `onUse` | INV3-07; the slider labels are separate texts (INV3-12 family) | Diese Farbe nehmen / Abbrechen |
| Switch Remember where I was | 585 | `Views.rememberAll` | OK | Merken, wo ich war |
| NavRow Customise… | 587 | `openPage(SET_CUSTOMISE)`; Back returns to Look | OK | Anpassen… |

### S7 Settings › Look › Customise (`595-697`)
| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| ColourChoice Money in ×3 | 609-612 | `setLook(inColor)` | INV3-13 (no selected state) | Geld rein |
| ColourChoice Money out ×3 | 618-621 | `outColor` | INV3-13 | Geld raus |
| ColourChoice Goal amounts ×2 | 627-628 | `goalAmountsColored` | INV3-13; light contrast UX-007 | Beträge von Zielen |
| ColourChoice Over budget ×3 | 634-636 | `overColor` | INV3-13 | Über dem Budget |
| ColourChoice Minus and card debt ×3 | 642-644 | `minusColor` | INV3-13 | Minus und Kartenschulden |
| QuickSwitch Coloured account icons + (i) preview | 647, 713 | `colorAcctIcons` | UX-008 | Farbige Konto-Symbole |
| QuickSwitch Coloured category icons + (i) preview | 650, 715 | `colorCatIcons` | UX-008 | Farbige Kategorie-Symbole |
| (i) + Segmented Home shows (Both / Total / Accounts) | 656-657, 707 | `homeShows` | OK | Start zeigt |
| Switch Show money owed to you | 660 | `showOwed` + `ui.owedPeek=false` | OK | „Schuldet dir“ zeigen |
| (i) + Segmented Coming up on Home (Tiles / Compact / Dates) | 663-664, 708 | `comingStyle` | OK | Demnächst auf Start |
| (i) + Segmented Recurring total (Tiles / Split bar / 30 days) | 666-667, 709 | `recurringTotalStyle` | OK | Summe Wiederkehrendes |
| (i) + Segmented Money summary | 669-670, 710 | `moneySummaryStyle` | OK | Geld-Übersicht |
| (i) + Segmented Money lists (Buttons / Tick off) | 672-673, 711 | `moneyListStyle` | OK | Geld-Listen |
| (i) + Segmented "Paid" button (In brackets / Two lines) | 677-678, 718 | `paidStyle` | OK | „Bezahlt“-Knopf |
| Segmented Dates (08.12. / 12.08. / 8 Dec) | 684-685 | `dateStyle` | OK | Datum |
| Switch Show account in Recent | 689 | `recentAccount` | OK | Konto in Zuletzt |
| ViewDefaults: 7 Segmented (App opens on … Cash counting), dimmed while Remember is on | ViewsUi.kt:69-82 | `Views.withDefault` | OK; pills 40 dp tall: INV3-14 | App startet auf … / Bargeld zählen |
| LookPreviewDialog: tiles (tap = pick + close), Close | LookPreview.kt:57-86 | `onPick` | INV3-13 (no selected state) | Tippe eine an … / Schließen |
| Style becomes Custom after a manual change | LookStyle.kt:57-60 | `afterChange` | OK (fx/calc/home settings are outside the bundle and are harmless through `setLook`) | — |

### S8 Settings › Backup & about (`724-893`)
| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Segmented Backups include (Everything / This month / Balances) + explanation | 745-751 | `backupHistory/backupMonth` | INV3-16 (texts still say "On:"/"Off:"); trip after a "This month" restore: ADD-04/ADD-05 | Alles / Dieser Monat / Kontostände |
| NavRow Back up | 754-758 | `saveToDownloads` (API 29+) → `markBackedUp`; else `openingOwnScreen` + CreateDocument | OK; subtitle INV3-16; plain files pile up: INV3-18 | Sichern |
| NavRow Save backup elsewhere | 760-763 | CreateDocument → `saveTo(uri)` → toast | OK | Sicherung woanders speichern |
| NavRow Send a backup | 765-774 | `exportFile` → FileProvider `.files` → chooser with an explicit mutable PendingIntent → BackupSharedReceiver → MainActivity.kt:117 `markBackedUp` | OK (receiver not exported; the authority matches the manifest) | Sicherung senden |
| NavRow Restore a backup → file picker → dialog Restore this backup? | 776, 884-892, 927-942 | 20 MB cap; `importText` (copy `_before-restore`, `processRecurring`, toast with Undo) | OK; trust: PERF-14; side files: ARC-11; marks as backed up: INV3-05 | Sicherung wiederherstellen |
| Last backup line | 778-780 | — | OK | Letzte Sicherung: … |
| Segmented Remind me to back up (Off / Weekly / Monthly) | 784 | `backupRemind` | OK (toast path wording: CODE-04) | Aus / Wöchentlich / Monatlich |
| Switch Safety copies on this phone | 789 | `safetyOn` | OK (no copy before update: SYN-01) | Sicherheitskopien auf dem Handy |
| Segmented How often / Keep / What | 793, 797, 801 | `safetyEvery/Keep/Scope` | INV3-16 (Keep has no unit) | Täglich… / Behalten / Was |
| NavRow Restore an earlier copy (n) → list dialog | 804-839 | row → `vm.ask` → `restoreSafety` | INV3-05; rows about 44 dp: INV3-14; recovery copies kept 30 days: PERF-10 | Frühere Kopie wiederherstellen |
| Tags "· before a restore", "· before Delete all data" | 823 | matches the vm labels `_before-restore` / `_before-delete` (WalletViewModel.kt:428, 453) | OK | — |
| NavRow Delete all data → dialog (type DELETE / LÖSCHEN, Delete, Cancel) | 810, 840-858 | `deleteAll` (safety copy `_before-delete` first, EntryDraft cleared, fresh data, widget updated through `save`) | INV3-04 (copy not reachable from Setup); muted Delete not announced as disabled: INV3-13 | Alle Daten löschen; LÖSCHEN |
| About text (Android backup) | 863 | — | OK (PROD-104) | — |
| UpdateRow: Check, Checking…, Up to date, Install (download → install), Cancel, Ready → Install, Allow installs first → Install, Failed → Try again | 953-997 | `Updater.check/download/cancel/install` | OK; relock after the "Allow from this source" screen: INV3-11; release trust: PERF-9 | Nach Updates suchen / Installieren / Nochmal |
| NavRow Help (Back returns to this page) | 870 | `openPage(HELP)` | OK | Hilfe |
| Version / Made by | 873-879 | — | OK | — |

### S9 Categories page (`CategoriesScreen.kt`)
| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Back | 67 | pop | OK | — |
| Segmented Spending / Money in / On + | 68 | local tab | OK | Ausgaben / Geld rein / Bei + |
| Name field (saved 700 ms after typing stops) | 79-85 | `Ops.updateCategory` | **INV3-01** (typed name lost on Back or on a tap elsewhere within 700 ms); no field label: INV3-12 | Name |
| Picture tiles ×N (44 dp, no label) | 91-102 | `updateCategory(icon)` | INV3-13, INV3-14 | Bild |
| Colour swatches ×11 (40 dp, all labelled "Colour") + Your colour → AccentPicker | 107-130 | `updateCategory(color)` | INV3-13, INV3-14, INV3-06 (preview ≠ saved colour) | Farbe / Deine Farbe |
| Segmented Counts as (Income / Other money in), money in only | 135 | `asIncome` | OK | Einkommen / Sonstige Einnahmen |
| Monthly limit · tap to type | 138-141 | `ui.entry = CategoryLimit(id)` | OK | Monatslimit · tippen |
| − / + limit (40 dp + touch48, labelled) | 142-143 | ±10 € steps, floor 0 | OK | Limit senken / erhöhen |
| Delete category (not Other / Income) → confirm | 145-153 | `Ops.deleteCategory`, toast with Undo | INV3-15 (other money in becomes Income and can fill payday goals); Family & friends: LOGIC-015 | Kategorie löschen |
| Category tiles (select) | 171-184 | `sel = id` | INV3-13 (no selected state); editor is above the tiles, out of view: INV3-17 | — |
| "New" tile | 161-170 | `Ops.addCategory("New category")` and selects it | OK | Neu / Neue Kategorie |
| On + tab: Spent / Received switch cells (role Switch, state, label) | 199-236 | `Cats.setOn` | OK semantics; 40 dp tall: INV3-14 | %1$s bei Ausgegeben |

### S10 Exchange rates page + RateDialog (`Currencies.kt:143-231`)
| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Back | 200 | pop | OK | — |
| Rate rows (tap = Edit), empty state | 204-221 | `editing = code` | OK | Noch keine anderen Währungen in Benutzung. |
| NavRow Update rates now | 226 | `updateRatesNow()` (explicit) | OK | Kurse jetzt holen |
| RateDialog: rate field (Decimal keys, digits , . only) | 159 | `Money.parseRate` (>0, finite) | OK; no field label: INV3-12 | Kurs, z. B. 1,08 |
| ⇄ flip pill | 161 | inverts the text | OK | — |
| Get today's rate pill | 163 | `updateRatesNow(code)` saves the fetched rates at once, even if you then tap Cancel | OK (minor, noted) | Heutigen Kurs holen |
| Switch Keep my rate | 164 | local `pin` | OK | Meinen Kurs behalten |
| Save (muted while the rate is invalid) / Cancel | 167-168 | `Ops.setRate(pin)` via `vm.remember` | OK; disabled look only: INV3-13 | Speichern / Abbrechen |
| NoRateNote: Type rate / Get live rate (used by other screens) | 175-184 | `onType` / `updateRatesNow` | OK | Kurs eingeben / Aktuellen Kurs holen |
| CurrencyListDialog: search, rows, + Add / − Remove, Done/Cancel, empty state | 87-135 | `onPick` | INV3-03 (multi lists reorder) | Suchen, z. B. Dollar oder CZK |
| PickedListDialog | 262-285 | `onPick` + close | OK | Schließen |

### S11 Learned words page (`LearnedWords.kt`)
| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Back; empty state | 53-57 | — | OK | — |
| Word chips (40 dp, the "✕" glyph opens a dialog rather than deleting) | 69-77 | `picked = word` | INV3-14 (size); the glyph is a minor mismatch | — |
| Dialog: category pills (same kind as the word) | 99-103 | `learned + (w to c)` | OK (no toast) | Wähle die Kategorie … |
| Dialog: Forget this word / Cancel | 106-108 | `learned - w`, toast with Undo | OK | Dieses Wort vergessen |
| Forget all learned words → confirm ("can't be undone") | 81-89 | `learned = emptyMap()`, `undoable = false` | OK (the text matches) | Alle gelernten Wörter vergessen |

### S12 Money › Pay & cards (`PayCards.kt`, `PayApps.kt`)
| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Edit / Done (pay apps) | PayCards 93 | `ui.payEdit` | OK | Bearbeiten / Fertig |
| Empty card: + Pay app / + Loyalty card (equal width) | PayCards 95-106 | `payAdd=1` / `cardForm` | ADD-03 (cut at 1.3×) | + Bezahl-App / + Kundenkarte |
| Pay-app icon (role Button) | PayApps 224 | `openPayApp` → launch / market / https / toast | OK | — |
| Edit mode: drag to reorder | PayApps 209-223 | `PayApps.move` | OK; no TalkBack alternative: INV3-13 | Ziehen zum Sortieren |
| Edit mode: Remove × (32 dp, labelled) | PayApps 233-242 | `PayApps.remove` (no undo) | INV3-14 | %1$s entfernen |
| Add slot / "+ Add pay app" bar (44 dp) | PayApps 248-276 | `payAdd=1` | INV3-14 (44 dp) | Hinzufügen / + Bezahl-App |
| PayAppSheet: found apps, Other app…, search, Looking…, Added, close | PayApps 283-339 | `PayApps.add`, close; Back on "Other app" closes the whole sheet | OK (the manifest `<queries>` cover NFC services and the launcher) | Bezahl-App hinzufügen |
| A custom app that was uninstalled disappears but stays stored | PayApps 83-87, 183 | — | OK (minor) | — |
| Card stack (tap a strip) | PayCards 129-153 | `ui.cardShow` | OK | Antippen zum Zeigen |
| SlimAdd + Add loyalty card / + Add card (44 dp) | PayCards 112, 118-125 | `cardForm` | INV3-14 | + Kundenkarte / + Karte |
| CardShowScreen: pager, dots, full brightness + keep-screen-on restored on dispose, Back, Edit, Done | PayCards 157-227 | `cardShow`, `cardForm` | OK | Bearbeiten / Fertig |
| CardFormSheet: Scan | PayCards 296-298, 258-266 | GmsBarcodeScanning; failure → toast | INV3-11 (relock after the scan with "Right away") | Code der Karte scannen |
| Name / Card number fields | 299-300 | `cardForm` | INV3-12 | Name, z. B. Lidl Plus / Kartennummer |
| Segmented Barcode / QR code | 302-304 | `format` | OK | — |
| Colour swatches (32 dp, Radio + selected, no name) | 307-314 | `color` | INV3-13, INV3-14 | Farbe |
| Save card / Save (disabled without a name or number) | 320-326 | `Cards.add/edit`, toast with Undo | OK; disabled not announced: INV3-13 | Karte speichern |
| Move up / Move down (equal width) | 330-333 | `Cards.move` via `remember` | OK | Nach oben / unten |
| Delete → confirm | 334-339 | `Cards.delete`, toast with Undo | OK | Löschen |

### S13 Shared components (checked once)
| Element | file:line | Semantics / size | Result |
|---|---|---|---|
| Card(onClick) | Components 97-103 | clickable, no role | OK |
| SectionLabel | 106-111 | text, not a heading | OK (minor) |
| TextButtonSmall | 113-118 | min height 48, width can be about 44 for "Edit" | OK |
| Segmented | 141-193 | role Tab + selected; 44 dp (40 dp in ViewDefaults) | INV3-14 |
| Switch (drawn only) | 195-202 | no semantics of its own | UX-008 where used outside ToggleRow |
| ToggleRow | 213-224 | merged, role Switch, toggleableState, ≥48 | OK |
| NavRow | 226-237 | merged clickable, ≥48 | OK |
| Pill | 244-259 | touch48, role Button + selected | OK |
| BigButton | 261-275 | ≥56; disabled = not clickable, not announced | INV3-13 |
| SoftButton | 277-282 | touch48 | OK (cut texts: ADD-01/ADD-02) |
| IconButtonBox | 284-291 | touch48 + label | OK |
| InputField | 295-320 | placeholder is a separate Text; no label | INV3-12; no length limit: ADD-06 |
| InlineNumber | 323-339 | optional label | OK |
| RoundIcon | 342-347 | 40 dp, no touch48, no role (EntrySheet 578/580) | INV3-14 |
| Sheet / SheetHeader | 354-398 | Back + scrim tap close; close 48 + label | OK (tablet width: UX-010) |
| BottomChoices | 534-562 | Radio + selected, ≥48, Back closes | OK |
| EvenText / WholeWordText / FitLine | 425-524 | shrink to fit | OK |
| TitleInfo (i) | LookPreview 43-53 | 40 dp, the same label on every (i) | INV3-13, INV3-14 |
| OneRowChips | Currencies 234-258 | subcompose, "+N" | OK |
| CatPills / MoneyInChips / RecurringCategoryRow | MoneyInUi 36-103 | Pills; "More… (n off)" | INV3-08 |
| TxRowCompact (Recent) | Rows 183-202 | merged clickable, ≥52; hidden shown only as an icon | INV3-13; goal rows that do nothing: UX-011 |
| TxRow | Rows 121-138 | — | dead code: CODE-07 |
| Palette tokens light/dark | Theme 74-100 | muted/text/accent ratios fine for the preset accents (6.3-11.5:1) | OK; goal colours UX-007; own accent INV3-07 |

### S14 Background touchpoints
| Element | file:line | Calls | Result |
|---|---|---|---|
| BackupSharedReceiver (not exported) | BackupSharedReceiver.kt:7-11 | prefs `backup/shared` → MainActivity.kt:117 → `markBackedUp` | OK |
| StockPrices.schedule from the Live data switch | SettingsScreen 306; StockPrices 97-105 | alarm on/off | OK; repeated file reads: PERF-6, CODE-08 |
| `refreshStocks` from the Live data switch | WalletViewModel 305-329 | cache or fetch | OK |

**Counts.** 14 screens or surfaces (S1-S14) with 31 dialogs, sheets, menus and system pickers inside them. **175 elements checked** (table rows; repeated items such as swatches count as one row). **109 OK** (some of these cite an existing finding for context), **66 rows with an issue**: 52 point to my findings, 14 only to existing findings. Not traced: the `Confirm` dialog drawing (App.kt), and `AccountsScreen`, `CalculatorScreen` and `HelpScreen`, which are other agents' files and which I only open from here.

---

## 2. Re-checks of earlier findings in my scope
- **Round 2 INT-1** (backup scopes lose goal money): **fixed**. `Backup.withoutHistory` keeps one GOAL slice per goal and account (Backup.kt:24-30); A11 confirmed this with a test.
- **Round 2 UX-6** (touch targets below 48 dp): **partly open**, see INV3-14.
- **Round 2 UX-7 / round 3 UX-008** (TalkBack): confirmed. The gaps beyond UX-008 are in INV3-13.
- **Round 2 UX-17** (Categories editor above the tiles): **still open**, see INV3-17.
- **Round 2 SEC-13** (plain backup files in Downloads): **still open**, see INV3-18.
- **Round 2 CQ-2 / round 3 CODE-12** ("On +" has two German entries): confirmed. The later entry wins ("Bei +"), so the Settings label reads "Bei +".
- **UX-014, ADD-02, ADD-03, ADD-08, CODE-04/UX-012, PROD-105, CODE-07, UX-007, PERF-13, PERF-14, PERF-10, SYN-01, ARC-11, ADD-04/05, PROD-104**: re-read against today's code, still accurate for the parts in my files.

---

## 3. Findings (INV3)

### INV3-01 · MEDIUM · DEFECT · HIGH — A category's new name is lost if you leave within 0.7 s of typing
`CategoriesScreen.kt:79-85`. The name is saved by `LaunchedEffect(c.id, name) { delay(700); vm.update(...) }`. If the screen leaves composition (Back, system Back) or `c.id` changes (another tile, the Spending/Money in tab, "New") before 700 ms have passed, the effect is cancelled and the typed name is never saved. Nothing tells the user. A common path: type the name, tap Back. **Fix:** also save the pending name in a `DisposableEffect` `onDispose` and when the selection changes (or save on every change, with a cheap update). **Verify:** type a name and tap Back at once; the tile should show the new name.

### INV3-02 · LOW · DEFECT · HIGH — With "Go online for rates and prices" off, tapping a currency chip still goes online
`SettingsScreen.kt:251-265` (`switchMain`, `setShow`) call `vm.updateRatesNow(code)`. That function deliberately skips the `liveRates` check (WalletViewModel.kt:251-268, "also with Live rates off"). So tapping a Main-currency or "Show amounts in" chip with no saved rate contacts frankfurter.app silently. The switch text promises "Off: you type rates and stock prices yourself". The explicit buttons (Get today's rate, Update rates now, Get live rate) are fine. **Fix:** when `liveRates` is off, go straight to the RateDialog, which already has a "Get today's rate" button.

### INV3-03 · LOW · DEFECT · HIGH — Currency lists you edit reorder under your finger
`Currencies.kt:94` builds `ordered = first + rest` on every recomposition. The callers pass `first = s.currencies.sorted()` / `s.quickCurrencies.sorted()` (SettingsScreen.kt:278, 281), and that list changes on every tap. "+ Add" moves the row to the top block and "− Remove" moves it back to the alphabetical block. A quick second tap can hit a different currency. **Fix:** `remember` the `first` list when the dialog opens.

### INV3-04 · MEDIUM · DESIGN_ISSUE · HIGH — After "Delete all data", its safety copy can only be restored once setup is done again
`deleteAll` makes a `_before-delete` copy in app-private `files/safety` (WalletViewModel.kt:452-459) and the dialog says "…safety copies are not deleted, so you can restore them" (SettingsScreen.kt:848). The app then opens Setup, which only offers a file picker (SetupScreen.kt:101). App-private copies don't appear there. To get the data back, the user must set up accounts again and then go to Settings › Backup & about › Restore an earlier copy. Nothing says so, and an unhappy user may simply give up. **Fix (simplest):** on Setup, show "Restore the copy from before Delete all data" when a `_before-delete` copy exists (`restoreSafety`). Alternatively, offer Undo for a few seconds.

### INV3-05 · LOW · DEFECT · HIGH — Restoring an in-app safety copy counts as "backed up today"
`restoreSafety` → `importText` sets `lastBackupAt = now` for every restore (WalletViewModel.kt:617, comment "You just restored from a backup"). Safety copies live inside the app (and go with it), so after restoring one, Settings shows "Last backup today" and the backup reminder (`remindBackup`) stays quiet, although no file exists outside the phone. Related: PROD-104. **Fix:** pass a flag so that only file restores update `lastBackupAt`, or keep the restored file's own value.

### INV3-06 · LOW · DEFECT · HIGH — A category's own colour is not the colour the picker showed
The category "Your colour" reuses `AccentPicker` (CategoriesScreen.kt:124-129). The preview uses the accent formula `hsl(h, .72, .22+.22b)` in light mode and `hsl(h, .85, .55+.22b)` in dark mode (Theme.kt:68-72), but the category saves `hsl(h, .72, .32+.2b)`. In dark mode it is then lightened again by `Palette.cat` (Theme.kt:56). Example: yellow at medium brightness shows rgb(145,145,24) and saves rgb(184,184,30). The note "Light and dark mode each get a matching shade" does not apply to categories. Reopening the picker reads the brightness back through HSV (`hsv[2]`), so it does not round-trip exactly. **Fix:** give AccentPicker a `colorOf(h,b)` parameter and use the category formula for both preview and save.

### INV3-07 · LOW · DESIGN_ISSUE · HIGH — "Your own" accent can make buttons and links unreadable
`customAccent` (Theme.kt:67-72) claims "white text stays readable". `contrast.py` over 72 hues × 5 brightness steps: in light mode, white text on the accent (BigButton, filled Install) falls below 4.5:1 in **98 of 360** combinations, worst **1.92:1** (hue 60, brightness 1). Accent text on the light background is down to 1.78:1. In dark mode, the dark ink on the accent is down to **2.44:1** (blue, brightness 0). All four preset accents pass (6.3-11.5:1). **Fix:** clamp the lightness per hue to keep 4.5:1 against `accInk` (light) and `bg` (dark), or pick the ink by contrast.

### INV3-08 · LOW · DEFECT · HIGH — The "Recognise category from text" switch is ignored in recurring payment forms
`MoneyInUi.recurringCategory` (83-90) always calls `MoneyIn.guess` / `Recognition.guess`, and `RecurringCategoryRow` shows "Category · guessed from the name" (99). Both are used by RecurringScreen.kt:423-424. The + sheet and received money check `d.settings.recognise` (EntrySheet.kt:668, MoneyInUi.kt:28). With the switch off, a recurring payment still gets a category guessed from its name. **Fix:** return `picked`-only (`null`, or Salary for income) when `recognise` is false.

### INV3-09 · LOW · RISK · HIGH — Two switches that loosen App lock skip the PIN check
The rule in the code (SettingsScreen.kt:449) is "Loosening the lock (off, a longer wait, a new PIN) asks for the current PIN first". Lock off, a longer wait, amounts on the lock screen and Mark paid without unlocking follow it. Turning **Fingerprint or face** on (492) and turning **Hide content in recent apps** off (501) do not. Someone holding the unlocked phone can enable biometrics (any enrolled finger opens the app later, see PERF-13) or allow screenshots and recents previews. **Fix:** wrap both in `pinCheck = { … }`, the same as their siblings.

### INV3-10 · LOW · DEFECT · HIGH — "Change PIN" ends with the toast "App lock is on"
Change PIN (502) reuses `pinSetup`, whose callback always shows "App lock is on" (452). **Fix:** use a separate flag and the toast "PIN changed".

### INV3-11 · LOW · DESIGN_ISSUE · MEDIUM — The card scanner and the installer settings screen make the app ask for the PIN again
Every other outside screen the app opens calls `vm.lock.openingOwnScreen()` (file pickers, share, notification permission). The Google code scanner (`PayCards.scan`, 258-266) and Updater's "Allow from this source" settings screen (Updater.kt:91-94) don't. With "Lock after: Right away", `AppLock.left()` sets `graceSec = 0` (AppLock.kt:102-107), so you unlock again after every scan or permission trip. The form survives, so nothing is lost. MEDIUM confidence: this assumes the scanner covers the activity (it is a Play-services activity, so onStop fires). **Fix:** call `openingOwnScreen()` before `startScan()` and before the settings intent.

### INV3-12 · LOW · DESIGN_ISSUE · MEDIUM — Text fields have no accessible name
`InputField` (Components.kt:295-320) draws the placeholder as a sibling `Text`, outside the `BasicTextField` semantics, and sets no `contentDescription`/label. Once a field has text, TalkBack reads only the value plus "edit box", with no name. There are 38 call sites, among them Card number, Rate, category Name and the "Type DELETE" box. The same applies to the AccentPicker sliders (LookPreview.kt:298-302). MEDIUM confidence: from source, no TalkBack run. **Fix:** `Modifier.semantics { contentDescription = placeholder }` on the BasicTextField, or a decorationBox that keeps the label in its semantics.

### INV3-13 · LOW · DESIGN_ISSUE · HIGH — Selection and state not announced beyond UX-008
UX-008 covers the switches without state, the tabs, the goal swatches and the style/accent tiles. Still missing: ColourChoice (SettingsScreen.kt:915-923, the 14 colour choices in Customise) has a label but no `selected`. LookPreviewDialog tiles (LookPreview.kt:69-73) have no `selected`. Category colour swatches (CategoriesScreen.kt:118) are all labelled just "Colour". Category picture tiles (95-99) have no label at all. Category tiles (175-178) have no `selected`. Loyalty-card colours (PayCards.kt:312) are Radio + selected but have no name. Every (i) has the same label "Show what each option looks like" (LookPreview.kt:47). Disabled BigButton and the muted Delete/Save dialog buttons are not announced as disabled (Components.kt:268; SettingsScreen.kt:852; Currencies.kt:167). TxRowCompact shows the hidden state only as an icon (Rows.kt:196). Pay-app reorder is drag-only. **Fix:** add `selected`/`stateDescription`/`disabled()` semantics and name the swatches (colour name, picture name, "(i) <setting>").

### INV3-14 · LOW · DESIGN_ISSUE · HIGH — Touch targets below 48 dp (round 2 UX-6 partly still open)
TitleInfo (i) is 40 dp with no touch48 (LookPreview.kt:47). RoundIcon is 40 dp (Components.kt:344). Segmented pills are 44 dp tall, 40 dp in ViewDefaults (Components.kt:142; ViewsUi.kt:80). Category picture tiles are 44 dp (CategoriesScreen.kt:96) and colour swatches 40 dp (116). The On + switch cells are about 40 dp tall (214). Learned-word chips are 40 dp (LearnedWords.kt:71). The pay-app remove × is 32 dp (PayApps.kt:234), the loyalty colour dots 32 dp (PayCards.kt:310), "+ Add pay app"/SlimAdd 44 dp (PayApps.kt:269; PayCards.kt:121), and the "New entries start in" drop-down row about 42 dp (SettingsScreen.kt:352). Each safety-copy row is about 44 dp (829). **Fix:** `touch48()` / `heightIn(min = 48.dp)` (the drawn size can stay).

### INV3-15 · LOW · DEFECT · HIGH (test) — Deleting an "other money in" category turns its entries into Income and can fill payday goals
`Ops.deleteCategory` moves every entry of a deleted money-in category to `MoneyIn.SALARY` (Ops.kt:626-629), and that category counts as income (`asIncome = true`). Tax back, Gift, Sold, Cashback and the other non-income categories then count as income for `Goals.isIncome` (Goals.kt:351-352) and `MoneyIn.countsAsIncome`. Because `vm.update` runs `Goals.automatic`, the delete itself fills payday goals. Scratch test (appendix): a 50 € tax refund, then delete "Tax back", then `msgs=[payday|1|20000]` and a new SAVE entry of 200 €. Undo reverts it. The comment on `owed` in the same function ("a refund stays money back… never becomes income") shows that the intent is the opposite. **Fix:** move non-income money-in entries to another "other money in" category (or to `null` with an "Other money in" fallback), and move only `asIncome` ones to Income. Related: LOGIC-015 (Family & friends), LOGIC-006/LOGIC-007.

### INV3-16 · LOW · DESIGN_ISSUE · HIGH — Backup page wording left over from the old switches
The scope explanations start with "On:" / "Off:" (SettingsScreen.kt:748, 750; DE "An:"/"Aus:") although the control is now a 3-way choice. The Back up subtitle says "Saves a file without your history" for "This month" (754), which keeps this month's entries. Safety "Keep" offers 3/7/14/30 with no unit (797). It is the number of copies, not days, so "Weekly + 30" means 30 weeks. **Fix:** reword ("Every entry…", "Balances and this month's entries…", "Keep the last 7 copies").

### INV3-17 · LOW · DESIGN_ISSUE · HIGH — Categories: the editor sits above the tiles you tap (round 2 UX-17 still open)
The editor card (CategoriesScreen.kt:72-156) comes before the tile grid (157-189) in a plain scrolling Column. Tapping a tile lower down changes an editor that is off-screen, and nothing scrolls. **Fix:** scroll to the top on selection, or open the editor as a sheet.

### INV3-18 · LOW · RISK · HIGH — Backups are plain JSON files that pile up in Downloads (round 2 SEC-13 still open)
`saveToDownloads` writes a new `simplewallet-backup-<yyyy-MM-dd_HHmm>.json` to public Downloads every time (WalletViewModel.kt:576-599). The file is not encrypted and holds full history with the default scope. Old files are never cleaned up. "Send" shares the same plain file. **Fix (simplest):** one fixed file name that replaces the previous one, plus an optional password.

---

## 4. Not traced / limitations
- Runtime BLOCKED: no screen was seen. TalkBack, touch areas and text fit are from source. Text fit was not re-measured; I relied on A11's Inter measurements (ADD-02/03, UX-014).
- `Confirm` dialog drawing (App.kt), `AccountsScreen`, `CalculatorScreen`, `HelpScreen`, `PinCheckDialog`: belong to other files. I only checked what my screens call.
- Updater network and APK trust (PERF-9) and Yahoo/frankfurter parsing (PERF-14) were not re-investigated.

## 5. Handoff counts
Screens and surfaces 14 (31 dialogs, sheets and pickers; the 12 look previews count as one) · elements checked 175 · OK 109 · issues 66 (52 to INV3 findings, 14 to existing ids only) · new findings 18 (MEDIUM 2, LOW 16).
