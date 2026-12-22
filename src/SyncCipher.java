package dev.fluxwave.browser;

import java.io.*;
import java.util.*;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.*;

final class SyncCipher {
  static final int MAX = 8*1024*1024;
  private static final byte[] MAGIC = {'F','L','U','X',2};

  static byte[] read(InputStream input) throws IOException {
    if (input == null) throw new IOException();
    try (InputStream in = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      byte[] buffer = new byte[16384];
      for (int n; (n=in.read(buffer))!=-1;) {
        if (out.size()+n>MAX) throw new IOException("File too large");
        out.write(buffer,0,n);
      }
      return out.toByteArray();
    }
  }

  static byte[] crypt(boolean seal, byte[] bytes, char[] pass) throws Exception {
    byte[] header = new byte[33];
    if (seal) {
      if (bytes.length>MAX-49) throw new IOException("Library too large");
      new SecureRandom().nextBytes(header);
      System.arraycopy(MAGIC,0,header,0,MAGIC.length);
    } else {
      if (bytes.length<49 || bytes.length>MAX || !Arrays.equals(MAGIC,Arrays.copyOf(bytes,5)))
        throw new IOException("Invalid sync document");
      System.arraycopy(bytes,0,header,0,33);
    }
    PBEKeySpec spec = new PBEKeySpec(pass,Arrays.copyOfRange(header,5,21),600000,256);
    byte[] key = null;
    try {
      key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(seal ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),
          new GCMParameterSpec(128,header,21,12));
      c.updateAAD(header);
      if (!seal) return c.doFinal(bytes,33,bytes.length-33);
      byte[] data = c.doFinal(bytes);
      byte[] file = Arrays.copyOf(header,33+data.length);
      System.arraycopy(data,0,file,33,data.length);
      return file;
    } finally {
      spec.clearPassword();
      if (key!=null) Arrays.fill(key,(byte)0);
    }
  }
}
