"""Exercise only built-in destinations on a disposable Android emulator."""
from pathlib import Path
import subprocess, time, re, sys
from xml.etree import ElementTree as ET

def adb(*args):
    return subprocess.check_output(['adb', *args])

def screen():
    time.sleep(.8)
    for _ in range(4):
        try:
            adb('shell','uiautomator','dump','/sdcard/screen.xml')
            tree=ET.fromstring(adb('exec-out','cat','/sdcard/screen.xml'))
            return [n.attrib for n in tree.iter('node') if n.get('package')=='dev.fluxwave.browser']
        except (subprocess.CalledProcessError,ET.ParseError):
            time.sleep(1)
    raise RuntimeError('UI dump failed')

def find(label):
    for _ in range(4):
        items=screen()
        targets=[n for n in items if label in (n['content-desc'],n['text'])]
        if targets:
            break
    assert targets,(label,[(n['text'],n['content-desc']) for n in items][:24])
    return max(targets,key=lambda n:int(re.findall(r'\d+',n['bounds'])[1]))

def tap(label):
    l,t,r,b=map(int,re.findall(r'\d+',find(label)['bounds']))
    adb('shell','input','tap',str((l+r)//2),str((t+b)//2))

def dock_area():
    # Check pixels on the actual + button, independent of shape previews.
    slot=next(n for n in screen() if n['content-desc']=='New tab')
    l,t,r,b=map(int,re.findall(r'\d+',slot['bounds']))
    png=adb('exec-out','screencap','-p')
    data=subprocess.check_output(['convert','png:-','-crop',f'{r-l}x{b-t}+{l}+{t}',
                                  '+repage','-depth','8','gray:-'],input=png)
    return sum(x>130 for x in data)

def frame(name):
    if sys.argv[1]!='light' and name!='blocked':return
    time.sleep(.7)
    png=adb('exec-out','screencap','-p')
    jpg=subprocess.check_output(['convert','png:-','-resize','432x','-quality','92','jpg:-'],input=png)
    folder=Path('test-screens')
    folder.mkdir(exist_ok=True)
    (folder / (name+'.jpg')).write_bytes(jpg)

assert adb('get-serialno').startswith(b'emulator-')
try:
    adb('shell','am','start','-W','-n','dev.fluxwave.browser/.Main')
    time.sleep(4)
    find('Search the web')
    frame('home')
    tap('Saved')
    find('Keep a page handy')
    frame('saved')
    tap('Reading list')
    find('Read it later')
    tap('Home')
    tap('New tab')
    tap('Tabs')
    find('Incognito')
    frame('tabs')
    tap('Home')
    tap('Menu')
    find('Edit shortcuts')
    assert any(n['content-desc']=='Menu' and n['selected']=='true' for n in screen())
    find('New tab')
    frame('menu')
    if not any(n['text']=='Appearance' for n in screen()):
        adb('shell','input','swipe','450','1350','450','600','350')
    tap('Appearance')
    tap('Navigation')
    tap('New tab and Search size · Standard')
    tap('New tab and Search shape · Rounded')
    rounded=dock_area()
    tap('New tab and Search shape · Squircle')
    assert find('New tab and Search shape · Squircle')['selected']=='true'
    square=dock_area()
    tap('New tab and Search size · Compact')
    compact=dock_area()
    print('New tab pixel areas',rounded,square,compact)
    assert square>rounded*1.03 and compact<square*.94, (rounded,square,compact)
    frame('shape')
    tap('New tab and Search size · Standard')
    tap('New tab and Search shape · Rounded')
    adb('shell','input','keyevent','BACK')
    find('Navigation')
    adb('shell','input','keyevent','BACK')
    find('Appearance')
    adb('shell','input','keyevent','BACK')
    find('Search the web')
    print(sys.argv[1],'navigation PASSED')
except Exception:
    frame('blocked')
    print(adb('logcat','-d','-b','crash').decode()[:1700])
    raise
