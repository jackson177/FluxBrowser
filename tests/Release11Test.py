"""Inspect the built Android manifest source and packaged 1.1 resources."""
from pathlib import Path
import sys
import zipfile
from xml.etree import ElementTree as ET

root = Path(__file__).resolve().parents[1]
manifest = ET.parse(root / 'AndroidManifest.xml').getroot()
a = '{http://schemas.android.com/apk/res/android}'
assert manifest.get(a + 'versionCode') == '11'
main = next(v for v in manifest.findall('application/activity') if v.get(a + 'name') == '.Main')
assert any(f.find('action').get(a+'name') == 'android.intent.action.PROCESS_TEXT'
           and f.find('data').get(a+'mimeType') == 'text/plain' for f in main.findall('intent-filter'))
provider = manifest.find('application/provider')
assert provider.get(a+'exported') == 'false'
assert provider.get(a+'grantUriPermissions') == 'true'
assert provider.get(a+'authorities') == manifest.get('package') + '.upgrade'
with zipfile.ZipFile(sys.argv[1]) as apk:
    icons = {Path(path).stem for path in apk.namelist() if '/w_' in path}
    for state in 'clear_day clear_night mostly_clear_night partly_cloudy_day partly_cloudy_night cloudy haze_fog_dust_smoke drizzle icy showers_rain heavy_rain flurries snow_showers_snow heavy_snow scattered_showers_day scattered_showers_night scattered_snow_showers_day scattered_snow_showers_night strong_tstorms isolated_tstorms mixed_rain_hail_sleet not_available'.split():
        assert {'w_'+state, 'w_'+state+'_dark'} <= icons
    assert not any(name.endswith(('.jks','.keystore')) for name in apk.namelist())
print('PASS: version, selected text filter, update provider, weather icons and signing key exclusion')
with zipfile.ZipFile(sys.argv[1]) as apk:
    raw = apk.read("assets/football.tsv")
    assert raw == (root / "assets/football.tsv").read_bytes()
    catalog = [line.split("\t") for line in raw.decode().splitlines()]
    assert all(len(row)==5 for row in catalog)
    leagues = {row[0] for row in catalog if row[0] == row[2]}
    assert len(leagues)==20 and len(catalog)-len(leagues)==453
    assert len({row[0] for row in catalog})==len(catalog)
    assert all(row[2] in leagues and row[1] and row[3] for row in catalog)
    assert ("83","FC Barcelona") in [(row[0],row[1]) for row in catalog]
    assert not any(path.startswith("assets/") and path.endswith((".png",".json",".jpg")) for path in apk.namelist())
print("PASS: football catalog, unique IDs and packaged assets")
with zipfile.ZipFile(sys.argv[1]) as apk:
    logos = {Path(name).stem for name in apk.namelist() if name.startswith('assets/crests/') and name.endswith('.webp')}
    assert leagues <= logos
    clubs = {club[0] for club in catalog} - leagues
    assert len(logos & clubs) == 377
    assert all(s[2] == 'esp.copa_del_rey' for s in catalog if s[0] not in logos)
    assert {'83','91','359','360'} <= logos
    for key in logos:
        image = apk.read('assets/crests/'+key+'.webp')
        assert image[:4]==b'RIFF' and image[8:12]==b'WEBP'
print("PASS: 377 clubs, 20 competitions and extra opponents")
