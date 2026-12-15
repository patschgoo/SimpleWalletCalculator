import json,os
ROOT=os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
F=json.load(open(os.path.join(ROOT,'FINDINGS.json')))
f={x['id']:x for x in F['findings']}
cat={}
for c in F['clusters']:
    for i in c['finding_ids']: cat.setdefault(i,c['id'])
CATS=[("RC-01","Partner sharing"),("RC-03","Money in, bank import and notifications (bank-parser items carry no cluster)"),("RC-02","Month start"),("RC-04","Cash bills"),
      ("RC-05","Linked entries, borrowed, trades, split"),("RC-06","Budget numbers (what counts as spent)"),("RC-07","Product, Help, Settings, process"),
      ("RC-08","Background surfaces, intents, side state"),("BK","Backups and export"),("RC-09","German text, layout, accessibility")]
BK={"SEC-002","DATA-014","SEC-010","DATA-013","SEC-009","LOGIC-116"}
for i in BK: cat[i]="BK"
for i in ["SEC-008","LOGIC-117","LOGIC-118","PROD-206"]: cat[i]="RC-03"
for i in ["ARC-013"]: cat[i]="RC-08"
for i in ["PROD-207","PROD-213"]: cat[i]="RC-07"
for i in ["UX-012"]: cat[i]="RC-09"
L=[]
def esc(s): return s.replace("|","/").replace("\n"," ")
for cid,name in CATS:
    rows=[x for x in F['findings'] if cat.get(x['id'])==cid and x['final_status']!='MERGED']
    rows.sort(key=lambda x:(x['priority'],x['id']))
    L.append(f"\n### {name} ({cid if cid!='BK' else 'no cluster'})\n\n| Pri | ID | Type / Sev / Conf | Status | Title | Decision |\n|---|---|---|---|---|---|")
    for x in rows:
        L.append(f"| {x['priority']} | {x['id']} | {x['type']} / {x['severity']} / {x['confidence']} | {x['final_status']} | {esc(x['title'])} | {x.get('decision_ref') or '—'} |")
missing=[x['id'] for x in F['findings'] if x['id'] not in cat]
assert not missing, missing
L.append("\n## Merged findings (16) and rejected findings (0)\n\nNo finding was rejected. The red team challenged every HIGH finding, and each one reproduced; disagreements changed only type or severity (SEC-002, PROD-201, PROD-209). Merged findings keep their IDs in FINDINGS.json:\n\n| ID | Merged into | Reason |\n|---|---|---|")
for x in F['findings']:
    if x['final_status']=='MERGED':
        tgt=x['status_reason'].split('MERGED into ')[1].split(':')[0].split(' ')[0]
        L.append(f"| {x['id']} | {tgt} | {esc(x['status_reason'].split(':',1)[1].strip())} |")
L.append("\n## Status and type changes made by the synthesis\n\n| ID | Change | Why |\n|---|---|---|")
for i,ch,why in [("SEC-002","DEFECT → RISK (HIGH kept)","The feature dates from 14 Dec, so nothing fails yet. It will fail exactly when a lost phone needs the backup."),
 ("PROD-201","HIGH → MEDIUM, still P1","Only fresh installs are affected, but the partner's phone is one. The fix is one line."),
 ("PROD-209","HIGH → MEDIUM, conditional","There is no stated Play Store plan, and the policy points were not fetched. Turned into an owner question."),
 ("SEC-003","confidence MEDIUM → LOW, PARTIALLY_CONFIRMED","The auto-backup path warns every day when its folder is gone, so 'silent' is overstated."),
 ("LOGIC-120","decision_ref D-09 → D-21","D-09 covers currency favourites, D-21 covers entry favourites (red team)."),
 ("DATA-004/005/010/012/013/014, LOGIC-114","Repaired field order; decision_ref set","Agent JSON had effort, regression_risk, verification, related and decision_ref shifted by one field.")]:
    L.append(f"| {i} | {ch} | {why} |")
open("/tmp/02_tables.md","w").write("\n".join(L)+"\n")
print(len(L))
