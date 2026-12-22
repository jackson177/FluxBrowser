package dev.fluxwave.browser;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.zip.*;

/** Streams a pre-signed Android update. Downloaded files are never loaded into the app. */
final class EnginePackage {
  interface Assets { InputStream open(String name) throws IOException; }
  interface Progress { void update(int percent) throws IOException; }
  final String abi,sourceHash,apkHash;
  final long sourceSize,apkSize;
  final Assets assets;
  final String plan;
  private final byte[] buffer=new byte[65536];

  EnginePackage(String abi,Assets assets) throws IOException {
    this.abi=abi;
    this.assets=assets;
    plan="engine/"+abi+".plan";
    try(BufferedReader in=reader()) {
      if(!"FLUX22".equals(in.readLine()) || !abi.equals(in.readLine())) throw new IOException("Wrong engine");
      sourceSize=Long.parseLong(in.readLine());
      sourceHash=in.readLine();
      apkSize=Long.parseLong(in.readLine());
      apkHash=in.readLine();
    }
  }
  private BufferedReader reader() throws IOException {
    return new BufferedReader(new InputStreamReader(assets.open(plan),StandardCharsets.US_ASCII));
  }
  String url() {
    String version="162.0.20261214154921",name="geckoview-"+abi;
    return "https://maven.mozilla.org/maven2/org/mozilla/geckoview/"+name+"/"+version+"/"+name+"-"+version+".aar";
  }
  private static MessageDigest digest() {
    try {return MessageDigest.getInstance("SHA-256");}
    catch(NoSuchAlgorithmException impossible) {throw new AssertionError(impossible);}
  }
  private static String hex(MessageDigest md) {
    StringBuilder h=new StringBuilder();
    for(byte b:md.digest()) h.append(Integer.toHexString((b&255)+256).substring(1));
    return h.toString();
  }
  private boolean matches(File file,long size,String hash,Progress progress,int start,int span) throws IOException {
    if(!file.isFile() || file.length()!=size) return false;
    MessageDigest md=digest();
    long done=0;
    try(InputStream in=new FileInputStream(file)) {
      for(int n;(n=in.read(buffer))!=-1;) {
        md.update(buffer,0,n);
        done+=n;
        progress.update(start+(int)(span*done/size));
      }
    }
    return done==size && hash.equals(hex(md));
  }
  boolean ready(File apk,Progress progress) throws IOException {
    return matches(apk,apkSize,apkHash,progress,0,100);
  }
  void assemble(File source,File dest,Progress progress) throws IOException {
    if(!matches(source,sourceSize,sourceHash,progress,80,5))
      throw new IOException("The Mozilla download is incomplete or changed");
    MessageDigest md=digest();
    boolean valid=false;
    long done=0;
    try {
      try(RandomAccessFile raw=new RandomAccessFile(source,"r");
          ZipFile zip=new ZipFile(source);
          BufferedReader in=reader();
          OutputStream out=new DigestOutputStream(new BufferedOutputStream(new FileOutputStream(dest),65536),md)) {
        for(int i=0;i<6;i++) in.readLine();
        for(String line;(line=in.readLine())!=null;) {
          String[] part=line.split(" ");
          int left=Integer.parseInt(part[1]);
          if(left<=0 || done+left>apkSize) throw new IOException("Invalid package length");
          InputStream stream;
          switch(part[0]) {
            case "R": raw.seek(Long.parseLong(part[2])); stream=null; break;
            case "L": stream=new GZIPInputStream(assets.open("engine/"+part[2]+".bin"),16384); break;
            case "O": stream=zip.getInputStream(zip.getEntry("assets/omni.ja")); break;
            case "A": stream=assets.open(part[2]); break;
            default: throw new IOException("Invalid package plan");
          }
          try(InputStream s=stream) {
            while(left>0) {
              int want=Math.min(left,buffer.length);
              int n=s==null ? raw.read(buffer,0,want) : s.read(buffer,0,want);
              if(n<=0) throw new EOFException();
              out.write(buffer,0,n);
              left-=n;
              done+=n;
              progress.update(85+(int)(14*done/apkSize));
            }
            if(s!=null && s.read()!=-1) throw new IOException("Extra package data");
          }
        }
      }
      if(done!=apkSize || !apkHash.equals(hex(md))) throw new IOException("Flux package verification failed");
      progress.update(100);
      valid=true;
    } finally { if(!valid) dest.delete(); }
  }
}
