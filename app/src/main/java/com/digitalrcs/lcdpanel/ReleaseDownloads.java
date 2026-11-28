package com.digitalrcs.lcdpanel;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.IntConsumer;
import org.json.*;

/** Public GitHub metadata and size/hash-verified downloads. No credentials. */
public final class ReleaseDownloads {
  public static final String APP = "digitalrcs/LCDPanelStudioAndroid",
      ART = "digitalrcs/LCDPanelStudio";

  public static final class Asset {
    public final String name, url, sha256;
    public final long size;

    Asset(String name, String url, String sha256, long size) {
      this.name = name;
      this.url = url;
      this.sha256 = sha256;
      this.size = size;
    }
  }

  public static final class Release {
    public final String tag;
    public final Asset apk;
    public final ReleaseVersion version;

    Release(String tag, Asset apk, ReleaseVersion version) {
      this.tag = tag;
      this.apk = apk;
      this.version = version;
    }
  }

  public static Release latest(String current, boolean previews) throws Exception {
    return select(new JSONArray(metadata(APP, "?per_page=100")), current, previews);
  }

  public static Release select(JSONArray releases, String current, boolean previews)
      throws Exception {
    ReleaseVersion installed = ReleaseVersion.parse(current.replace("-debug", ""));
    if (installed == null) throw new IOException("Installed version is not recognized");
    Release newest = null;
    for (int i = 0; i < releases.length(); i++) {
      JSONObject r = releases.getJSONObject(i);
      String tag = r.optString("tag_name");
      ReleaseVersion v = ReleaseVersion.parse(tag);
      if (r.optBoolean("draft")
          || v == null
          || v.compareTo(installed) <= 0
          || (!previews && (r.optBoolean("prerelease") || v.isPreview()))) continue;
      if (newest != null && v.compareTo(newest.version) <= 0) continue;
      String name = "LCDPanelStudio-Android-" + tag.replaceFirst("^v", "") + ".apk";
      newest = new Release(tag, asset(r, APP, name, 200_000_000), v);
    }
    return newest;
  }

  public static Asset artwork() throws Exception {
    return asset(
        new JSONObject(metadata(ART, "/tags/artwork-v1")),
        ART,
        "LCDPanelStudio-Artwork-v1.zip",
        100_000_000);
  }

  public static Asset asset(JSONObject release, String repo, String name, long limit)
      throws Exception {
    JSONArray assets = release.getJSONArray("assets");
    JSONObject found = null;
    for (int i = 0; i < assets.length(); i++) {
      JSONObject a = assets.getJSONObject(i);
      if (name.equals(a.optString("name"))) {
        if (found != null) throw new IOException("Ambiguous release download");
        found = a;
      }
    }
    if (found == null)
      throw new IOException("The release download is not available yet. Try again later.");
    String url = found.getString("browser_download_url"), digest = found.optString("digest");
    long size = found.getLong("size");
    URI uri = new URI(url);
    String expected =
        "/" + repo + "/releases/download/" + release.getString("tag_name") + "/" + name;
    if (!"https".equals(uri.getScheme())
        || !"github.com".equals(uri.getHost())
        || uri.getPort() != -1
        || uri.getUserInfo() != null
        || uri.getQuery() != null
        || uri.getFragment() != null
        || !expected.equals(uri.getPath())
        || size < 1
        || size > limit
        || !digest.matches("sha256:[0-9a-fA-F]{64}"))
      throw new IOException("Release verification details are invalid");
    return new Asset(name, url, digest.substring(7), size);
  }

  private static String metadata(String repo, String suffix) throws Exception {
    HttpURLConnection c = open("https://api.github.com/repos/" + repo + "/releases" + suffix);
    try (InputStream in = c.getInputStream()) {
      return new String(Artwork.read(in, 2_000_000), StandardCharsets.UTF_8);
    } finally {
      c.disconnect();
    }
  }

  static HttpURLConnection open(String address) throws IOException {
    URL url = new URL(address);
    for (int i = 0; i < 6; i++) {
      if (!"https".equals(url.getProtocol()))
        throw new IOException("An insecure download redirect was refused");
      String host = url.getHost();
      if (!(host.equals("api.github.com")
          || host.equals("github.com")
          || host.equals("release-assets.githubusercontent.com")
          || host.equals("objects.githubusercontent.com")))
        throw new IOException("Unexpected download host");
      HttpURLConnection c = (HttpURLConnection) url.openConnection();
      c.setInstanceFollowRedirects(false);
      c.setConnectTimeout(15000);
      c.setReadTimeout(15000);
      c.setRequestProperty("User-Agent", "LCDPanelStudioAndroid/0.2.0");
      c.setRequestProperty("Accept", "application/vnd.github+json");
      int code = c.getResponseCode();
      if (code >= 300 && code <= 399) {
        String next = c.getHeaderField("Location");
        c.disconnect();
        if (next == null) throw new IOException("Missing download redirect");
        url = new URL(url, next);
        continue;
      }
      if (code != 200) {
        c.disconnect();
        throw new IOException(
            code == 403 || code == 429
                ? "GitHub is rate-limiting requests. Try again later."
                : "Download service returned HTTP " + code);
      }
      return c;
    }
    throw new IOException("Too many download redirects");
  }

  public static File download(Asset asset, File folder, IntConsumer progress) throws Exception {
    if (!folder.isDirectory() && !folder.mkdirs())
      throw new IOException("Cannot create download folder");
    File part = new File(folder, UUID.randomUUID() + ".partial"),
        result = new File(folder, UUID.randomUUID() + "-" + asset.name);
    HttpURLConnection c = null;
    try {
      c = open(asset.url);
      long declared = c.getContentLengthLong();
      if (declared >= 0 && declared != asset.size)
        throw new IOException("Download size differs from release metadata");
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      long total = 0;
      try (InputStream in = c.getInputStream();
          OutputStream out = new FileOutputStream(part)) {
        byte[] buffer = new byte[32768];
        int n;
        while ((n = in.read(buffer)) != -1) {
          cancelled();
          total += n;
          if (total > asset.size) throw new IOException("Download exceeds expected size");
          out.write(buffer, 0, n);
          digest.update(buffer, 0, n);
          progress.accept((int) (total * 100 / asset.size));
        }
      }
      if (total != asset.size || !hex(digest.digest()).equalsIgnoreCase(asset.sha256))
        throw new IOException("Download checksum or size mismatch. Nothing was installed.");
      cancelled();
      if (!part.renameTo(result)) throw new IOException("Cannot finalize download");
      return result;
    } finally {
      if (c != null) c.disconnect();
      part.delete();
    }
  }

  public static void cancelled() throws InterruptedIOException {
    if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Cancelled");
  }

  static String hex(byte[] bytes) {
    StringBuilder s = new StringBuilder();
    for (byte b : bytes) s.append(String.format(Locale.ROOT, "%02x", b & 255));
    return s.toString();
  }

  static String hash(File file) throws Exception {
    MessageDigest d = MessageDigest.getInstance("SHA-256");
    try (InputStream in = new FileInputStream(file)) {
      byte[] b = new byte[32768];
      int n;
      while ((n = in.read(b)) != -1) {
        cancelled();
        d.update(b, 0, n);
      }
    }
    return hex(d.digest());
  }
}
