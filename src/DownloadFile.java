package dev.fluxwave.browser;

import android.net.Uri;
import android.webkit.MimeTypeMap;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resolve the suggested name independently of Android's generic binary fallback. */
final class DownloadFile {
  final String name, type;
  final boolean uncertain;
  static final Pattern FILE = Pattern.compile(
      "(?i)(?:^|;)\\s*filename(\\*?)\\s*=\\s*(?:\"((?:\\\\.|[^\"\\\\])*)\"|([^;]*))");
  static final Pattern EXT = Pattern.compile("\\.([a-zA-Z0-9][a-zA-Z0-9_+-]{0,18})$");
  static final String[][] FORMATS = {
    {"apk","application/vnd.android.package-archive"}, {"pdf","application/pdf"},
    {"zip","application/zip","application/x-zip-compressed","application/x-zip"},
    {"rar","application/vnd.rar","application/x-rar-compressed","application/x-rar"},
    {"7z","application/x-7z-compressed"}, {"gz","application/gzip","application/x-gzip"},
    {"tar","application/x-tar"}, {"xz","application/x-xz"}, {"torrent","application/x-bittorrent"},
    {"jpg","image/jpeg","image/jpg","image/pjpeg"}, {"png","image/png","image/x-png"},
    {"gif","image/gif"}, {"svg","image/svg+xml"}, {"webp","image/webp"},
    {"avif","image/avif"}, {"heic","image/heic"}, {"ico","image/x-icon"},
    {"mp4","video/mp4","application/mp4"}, {"webm","video/webm"}, {"mov","video/quicktime"},
    {"mkv","video/x-matroska"}, {"m4a","audio/mp4","audio/x-m4a"},
    {"mp3","audio/mpeg","audio/mp3"}, {"wav","audio/wav","audio/x-wav"},
    {"flac","audio/flac"}, {"ogg","audio/ogg"}, {"opus","audio/opus"},
    {"txt","text/plain"}, {"csv","text/csv"}, {"html","text/html"}, {"json","application/json"},
    {"epub","application/epub+zip"}, {"docx","application/vnd.openxmlformats-officedocument.wordprocessingml.document"},
    {"xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"},
    {"pptx","application/vnd.openxmlformats-officedocument.presentationml.presentation"}
  };

  static String clean(String raw) {
    if (raw == null) return "";
    String leaf = raw.substring(Math.max(raw.lastIndexOf('/'),raw.lastIndexOf('\\')) + 1);
    return leaf.replaceAll("[\\p{Cc}\\p{Cf}<>:\"|?*]", "_")
        .replaceAll("^[.\\s]+|[.\\s]+$", "");
  }

  static String bounded(String name) {
    String ext = suffix(name);
    String end = ext.isEmpty() ? "" : name.substring(name.length()-1-ext.length());
    int limit = 215 - end.length();
    String base = name.substring(0,name.length()-end.length());
    if (base.getBytes(StandardCharsets.UTF_8).length <= limit) return name;
    int pos=0, bytes=0;
    while (pos<base.length()) {
      int c = base.codePointAt(pos);
      bytes += c<128 ? 1 : c<2048 ? 2 : c<65536 ? 3 : 4;
      if (bytes>limit) break;
      pos+=Character.charCount(c);
    }
    return base.substring(0,pos) + end;
  }

  static String headerName(String disposition) {
    if (disposition == null) return "";
    Matcher m = FILE.matcher(disposition);
    String fallback = "";
    while (m.find()) {
      String value = m.group(2) == null ? m.group(3).trim() : m.group(2).replace("\\\"", "\"");
      if (!m.group(1).isEmpty()) {
        int first = value.indexOf(39), last = value.indexOf(39, first+1);
        if (first > 0 && last > first) {
          try {
            String decoded = java.net.URLDecoder.decode(value.substring(last+1).replace("+","%2B"),
                value.substring(0,first));
            if (!clean(decoded).isEmpty()) return clean(decoded);
          } catch (Exception ignored) {}
        }
      } else {
        if (value.startsWith("'") && value.endsWith("'") && value.length()>1)
          value=value.substring(1,value.length()-1);
        fallback = clean(value.matches(".*%[0-9a-fA-F]{2}.*") ? Uri.decode(value) : value);
      }
    }
    return fallback;
  }

  static String suffix(String name) {
    Matcher m = EXT.matcher(name);
    return m.find() ? m.group(1).toLowerCase(Locale.ROOT) : "";
  }

  static String media(String type) {
    if (type == null) return "";
    String m = type.split(";",2)[0].trim().toLowerCase(Locale.ROOT);
    if (m.matches("(application|binary)/(x-)?(octet-stream|binary|force-download|download|unknown|octetstream|stream|x-download)") ||
        !m.matches("[a-z0-9.+-]+/[a-z0-9.+_-]+")) return "";
    return m;
  }

