import json
os_path='/home/claude/SimpleWalletCalculator/project-audit/'
d=json.load(open(os_path+'FINDINGS.json'))
F=d['findings']
cat = {'ARC':'Architecture and integration','CODE':'Code quality','LOGIC':'Money logic and tests','UX':'UI/UX','PROD':'Product','PERF':'Performance, security, reliability','RED':'Red team (new)','SYN':'Synthesis (new)','ADD':'Add-on checks (A11)','INV1':'Inventory: shell, Home, Budget, entry points (A12)','INV2':'Inventory: + sheet, Money, sheets (A13)','INV3':'Inventory: Settings and the rest (A14)'}
L=[]
L.append('# 02 Full audit (final synthesis)\n')
from collections import Counter
n=len(F); ag=sum(1 for f in F if not f['id'].startswith('SYN')); mg=sum(1 for f in F if f['final_status']=='MERGED'); rj=sum(1 for f in F if f['final_status']=='REJECTED')
L.append(f'Baseline `9f591de`. Source of truth for every field: `FINDINGS.json`. {n} findings in total ({ag} from agents A01-A06, A10 and the add-on agents A11-A14, {n-ag} from the synthesis). {n-mg-rj} stay open; {mg} were merged and {rj} rejected.\n')
L.append('Update pass (same day, fresh context): 46 findings were added from A11 (ADD, six extra checks) and the button-by-button inventory A12-A14 (INV1, INV2, INV3), and A11\'s owner-decision flags were checked against project memory. Agent fields `type` and `severity` keep the agent\'s value; the synthesis value is in `type_final` and `severity_final` (marked * below).\n')
L.append('How to read this: `Sev` is the final severity (the synthesis changed it where marked with *). `Status` is the synthesis verdict. "Item N" = decision page item N (`mockups/decision-page.html`); every UI change waits for the owner\'s pick.\n')
L.append('The app was never run (Android SDK blocked). "From source" means read, not seen. Core behaviour was run in JVM tests (see `09_TESTING_AND_VERIFICATION.md`).\n')
for p in ['P1','P2','P3']:
    L.append(f'\n## {p}\n')
    for pre,name in cat.items():
        rows=[f for f in F if f['priority']==p and f['final_status']!='MERGED' and f['id'].split('-')[0]==pre]
        if not rows: continue
        L.append(f'\n### {name}\n\n| Id | Sev | Type | Conf | Status | Title | Item |\n|---|---|---|---|---|---|---|')
        for f in rows:
            sev=f['severity_final']+('*' if f['severity_final']!=f['severity'] else '')
            typ=f['type_final']+('*' if f['type_final']!=f['type'] else '')
            it=', '.join(str(i) for i in f['decision_items']) or '-'
            L.append(f"| {f['id']} | {sev} | {typ} | {f['confidence']} | {f['final_status']} | {f['title'].replace('|','/')} | {it} |")
L.append('\n## Changes the synthesis made to agent ratings\n\n| Id | Change | Why |\n|---|---|---|')
for f in F:
    if f['severity_final']!=f['severity'] or f['type_final']!=f['type']:
        ch=[]
        if f['severity_final']!=f['severity']: ch.append(f"{f['severity']} -> {f['severity_final']}")
        if f['type_final']!=f['type']: ch.append(f"{f['type']} -> {f['type_final']}")
        L.append(f"| {f['id']} | {'; '.join(ch)} | {f['status_reason'].replace('|','/')} |")
L.append('\n## Merged findings (nothing was dropped)\n\n| Id | Merged into | Reason |\n|---|---|---|')
for f in F:
    if f['final_status']=='MERGED':
        L.append(f"| {f['id']} | {f['merged_into']} | {f['status_reason'].replace('|','/')} |")
L.append('\n## Rejected findings\n\n| Id | Title | Reason |\n|---|---|---|')
for f in F:
    if f['final_status']=='REJECTED':
        L.append(f"| {f['id']} | {f['title'].replace('|','/')} | {f['status_reason'].replace('|','/')} |")
L.append('\nNo other finding was rejected. Where a claim was overstated, the severity or type was lowered instead (table above). UNVERIFIED (need a device): ' + ', '.join(f['id'] for f in F if f['final_status']=='UNVERIFIED') + '.\n')
L.append('\n## Owner-decision check (update pass)\n\nA11 compared every finding with the owner\'s recorded decisions (project memory). The synthesis read each quoted memory line itself. Verdicts are in the status reasons; short list:\n')
for f in F:
    if 'Owner-decision check' in f['status_reason'] or 'REJECTED in the update pass' in f['status_reason']:
        r=f['status_reason']; k=r.find('Owner-decision check'); k = k if k>=0 else r.find('REJECTED in the update pass')
        L.append(f"- **{f['id']}**: {r[k:]}")
L.append('\n## Status reasons for P1 findings\n')
for f in F:
    if f['priority']=='P1':
        L.append(f"- **{f['id']}** ({f['title']}): {f['status_reason']}")
open(os_path+'02_FULL_AUDIT.md','w').write('\n'.join(L)+'\n')
