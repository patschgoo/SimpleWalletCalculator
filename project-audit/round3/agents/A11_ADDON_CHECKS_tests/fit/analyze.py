import json
sites=json.load(open('sites.json')); W={(i['text'],i['w'],i['size']):i['px'] for i in json.load(open('widths.json'))}
spec={'BigButton':(700,16,32),'SoftButton':(600,14,28)}
def sub(t): return t.replace('%1$s','1.234 €').replace('%2$s','1.234 €').replace('%3$s','1.234 €').replace('%1$d','12')
groups=[]
for s in sites:
    if s['kind'] in spec and s.get('weighted'):
        if groups and groups[-1][-1]['file']==s['file'] and s['line']-groups[-1][-1]['line']<=12: groups[-1].append(s)
        else: groups.append([s])
for g in groups:
    print(f"== {g[0]['file']}:{g[0]['line']}  buttons={len(g)}")
    for s in g:
        w,size,pad=spec[s['kind']]
        for en,de in s['labels']:
            e=W[(sub(en),w,size)]+pad; d=W[(sub(de),w,size)]+pad
            print(f"   {s['kind']}:{s['line']}  EN '{en}' {e:.0f}/{(e-pad)*1.3+pad:.0f}   DE '{de}' {d:.0f}/{(d-pad)*1.3+pad:.0f}")
