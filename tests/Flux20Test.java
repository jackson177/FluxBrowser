package dev.fluxwave.browser;

import java.io.*;
import java.util.*;
import javax.crypto.AEADBadTagException;
import static java.nio.charset.StandardCharsets.UTF_8;

public class Flux20Test {
  static void check(boolean yes) { if(!yes) throw new AssertionError(); }
  public static void main(String[] args) throws Exception {
    byte[] data="{\"saved\":[[\"اختبار\",\"https://example.org\",1]],\"reading\":[]}".getBytes(UTF_8);
    char[] pass="A long local test passphrase".toCharArray();
    byte[] sealed=SyncCipher.crypt(true,data,pass);
    check(!Arrays.equals(sealed,SyncCipher.crypt(true,data,pass)));
    check(Arrays.equals(data,SyncCipher.crypt(false,SyncCipher.read(new ByteArrayInputStream(sealed)),pass)));
    try { SyncCipher.crypt(false,sealed,"different secret".toCharArray()); throw new AssertionError(); }
    catch(AEADBadTagException expected) {}
    sealed[sealed.length-1]^=1;
    try { SyncCipher.crypt(false,sealed,pass); throw new AssertionError(); }
    catch(AEADBadTagException expected) {}
    try { SyncCipher.read(new ByteArrayInputStream(new byte[SyncCipher.MAX+1])); throw new AssertionError(); }
    catch(IOException expected) {}
    String body="The mountain rescue team opened a shelter. The shelter has room for ten people. A visitor ordered an apple pie.";
    check(PageRanker.extract(body,"How many people?",2).contains("ten people"));
    check(PageRanker.extract(body,"cars",3).isEmpty());
    check(PageRanker.extract(body,"",2).split("•").length==3);
    check(PageRanker.extract("يقع هذا المتحف في وسط بغداد. المبنى مفتوح يوم الجمعة.","المتحف",1).contains("بغداد"));
    check(PageRanker.extract("","",4).isEmpty());
    System.out.println("PASS encrypted file, tampering, wrong key, size cap, offline ranking and Arabic");
  }
}
