import sys,glob,re,html
import xml.etree.ElementTree as ET
pat=sys.argv[1] if len(sys.argv)>1 else '*Audit*'
for p in sorted(glob.glob('/tmp/audit-run/A03/core/build/test-results/test/TEST-'+pat+'.xml')):
    r=ET.parse(p).getroot()
    print('==',r.get('name'),'tests',r.get('tests'),'fail',r.get('failures'),'err',r.get('errors'))
    for tc in r.findall('testcase'):
        f=tc.find('failure')
        print(('FAIL ' if f is not None else 'ok   ')+tc.get('name'))
        if f is not None: print('   ',(f.get('message') or '')[:300].replace('\n',' | '))
    so=r.find('system-out')
    if so is not None and so.text: print(so.text)
