package dev.fluxwave.browser;

import java.io.*;
import java.nio.file.*;
import java.util.zip.*;

public class VerifyEngine {
  public static void main(String[] args) throws Exception {
    try(ZipFile base=args.length>2?new ZipFile(args[2]):null) {
      EnginePackage.Assets assets=name->{
        if(base!=null) return base.getInputStream(base.getEntry("assets/"+name));
        return new FileInputStream((name.startsWith("engine/")?"recipes/":"assets/")+name);
      };
      for(String abi:new String[]{"arm64-v8a","armeabi-v7a","x86_64"}) {
        EnginePackage plan=new EnginePackage(abi,assets);
        File aar=new File(args[0],"geckoview-"+abi+".aar");
        File original=new File(args[1],"Flux-2.2.2-Engine-"+abi+".apk");
        File out=new File("build/check-engine.apk");
        plan.assemble(aar,out,p->{});
        if(Files.mismatch(original.toPath(),out.toPath())!=-1 || !plan.ready(out,p->{}))
          throw new AssertionError("Bad reconstruction");
        System.out.println(abi+" byte match "+plan.apkHash);
        try(RandomAccessFile file=new RandomAccessFile(out,"rw")) { file.writeInt(0); }
        if(plan.ready(out,p->{})) throw new AssertionError("Corrupt APK accepted");
        out.delete();
        if(abi.equals("arm64-v8a")) {
          File sample=new File("build/damaged.aar");
          Files.copy(aar.toPath(),sample.toPath(),StandardCopyOption.REPLACE_EXISTING);
          try(RandomAccessFile file=new RandomAccessFile(sample,"rw")) { file.seek(50000); int v=file.read(); file.seek(50000); file.write(v^1); }
          try { plan.assemble(sample,out,p->{}); throw new AssertionError("Corrupt source accepted"); }
          catch(IOException expected) { if(!expected.getMessage().contains("Mozilla")) throw expected; }
          sample.delete();
          try { plan.assemble(aar,out,p->{if(p>=90) throw new InterruptedIOException();}); throw new AssertionError("Cancellation ignored"); }
          catch(InterruptedIOException expected) { if(out.exists()) throw new AssertionError("Incomplete output retained"); }
          System.out.println("Damaged source, altered APK and cancellation checks passed");
        }
      }
    }
  }
}
