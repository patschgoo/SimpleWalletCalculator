// A04: measure single strings with Inter. Usage: node measure_one.js fontsDir weight sizePx "text" ["text"...]
const fs=require('fs'),path=require('path'),{chromium}=require('playwright');
(async()=>{const [dir,w,px,...ts]=process.argv.slice(2);const f={400:'inter_regular.ttf',500:'inter_medium.ttf',600:'inter_semibold.ttf',700:'inter_bold.ttf'}[w];
const b=await chromium.launch();const p=await b.newPage();await p.setContent('<html></html>');
const r=await p.evaluate(async([b64,w,px,ts])=>{const ff=new FontFace('I',`url(data:font/ttf;base64,${b64})`,{weight:w});await ff.load();document.fonts.add(ff);const c=document.createElement('canvas').getContext('2d');c.font=`${w} ${px}px I`;return ts.map(t=>[t,c.measureText(t).width.toFixed(1)]);},[fs.readFileSync(path.join(dir,f)).toString('base64'),w,+px,ts]);
for(const [t,v] of r) console.log(v+'\t'+t);await b.close();})();
