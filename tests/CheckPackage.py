"""Check the nine preset destinations, adaptive icon and archive boundaries."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET
import zipfile, sys
base = Path(__file__).resolve().parents[1]
source = (base / 'src/Main.java').read_text()
pins = re.findall(r'\{"([^"]+)", "(https://[^"]+)", "([^"]+)"\}', source.split('final String[][] defaults = {')[1].split('};')[0])
assert len(pins) == 9
assert {s[1] for s in pins} == {
    'https://github.com/', 'https://www.skidrowreloaded.com/', 'https://a2zapk.dev/',
    'https://dodi-repacks.site/', 'https://gsmarena.com/', 'https://remotedesktop.google.com/access/',
    'https://www.dxomark.com/smartphones/', 'https://letsenhance.io/', 'https://apkmirror.com/'
}
attr = '{http://schemas.android.com/apk/res/android}'
for variant in [26, 33]:
    root = ET.parse(base / f'res/mipmap-anydpi-v{variant}/ic.xml')
    for tag in (['foreground','monochrome'] if variant == 33 else ['foreground']):
        assert root.find(tag).get(attr+'drawable') == ('@drawable/launcher_globe' if tag=='monochrome' else '@drawable/flux_color')
group = ET.parse(base / 'res/drawable/launcher_globe.xml').find('group')
for axis in 'XY':
    assert group.get(attr + 'scale' + axis) == '0.78'
with zipfile.ZipFile(sys.argv[1]) as package:
    assert not package.testzip()
    for _,_,key in pins:
        name = 'pin_github' if key == 'github' else 's_' + key
        assert 'res/drawable/'+name+'.xml' in package.namelist()
    assert not any(x.endswith(('.jks','.keystore')) for x in package.namelist())
print("PASS: shortcuts, resources, icon mask layers, APK archive")