  static String typeOf(String name, String fallback) {
    String ext = suffix(name);
    if ("jpeg".equals(ext)) ext="jpg";
    for (String[] format : FORMATS) if (ext.equals(format[0])) return format[1];
    String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
    return media(mime).isEmpty() ? media(fallback) : mime;
  }

  static String extension(String mime) {
    if (mime.isEmpty()) return "";
    for (String[] format : FORMATS)
      for (int i=1; i<format.length; i++) if (mime.equals(format[i])) return format[0];
    String ext=MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
    return ext == null || "bin".equals(ext) ? "" : ext;
  }

  static boolean endpoint(String ext) {
    return ext.matches("php[0-9]?|aspx?|ashx|jsp|cgi|do|action|cfm|svc");
  }

  static boolean useful(String value) {
    String ext = suffix(value);
    return !ext.isEmpty() && !endpoint(ext) && !ext.equals("bin") && !ext.equals("dat")
        && !ext.matches("[0-9]{4,}");
  }

  static String fromLink(String url) {
    Uri uri=Uri.parse(url);
    String path=clean(uri.getLastPathSegment());
    if (useful(path) && !typeOf(path,"").isEmpty()) return path;
    String hint = "";
    for (String key : new String[]{"response-content-disposition","filename","fileName","file_name",
        "filename*","download","file","name","attachment","title","path"}) {
      String arg=uri.getQueryParameter(key);
      if (arg==null || arg.length()>2048) continue;
      String candidate = key.equals("response-content-disposition") ? headerName(arg) : clean(arg);
      if (useful(candidate)) return candidate;
      if (hint.isEmpty() && !candidate.matches("(?i)true|false|[0-9]+")) hint=candidate;
    }
    if (path.matches("(?i)download|file|view|attachment|raw|media|original")) {
      java.util.List<String> parts = uri.getPathSegments();
      if (parts.size()>1) {
        String prior=clean(parts.get(parts.size()-2));
        if (useful(prior)) return prior;
      }
    }
    return !hint.isEmpty() && !useful(path) ? hint : path;
  }

  DownloadFile(String url, String cd, String rawType, String original) {
    String mime=media(rawType), ext=extension(mime);
    String server=headerName(cd), link=fromLink(url);
    if (!useful(link) && useful(original)) link=original;
    String value=server.isEmpty() ? link : server;
    if (value.isEmpty()) value="download";
    String old=suffix(value);
    if (endpoint(old)) {
      value=value.substring(0,value.length()-old.length()-1);
      old="";
    }
    if (!useful(value)) {
      String preferred = useful(link) ? suffix(link) : ext;
      if (!preferred.isEmpty()) {
        if (old.equals("bin") || old.equals("dat"))
          value=value.substring(0,value.length()-old.length()-1);
        value+="."+preferred;
      }
    } else if (server.isEmpty() && !ext.isEmpty() && typeOf(value,"").isEmpty()
        && !old.matches("xapk|apks|apkm|aab|iso|img|rom|dmg|exe|msi|obb|part|[0-9]{3}")) {
      value+="."+ext;
    }
    name=bounded(value);
    type=typeOf(name,mime);
    uncertain=!useful(name) && type.isEmpty();
  }

  // Only request headers. Never consume a single-use download with a second GET.
  DownloadFile lookup(String url, String agent, String cookie) {
    try {
      URL target=new URL(url);
      for (int i=0;i<4;i++) {
        HttpURLConnection c=(HttpURLConnection)target.openConnection();
        try {
          c.setRequestMethod("HEAD");
          c.setInstanceFollowRedirects(false);
          c.setConnectTimeout(2200);
          c.setReadTimeout(2500);
          if(agent!=null)c.setRequestProperty("User-Agent",agent);
          if(cookie!=null)c.setRequestProperty("Cookie",cookie);
          int code=c.getResponseCode();
          if(code>=300 && code<400) {
            String location=c.getHeaderField("Location");
            if(location==null)break;
            URL next=new URL(target,location);
            if(!next.getProtocol().matches("https?") || next.getUserInfo()!=null
                || (target.getProtocol().equals("https") && next.getProtocol().equals("http"))) break;
            if(!next.getHost().equalsIgnoreCase(target.getHost()) || next.getPort()!=target.getPort()
                || !next.getProtocol().equals(target.getProtocol())) cookie=null;
            target=next;
            continue;
          }
          if(code>=200 && code<300) {
            String disposition=c.getHeaderField("Content-Disposition");
            String content=c.getHeaderField("Content-Type");
            if("text/html".equals(media(content)) && headerName(disposition).isEmpty()) break;
            DownloadFile found=new DownloadFile(target.toString(),disposition,content,name);
            if(!found.uncertain || !headerName(disposition).isEmpty()) return found;
          }
          break;
        } finally { c.disconnect(); }
      }
    } catch (Exception unavailable) {}
    return this;
  }
}
