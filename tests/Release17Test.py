"""Static regression checks for Flux 1.7 source changes."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

base = Path(__file__).resolve().parents[1]
source = (base / "src/Main.java").read_text()
news = (base / "src/News.java").read_text()
manifest = ET.parse(base / "AndroidManifest.xml").getroot()
a = "{http://schemas.android.com/apk/res/android}"

assert manifest.get(a + "versionCode") == "17"
assert manifest.get(a + "versionName") == "1.7"
quick = next(x for x in manifest.findall("application/activity") if x.get(a + "name") == ".QuickPage")
assert quick.get(a + "excludeFromRecents") == "true"
assert quick.get(a + "launchMode") == "singleTask"

# Discover image parsing and persistent article-image caching.
assert '"media:content", "enclosure", "media:thumbnail"' in news
assert '"content:encoded", "description"' in news
assert "data-src" in news and "srcset" in news
assert "news-image-" in source and "2592000000L" in source
assert "newsParser17" in source
assert "21600000L" in source  # Six-hour feed freshness.

# The Home segmented selector and horizontal favorite-team fixtures.
assert '"Matches beside Pinned"' in source
assert 'text("Pinned", 14' in source and 'text("Matches", 14' in source
assert "drawMatchRail" in source and "new Rail(218, true)" in source
assert "Math.min(5, games.size())" in source
assert "matchBesidePins" in source

# Requested match-card changes and nav behavior.
assert "Some feeds unavailable" not in source
assert "Saved matches may be out of date" not in source
assert "void drawMatches" in source
assert "w.setNavigationBarColor(floating ? Color.TRANSPARENT : nav)" in source
assert "w.setNavigationBarContrastEnforced(false)" in source

# Reorderable home pills, Watch destination and tabs FAB.
assert '"Reorder shortcut pills"' in source
assert 'order("shortcutPillOrder", homePillIds.length)' in source
assert '"Watch"' in source and 'case 15:' in source and 'show("watch")' in source
assert "void entertainment()" in source
assert '"Movies", "TV series", "Streaming", "Trailers"' in source
assert 'text("New tab", 15, true)' in source
assert (base / "res/drawable/s_movie.xml").is_file()

print("PASS: Flux 1.7 manifest, Discover images/cache, Home Matches selector, match styling, floating nav, shortcut order, Watch and Tabs FAB")
