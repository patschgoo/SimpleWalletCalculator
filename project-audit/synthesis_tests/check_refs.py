import json, re, os, sys
base = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
d = json.load(open(os.path.join(base, 'FINDINGS.json')))
ids = {f['id'] for f in d['findings']}; cl = {c['id'] for c in d['clusters']}
bad = []
for f in d['findings']:
    for m in f['mockups']:
        if not os.path.exists(os.path.join(base, m.split('#')[0])): bad.append(('json-mockup', f['id'], m))
    for r in f['related']:
        if re.fullmatch(r'(ARC|CODE|LOGIC|UX|PROD|PERF|RED|SYN|ADD|INV1|INV2|INV3)-\d+', r) and r not in ids: bad.append(('json-related', f['id'], r))
        if re.fullmatch(r'RC-\d+', r) and r not in cl: bad.append(('json-cluster', f['id'], r))
    if f.get('merged_into') and f['merged_into'] not in ids: bad.append(('merge', f['id'], f['merged_into']))
for c in d['clusters']:
    for i in c['finding_ids']:
        if i not in ids: bad.append(('cluster', c['id'], i))
files = ['01_EXECUTIVE_SUMMARY.md','02_FULL_AUDIT.md','03_ACTION_PLAN.md','04_ARCHITECTURE_REVIEW.md','05_UI_UX_REDESIGN.md','06_MOCKUP_INDEX.md','07_FEATURE_RECOMMENDATIONS.md','08_ROOT_CAUSE_ANALYSIS.md','09_TESTING_AND_VERIFICATION.md','10_UNRESOLVED_QUESTIONS.md']
n = 0
for fn in files:
    p = os.path.join(base, fn)
    if not os.path.exists(p): bad.append(('missing', fn, '')); continue
    s = open(p).read()
    for mm in re.finditer(r'\b((?:ARC|CODE|LOGIC|UX|PROD|PERF|RED|SYN|ADD|INV1|INV2|INV3)-\d+)\b', s):
        m = mm.group(1)
        # Round-2 ids quoted as history ("round 2 UX-6") use the old numbering and are not checked.
        if m not in ids and re.search(r'round[ -]2\W*(finding\W*)?$', s[max(0, mm.start()-20):mm.start()], re.I): continue
        n += 1
        if m not in ids: bad.append(('id', fn, m))
    for m in re.findall(r'\bRC-(\d+)\b', s):
        if f'RC-{m}' not in cl: bad.append(('rc', fn, m))
    for m in re.findall(r'`?(mockups/[A-Za-z0-9_./#-]+)', s):
        if not os.path.exists(os.path.join(base, m.split('#')[0].rstrip('.,)`'))): bad.append(('path', fn, m))
    for m in re.findall(r'(?:decision page )?items? (\d+)(?: and (\d+))?', s):
        for x in m:
            if x and not (1 <= int(x) <= 24): bad.append(('item', fn, x))
for f in ['synthesis_tests/SYNCheckTest.kt', 'synthesis_tests/SYN2CheckTest.kt']:
    if not os.path.exists(os.path.join(base, f)): bad.append(('missing', f, ''))
print('id references checked:', n, '| problems:', len(bad))
for b in bad: print(b)
sys.exit(1 if bad else 0)
