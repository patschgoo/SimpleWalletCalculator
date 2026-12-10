# Update pass: cluster changes (exec'd by build_findings.py; uses CLUSTERS).
byc = {c['id']: c for c in CLUSTERS}
def extend(cid, ids):
    for i in ids:
        if i not in byc[cid]['finding_ids']: byc[cid]['finding_ids'].append(i)
extend('RC-03', ['INV2-07', 'INV2-09', 'INV3-15', 'ADD-05'])
extend('RC-07', ['INV1-05', 'INV1-06'])
extend('RC-08', ['ADD-08', 'INV3-16', 'INV3-10'])
CLUSTERS += [
 {"id":"RC-10","title":"Typed input has no owner: form state lives in composable remember blocks, so leaving the screen loses it, and only the + sheet asks before discarding",
  "finding_ids":["INV1-02","INV2-05","INV3-01","INV2-02","CODE-11"],
  "fundamental_fix":"Keep each open form's state in Ui/ViewModel (or rememberSaveable keyed to the request) instead of a plain remember; save pending edits on dispose; one shared 'Discard what you typed?' guard used by every form (goal, planned/owed, recurring, cash count, category). Quick actions and the lock gate keep an open form instead of replacing it.",
  "fixes_made_unnecessary":["the 700 ms delayed save in CategoriesScreen","per-form close handlers","the EntryDraft special case for the lock gate"]},
 {"id":"RC-11","title":"Accessibility semantics and touch size are missing in the shared components, so every screen inherits the gaps",
  "finding_ids":["UX-008","INV1-07","INV2-10","INV3-12","INV3-13","INV3-14"],
  "fundamental_fix":"Fix the shared components once: Pill (selected only for real choices; an ActionPill for actions), BigButton/SoftButton (Button role, disabled()), InputField (placeholder as the field's name), RoundIcon and swatches (touch48), Segmented/ModeCard (selectable with RadioButton role), plus stateDescription on toggles. Then a short TalkBack pass on a device.",
  "fixes_made_unnecessary":["screen-by-screen semantics patches listed in INV1-07, INV2-10, INV3-13"]},
 {"id":"RC-12","title":"Backups and safety copies are separate flows: each one decides alone what counts as a backup, what a scope keeps, and where you can restore from",
  "finding_ids":["PROD-104","INV3-04","INV3-05","INV3-18","ADD-04","ARC-11","SYN-01"],
  "fundamental_fix":"One backup service in core + app: a list of all copies (outside file, safety copy, _before-update, _before-delete) with one Restore screen reachable from Settings and from Setup; 'backed up' means only a copy outside the app; scopes ('This month', 'Balances') defined and tested in core (trip start, planned items, side files); outside files replace the previous one instead of piling up.",
  "fixes_made_unnecessary":["a separate restore button on Setup","per-scope patches in Backup.withoutHistory","lastBackupAt special cases"]},
 {"id":"RC-13","title":"Fixed-width labels have no shrink rule: the text-fit helpers exist but the main buttons and summary rows don't use them, so long German words are cut",
  "finding_ids":["ADD-01","ADD-02","ADD-03","INV1-01","UX-014"],
  "fundamental_fix":"Give BigButton, SoftButton, equal Segmented pills and one-line summary rows the WholeWordText/FitLine shrink (to about 80 %) before any ellipsis; keep buttons in a row equal (owner rule). Add A11's Inter width script (fit/) as a check over all DE and EN labels at font scale 1.0 and 1.3, so new cut labels are caught before a release.",
  "fixes_made_unnecessary":["one-by-one shorter German words for each cut label (trAs entries stay possible where the owner prefers words)"]},
]
