import json,sys
sites=json.load(open('sites.json')); W={(i['text'],i['w'],i['size']):i['px'] for i in json.load(open('widths.json'))}
def sub(t): return t.replace('%1$s','1.234 €').replace('%2$s','1.234 €').replace('%3$s','1.234 €').replace('%1$d','12')
def seg(labels, size, Wd, fit, scale):
    n=len(labels)
    widths=[W[(sub(l),600,size)]*scale+2 for l in labels]
    words=[max(W[(w,600,size)]*scale+2 for w in sub(l).split(' ') if w) for l in labels]
    gaps=8+4*(n-1)
    equalArea=(Wd-gaps)/n-4
    equal = (max(widths)<=equalArea) if fit else (max(words)<=equalArea)
    avail=Wd-gaps-12*n
    total=sum(widths)
    sc = 1 if (equal or total<=avail) else max(0.3,min(1,avail*0.97/total))
    # equal pills: text area = equalArea - 4 (2dp padding each side)
    wraps=[l for l,w in zip(labels,widths) if equal and w>equalArea-4+2]
    return equal, sc, wraps, equalArea
Wd=float(sys.argv[1]) if len(sys.argv)>1 else 324
for s in sites:
    if s['kind']!='Segmented' or s['n']<2: continue
    for lang in (0,1):
        labs=[l[lang] for l in s['labels']]
        for scale in (1.0,1.3):
            eq,sc,wr,ea=seg(labs,s['fontSize'],Wd,s['fit'],scale)
            if sc<1 or wr:
                print(f"{s['file']}:{s['line']} {'EN' if lang==0 else 'DE'} fs{s['fontSize']} x{scale} n={s['n']} fit={s['fit']} equal={eq} shrink={sc:.2f} ({s['fontSize']*scale*sc:.1f}sp) wraps={wr} | {labs}")
