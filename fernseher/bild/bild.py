import json,os
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch(); g=b.new_page(viewport=dict(width=248,height=740),device_scale_factor=2.5); g.goto('file://'+os.path.abspath('fernbedienung.html')); g.wait_for_timeout(400)
    for n,c in(('normal',''),('hell','hell'),('druck','druck')):
        g.evaluate('c=>document.getElementById("r").className=c',c); g.screenshot(path=f'{n}.png',omit_background=True)
    open('tasten.txt','w').write('\n'.join(' '.join(map(str,t[:5])) for t in g.evaluate('T')))
    print(g.evaluate('''[...document.querySelectorAll(".t")].filter(e=>{let s=e.querySelector("span");return s&&s.getBoundingClientRect().width>e.getBoundingClientRect().width-4}).map(e=>e.textContent)'''))
