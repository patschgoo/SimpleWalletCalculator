#!/usr/bin/env python3
"""A04: list string literals in app sources that look user-visible but are not DE keys in ui/Tr.kt.
Usage: python3 -I untranslated_scan.py <repo-root>  -> TSV on stdout: file:line, literal, context"""
import re, sys, pathlib
root = pathlib.Path(sys.argv[1]) / "app/src/main/java/app/simplewallet"
lit = r'"((?:[^"\\]|\\.)*)"'
tr = (root / "ui/Tr.kt").read_text()
keys = set(m.group(1) for m in re.finditer(r'^\s*' + lit + r' to "', tr, re.M))
cat_keys = set(m.group(1) for m in re.finditer(lit + r' to "', tr.split("private val DE")[0]))
keys |= cat_keys
skip_ctx = re.compile(r'Log\.|getString\(|putString|optString|getInt|putInt|getBoolean|putBoolean|Regex|\.json|import |@Suppress|contentType|MIME|"application/|"image/|"text/|Intent\.|ACTION|EXTRA|prefs|SharedPref|\.has\(|\.opt|\.put\(|\.get\(|startsWith|endsWith|split\(|replace\(|substringAfter|substringBefore|format\(|DateTimeFormatter|ofPattern|Uri\.parse|https?://|KeyStore|Cipher|"AES|alias|const val|require\(|error\(|check\(')
out = []
for f in sorted(root.rglob("*.kt")):
    if f.name == "Tr.kt": continue
    for i, line in enumerate(f.read_text().splitlines(), 1):
        s = line.strip()
        if s.startswith("//") or s.startswith("*") or s.startswith("/*"): continue
        for m in re.finditer(lit, line):
            v = m.group(1)
            pre = line[:m.start()]
            if re.search(r'\btr(As)?\(\s*(' + lit + r'\s*,\s*)?$', pre): continue
            if v in keys: continue
            if "$" in v and not re.search(r'[A-Za-z]{3,} [A-Za-z]{2,}', re.sub(r'\$\{[^}]*\}|\$\w+', '', v)): continue
            letters = re.sub(r'\$\{[^}]*\}|\$\w+|%\d?\$?[sd]', '', v)
            if not re.search(r'[A-Za-zÄÖÜäöü]{3,}', letters): continue
            if not (' ' in letters or re.match(r'^[A-ZÄÖÜ][a-zäöü]+', letters)): continue
            if skip_ctx.search(line): continue
            out.append(f"{f.relative_to(root)}:{i}\t{v}\t{s[:160]}")
print("\n".join(out))
