"""Browser tests with mocked device responses. No TV is contacted.
Run: python3 tests/test_panel.py (requires playwright and chromium).
"""
import copy
import json
import os
from pathlib import Path
from playwright.sync_api import sync_playwright

BASE = os.environ.get('SHELBY_PANEL_URL', 'http://127.0.0.1:3000')
OUT = Path(os.environ.get('SHELBY_TEST_OUTPUT', '/workspace/shelby-delivery'))
OUT.mkdir(parents=True, exist_ok=True)
FIXTURE = {
 'active': 'child-1', 'profiles': [{'id':'child-1','name':'Aisyah','age':7,'minutes':60,'usedMs':1200000,'bonus':0,'day':'2026-11-30'}],
 'apps': [{'package':'tv.test.youtube','name':'YouTube','rule':{'enabled':True,'quiz':True,'locked':False}}, {'package':'tv.test.netflix','name':'Netflix','rule':{}}],
 'monitor':True, 'bedEnabled':False, 'bedStart':'21:00','bedEnd':'07:00',
 'requests':[{'id':'request-1','child':'child-1','name':'Aisyah','day':'2026-11-30','status':'pending'}],
 'messages':[],
 'prayer':{'zone':'WLY01','today':{'date':'30-Nov-2026','fajr':'05:43:00','dhuhr':'13:02:00','asr':'16:24:00','maghrib':'19:02:00','isha':'20:14:00'},'updated':0,'audio':False,'enabled':False,'exact':True}
}

with sync_playwright() as p:
 browser=p.chromium.launch(executable_path=os.environ.get('SHELBY_BROWSER','/usr/bin/chromium'), headless=True, args=['--no-sandbox'])
 for width,height in [(390,844),(1440,1000)]:
  page=browser.new_page(viewport={'width':width,'height':height},device_scale_factor=1)
  state=copy.deepcopy(FIXTURE);calls=[];errors=[]
  page.on('pageerror', lambda e: errors.append(str(e)))
  def handle(route):
   path=route.request.url.split('/api/')[1]
   body=route.request.post_data_json if route.request.method=='POST' and path!='audio' else None
   calls.append((path,body))
   if path=='pair': result={'token':'test-token-abcdefghijklmnopqrstuvwxyz0123456789'}
   elif path=='state':result=state
   else:
    if path=='config' and body.get('action')=='request':state['requests'][0]['status']='approved';state['profiles'][0]['bonus']=15
    if path=='message':state['messages'].append({'id':'m1','text':body['text'],'read':False})
    result={'ok':True}
   route.fulfill(status=200,content_type='application/json',body=json.dumps(result))
  page.route('**/api/**',handle)
  page.goto(BASE)
  assert page.locator('#pair').is_visible()
  page.locator('#code').fill('123456');page.get_by_role('button',name='Sambungkan iPhone').click()
  page.locator('#dashboard').wait_for(state='visible')
  assert page.locator('#remaining').inner_text()=='40 min'
  assert page.evaluate('document.documentElement.scrollWidth <= window.innerWidth'), 'horizontal overflow'
  page.screenshot(path=str(OUT/f'panel-{width}.png'),full_page=True)
  page.get_by_role('button',name='Luluskan',exact=True).click()
  page.wait_for_function("document.getElementById('remaining').textContent === '55 min'")
  page.locator('[data-tab="apps"]').click()
  page.locator('#app-list').get_by_label('Kunci',exact=True).first.check()
  page.wait_for_timeout(200)
  assert any(path=='config' and body.get('action')=='rule' and body['locked'] for path,body in calls if body)
  page.locator('[data-tab="solat"]').click()
  assert page.locator('#prayer-times').get_by_text('05:43',exact=True).is_visible()
  page.locator('#zone').fill('SGR01');page.get_by_role('button',name='Ambil jadual bulan ini').click();page.wait_for_timeout(150)
  assert any(path=='prayer' and body.get('zone')=='SGR01' for path,body in calls if body)
  page.locator('[data-tab="remote"]').click()
  page.get_by_role('button',name='Vol +',exact=True).click();page.wait_for_timeout(150)
  assert any(path=='remote' and body.get('action')=='volumeUp' for path,body in calls if body)
  page.locator('#message').fill('<img src=x onerror=alert(1)> Jom makan')
  page.get_by_role('button',name='Hantar ke TV',exact=True).click();page.wait_for_timeout(150)
  assert page.locator('#messages img').count()==0
  assert 'Jom makan' in page.locator('#messages').inner_text()
  page.screenshot(path=str(OUT/f'panel-remote-{width}.png'),full_page=True)
  assert not errors, errors
  page.get_by_role('button',name='Lupakan padanan iPhone ini').click()
  assert page.locator('#pair').is_visible()
  page.close()
 browser.close()
print('PASS: pairing, quotas, approvals, app locks, prayer zone, remote, message escaping, logout, and responsive layout at 390px / 1440px. Device API mocked.')
