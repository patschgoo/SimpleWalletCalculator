#!/usr/bin/env python3
"""A04: raw interface inventory from source. For every UI element call (sheet, dialog, menu, button, toggle, pill,
segmented, long-press, swipe, nav row) print file, line, enclosing composable, element type and its first label.
Usage: python3 -I inventory_scan.py <repo> <de.json>  -> TSV"""
import re, sys, json, pathlib
root = pathlib.Path(sys.argv[1]) / "app/src/main/java/app/simplewallet"
de = json.load(open(sys.argv[2]))
lit = r'"((?:[^"\\]|\\.)*)"'
KINDS = [
    ("sheet", r'\bSheet\(|SheetDialog\('), ("dialog", r'AlertDialog\(|\bDialog\('), ("menu", r'DropdownMenu\(|DropdownMenuItem\('),
    ("choices", r'BottomChoices\('), ("segmented", r'Segmented\('), ("toggle", r'ToggleRow\(|QuickSwitch\('), ("navrow", r'NavRow\(|GroupRow\('),
    ("button", r'BigButton\(|SoftButton\(|SaveButton\(|TextButtonSmall\(|TextButton\(|UpdLine\('), ("pill", r'\bPill\('),
    ("icon-button", r'IconButtonBox\(|SmallIconButton\(|RoundIcon\('), ("longpress", r'onLongClick|combinedClickable|detectTapGestures\([^)]*onLongPress'),
    ("swipe", r'detectHorizontalDrag|SwipeToDismiss|anchoredDraggable|swipeable|detectDragGestures|HorizontalPager'),
    ("page-header", r'PageHeader\(|SheetHeader\(|SettingsPage\('), ("toast", r'showToast\(|vm\.update\(\s*tr|vm\.remember\(\s*tr'),
    ("confirm", r'confirm\s*=\s*Confirm|Confirm\(')]
fun_re = re.compile(r'^\s*(?:private |internal )?fun (?:[\w.<>, ]+\.)?(\w+)\(')
rows = []
for f in sorted((root / "ui").glob("*.kt")):
    if f.name in ("Tr.kt", "Icons.kt", "CatArt.kt"): continue
    cur = "-"
    for i, line in enumerate(f.read_text().splitlines(), 1):
        m = fun_re.match(line)
        if m: cur = m.group(1)
        if line.strip().startswith(("//", "*", "/*")): continue
        for kind, rx in KINDS:
            for km in re.finditer(rx, line):
                rest = line[km.start():]
                lm = re.search(r'tr(?:As)?\(\s*(?:' + lit + r'\s*,\s*)?' + lit, rest)
                if lm:
                    en = lm.group(2) if lm.group(1) is None else lm.group(2)
                    key = lm.group(1) if lm.group(1) is not None else en
                    label = en; lde = de.get(key, de.get(en, "(none)"))
                else:
                    label, lde = "(dynamic)", ""
                rows.append((f.name, i, cur, kind, label.replace("\t", " ")[:80], lde.replace("\t", " ")[:80]))
                break
print("file\tline\tcomposable\tkind\tlabel_en\tlabel_de")
for r in rows: print("\t".join(map(str, r)))
