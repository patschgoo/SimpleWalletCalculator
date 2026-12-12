import re, json, os, sys
UI='/home/claude/SimpleWalletCalculator/app/src/main/java/app/simplewallet/ui'
tr_src=open(UI+'/Tr.kt').read()
lit=r'"((?:[^"\\]|\\.)*)"'
DE={}
for m in re.finditer(r'^\s*'+lit+r'\s+to\s+'+lit, tr_src, re.M):
    DE[m.group(1)]=m.group(2)
def unesc(s): return s.replace('\\$','$').replace('\\"','"').replace('\\n','\n')
def match_paren(t,i):
    # t[i]=='(' ; return index of matching ')'
    depth=0; j=i; ins=False
    while j<len(t):
        c=t[j]
        if ins:
            if c=='\\': j+=2; continue
            if c=='"': ins=False
        else:
            if c=='"': ins=True
            elif c in '([{': depth+=1
            elif c in ')]}':
                depth-=1
                if depth==0: return j
        j+=1
    return len(t)-1
def labels(expr):
    out=[]
    for m in re.finditer(r'\btrAs\(\s*'+lit+r'\s*,\s*'+lit, expr):
        i,en=m.group(1),m.group(2); out.append((unesc(en), unesc(DE.get(i, DE.get(en,en)))))
    for m in re.finditer(r'\btr\(\s*'+lit, expr):
        en=m.group(1); out.append((unesc(en), unesc(DE.get(en,en))))
    return out
def first_arg(args):
    depth=0; ins=False
    for k,c in enumerate(args):
        if ins:
            if c=='"' and args[k-1]!='\\': ins=False
            continue
        if c=='"': ins=True
        elif c in '([{': depth+=1
        elif c in ')]}': depth-=1
        elif c==',' and depth==0: return args[:k]
    return args
sites=[]
for fn in sorted(os.listdir(UI)):
    if not fn.endswith('.kt') or fn=='Tr.kt': continue
    t=open(UI+'/'+fn).read()
    for m in re.finditer(r'\b(BigButton|SoftButton|Segmented|Pill)\(', t):
        kind=m.group(1); i=m.end()-1; j=match_paren(t,i); args=t[i+1:j]
        line=t.count('\n',0,m.start())+1
        if kind=='Segmented':
            fa=first_arg(args)
            fs=re.search(r'fontSize\s*=\s*([0-9.]+)\.sp', args); fit='fitLabels = true' in args
            sites.append(dict(file=fn,line=line,kind=kind,labels=labels(fa),n=len(labels(fa)),fontSize=float(fs.group(1)) if fs else 13.0,fit=fit,args=args[:300]))
        else:
            fa=first_arg(args)
            sites.append(dict(file=fn,line=line,kind=kind,labels=labels(fa),weighted='weight(1f)' in args,args=args[:200]))
json.dump(sites,open('/tmp/A11-fit/sites.json','w'),ensure_ascii=False,indent=0)
print(len(sites), sum(1 for s in sites if s['kind']=='Segmented'))
json.dump(DE,open('/tmp/A11-fit/de.json','w'),ensure_ascii=False)
