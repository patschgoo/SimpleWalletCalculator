#!/usr/bin/env python3
"""A04: dump the DE map of app/.../ui/Tr.kt as JSON {en_or_id: de}. Usage: python3 -I de_dict.py <repo> > de.json"""
import re, sys, json, pathlib
t = (pathlib.Path(sys.argv[1]) / "app/src/main/java/app/simplewallet/ui/Tr.kt").read_text()
lit = r'"((?:[^"\\]|\\.)*)"'
body = t.split("private val DE")[1]
d = {}
def un(x):
    x = re.sub(r'\\u([0-9a-fA-F]{4})', lambda m: chr(int(m.group(1), 16)), x)
    return x.replace('\\$', '$').replace('\\"', '"').replace('\\n', '\n').replace('\\\\', '\\')
for m in re.finditer(r'^\s*' + lit + r'\s+to\s+' + lit, body, re.M):
    k, v = un(m.group(1)), un(m.group(2))
    d[k] = v
json.dump(d, sys.stdout, ensure_ascii=False, indent=0)
