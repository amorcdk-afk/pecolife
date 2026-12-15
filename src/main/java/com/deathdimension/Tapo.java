package com.deathdimension;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpClient.Version;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import net.fabricmc.loader.api.FabricLoader;

public final class Tapo {
   private static final int[][] COLORS = new int[][]{
      {0, 100, 100}, {0, 100, 30}, {0, 100, 100}, {30, 100, 100}, {60, 100, 100}, {100, 100, 100}, {120, 100, 35}
   };
   private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "pecolife-tapo");
      t.setDaemon(true);
      return t;
   });
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4L)).version(Version.HTTP_1_1).build();
   private static String ip = "";
   private static String email = "";
   private static String password = "";
   private static String player = "";
   private static boolean enabled = false;
   private static boolean loaded = false;
   private static int lastLives = -1;
   private static volatile long pendingToken = 0L;
   private static byte[] key;
   private static byte[] sig;
   private static byte[] ivBase;
   private static int seq;
   private static String cookie;

   private Tapo() {
   }

   public static void init() {
      load();
   }

   private static void load() {
      if (!loaded) {
         loaded = true;
         Path file = FabricLoader.getInstance().getConfigDir().resolve("pecolife-tapo.json");

         try {
            if (!Files.exists(file)) {
               Files.writeString(
                  file,
                  "{\n  \"enabled\": false,\n  \"ip\": \"192.168.1.50\",\n  \"email\": \"your-tapo-account-email\",\n  \"password\": \"your-tapo-account-password\",\n  \"player\": \"\"\n}\n"
               );
               DeathDimension.LOGGER.info("Created {} - fill it in to control a Tapo light", file);
               return;
            }

            String s = Files.readString(file);
            enabled = s.matches("(?s).*\"enabled\"\\s*:\\s*true.*");
            ip = str(s, "ip");
            email = str(s, "email");
            password = str(s, "password");
            player = str(s, "player");
         } catch (Exception var2) {
            DeathDimension.LOGGER.warn("Tapo config problem: {}", var2.toString());
         }
      }
   }

   private static String str(String json, String name) {
      Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json);
      return m.find() ? m.group(1).replace("\\\"", "\"").replace("\\\\", "\\") : "";
   }

   public static void update(int lives) {
      load();
      if (enabled) {
         lives = Math.max(0, Math.min(6, lives));
         int clampedLives = lives;
         if (lives != lastLives) {
            lastLives = lives;
            POOL.execute(
               () -> {
                  for (int attempt = 0; attempt < 2; attempt++) {
                     try {
                        if (key == null) {
                           handshake();
                        }

                        int[] c = COLORS[clampedLives];
                        send(
                           "{\"method\":\"set_device_info\",\"params\":{\"device_on\":true,\"hue\":"
                              + c[0]
                              + ",\"saturation\":"
                              + c[1]
                              + ",\"brightness\":"
                              + c[2]
                              + ",\"color_temp\":0},\"requestTimeMils\":0}"
                        );
                        return;
                     } catch (Exception var3) {
                        key = null;
                        if (attempt == 1) {
                           DeathDimension.LOGGER.warn("Tapo light update failed: {}", var3.toString());
                        }
                     }
                  }
               }
            );
         }
      }
   }

   private static byte[] sha256(byte[]... parts) throws Exception {
      MessageDigest d = MessageDigest.getInstance("SHA-256");

      for (byte[] p : parts) {
         d.update(p);
      }

      return d.digest();
   }

   private static byte[] sha1(byte[] b) throws Exception {
      return MessageDigest.getInstance("SHA-1").digest(b);
   }

   private static void handshake() throws Exception {
      byte[] authHash = sha256(sha1(email.getBytes(StandardCharsets.UTF_8)), sha1(password.getBytes(StandardCharsets.UTF_8)));
      byte[] local = new byte[16];
      new SecureRandom().nextBytes(local);
      HttpResponse<byte[]> r1 = HTTP.send(
         HttpRequest.newBuilder(URI.create("http://" + ip + "/app/handshake1")).timeout(Duration.ofSeconds(5L)).POST(BodyPublishers.ofByteArray(local)).build(),
         BodyHandlers.ofByteArray()
      );
      if (r1.statusCode() == 200 && r1.body().length == 48) {
         byte[] remote = Arrays.copyOfRange(r1.body(), 0, 16);
         byte[] serverHash = Arrays.copyOfRange(r1.body(), 16, 48);
         if (!Arrays.equals(serverHash, sha256(local, remote, authHash))) {
            throw new IllegalStateException("Tapo email/password rejected by the light");
         } else {
            cookie = r1.headers().firstValue("Set-Cookie").map(c -> c.split(";")[0]).orElse("");
            HttpResponse<byte[]> r2 = HTTP.send(
               HttpRequest.newBuilder(URI.create("http://" + ip + "/app/handshake2"))
                  .timeout(Duration.ofSeconds(5L))
                  .header("Cookie", cookie)
                  .POST(BodyPublishers.ofByteArray(sha256(remote, local, authHash)))
                  .build(),
               BodyHandlers.ofByteArray()
            );
            if (r2.statusCode() != 200) {
               throw new IllegalStateException("handshake2 failed: HTTP " + r2.statusCode());
            } else {
               key = Arrays.copyOf(sha256("lsk".getBytes(StandardCharsets.UTF_8), local, remote, authHash), 16);
               byte[] iv = sha256("iv".getBytes(StandardCharsets.UTF_8), local, remote, authHash);
               ivBase = Arrays.copyOf(iv, 12);
               seq = ByteBuffer.wrap(iv, 28, 4).getInt();
               sig = Arrays.copyOf(sha256("ldk".getBytes(StandardCharsets.UTF_8), local, remote, authHash), 28);
            }
         }
      } else {
         throw new IllegalStateException("handshake1 failed: HTTP " + r1.statusCode());
      }
   }

   private static byte[] iv(int s) {
      return ByteBuffer.allocate(16).put(ivBase).putInt(s).array();
   }

   private static void send(String json) throws Exception {
      seq++;
      Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
      c.init(1, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv(seq)));
      byte[] enc = c.doFinal(json.getBytes(StandardCharsets.UTF_8));
      byte[] seqBytes = ByteBuffer.allocate(4).putInt(seq).array();
      byte[] signature = sha256(sig, seqBytes, enc);
      byte[] body = ByteBuffer.allocate(32 + enc.length).put(signature).put(enc).array();
      HttpResponse<byte[]> r = HTTP.send(
         HttpRequest.newBuilder(URI.create("http://" + ip + "/app/request?seq=" + seq))
            .timeout(Duration.ofSeconds(5L))
            .header("Cookie", cookie)
            .POST(BodyPublishers.ofByteArray(body))
            .build(),
         BodyHandlers.ofByteArray()
      );
      if (r.statusCode() != 200) {
         throw new IllegalStateException("request failed: HTTP " + r.statusCode());
      } else {
         byte[] resp = r.body();
         Cipher d = Cipher.getInstance("AES/CBC/PKCS5Padding");
         d.init(2, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv(seq)));
         String out = new String(d.doFinal(resp, 32, resp.length - 32), StandardCharsets.UTF_8);
         if (!out.contains("\"error_code\":0") && !out.contains("\"error_code\": 0")) {
            throw new IllegalStateException("light replied: " + out);
         }
      }
   }
}
