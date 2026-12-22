"""Check the release manifest and adaptive launcher resources, including the original mask."""
import hashlib,sys,zipfile
from pathlib import Path
from xml.etree import ElementTree as ET
base = Path(__file__).resolve().parents[1]
manifest = ET.parse(base/'AndroidManifest.xml')
a = '{http://schemas.android.com/apk/res/android}'
assert {'com.google.android.apps.bard','com.kokoschka.michael.weather'} <= {n.get(a+'name') for n in manifest.findall('queries/package')}
assert manifest.getroot().get(a+'versionName')=='1.3'
for ver in (26,33):
    icon=ET.parse(base/f'res/mipmap-anydpi-v{ver}/ic.xml')
    assert icon.find('background').get(a+'drawable')=='@android:color/white'
    assert icon.find('foreground').get(a+'drawable')=='@drawable/flux_color'
    if ver==33: assert icon.find('monochrome').get(a+'drawable')=='@drawable/launcher_globe'
old=ET.parse(base/'res/drawable/launcher_globe.xml')
new=ET.parse(base/'res/drawable/flux_color.xml')
assert [v.get(a+'pathData') for v in old.findall('.//path')]==[v.get(a+'pathData') for v in new.findall('.//path')]
assert len(new.findall('.//gradient'))==3
with zipfile.ZipFile(sys.argv[1]) as f:
    for key in ('s_gemini','launcher_globe','flux_color'):
        assert f'res/drawable/{key}.xml' in f.namelist()
print('PASS: 1.3 app visibility, Gemini symbol, all three wave shapes and gradients')
