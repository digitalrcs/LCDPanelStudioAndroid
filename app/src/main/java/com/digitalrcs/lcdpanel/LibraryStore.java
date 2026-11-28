package com.digitalrcs.lcdpanel;

import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.*;

/** Verified, staged artwork packs. Activation never overwrites the previous collection. */
public final class LibraryStore {
  public static final class Item {
    public final int id, width, height, frames;
    public final String title, originalTitle, author, file, thumbnail, sha, thumbnailSha;
    public final File directory;

    Item(JSONObject json, File dir) throws Exception {
      id = json.getInt("Id");
      width = json.getInt("Width");
      height = json.getInt("Height");
      frames = json.getInt("Frames");
      title = json.optString("Title", "Untitled");
      originalTitle = json.optString("OriginalTitle");
      author = json.optString("Author");
      file = json.getString("File");
      thumbnail = json.getString("Thumbnail");
      sha = json.getString("Sha256");
      thumbnailSha = json.getString("ThumbnailSha256");
      directory = dir;
      if (!imageName(file)
          || !imageName(thumbnail)
          || width < 1
          || width > 512
          || height < 1
          || height > 512
          || frames < 1
          || frames > 400
          || !sha.matches("[0-9a-fA-F]{64}")
          || !thumbnailSha.matches("[0-9a-fA-F]{64}"))
        throw new IOException("Invalid artwork manifest entry");
    }

    public boolean matches(String query, int kind) {
      String text = (title + " " + originalTitle + " " + id).toLowerCase(Locale.ROOT);
      return text.contains(query.trim().toLowerCase(Locale.ROOT))
          && (kind == 0 || (kind == 1 ? frames > 1 : frames == 1));
    }

    public File image() {
      return new File(directory, file);
    }
  }

  private final File root;

  public LibraryStore(File files) {
    root = new File(files, "library");
  }

  public File active() throws IOException {
    AtomicFile pointer = new AtomicFile(new File(root, "active-pack.txt"));
    if (!pointer.getBaseFile().exists() && !new File(root, "active-pack.txt.bak").exists())
      return null;
    String name = new String(pointer.readFully(), StandardCharsets.UTF_8).trim();
    if (!name.matches("pack-[a-f0-9-]{36}")) throw new IOException("Invalid library location");
    File dir = new File(root, name);
    if (!dir.isDirectory()) throw new IOException("Installed library folder is missing");
    return dir;
  }

  public List<Item> load() throws Exception {
    File folder = active();
    return folder == null ? new ArrayList<>() : read(folder);
  }

  private static List<Item> read(File dir) throws Exception {
    byte[] data;
    try (InputStream in = new FileInputStream(new File(dir, "manifest.json"))) {
      data = Artwork.read(in, 20_000_000);
    }
    JSONArray entries = new JSONArray(new String(data, StandardCharsets.UTF_8));
    if (entries.length() < 1 || entries.length() > 10000)
      throw new IOException("Invalid artwork count");
    List<Item> items = new ArrayList<>();
    Set<Integer> ids = new HashSet<>();
    for (int i = 0; i < entries.length(); i++) {
      Item item = new Item(entries.getJSONObject(i), dir);
      if (!ids.add(item.id)) throw new IOException("Duplicate artwork ID");
      items.add(item);
    }
    return items;
  }

  public int install(File zip, java.util.function.IntConsumer progress) throws Exception {
    if (!root.isDirectory() && !root.mkdirs())
      throw new IOException("Cannot create artwork folder");
    File stage = new File(root, "pack-" + UUID.randomUUID());
    if (!stage.mkdir()) throw new IOException("Cannot stage artwork");
    boolean activated = false;
    try {
      long total = 0;
      Set<String> seen = new HashSet<>();
      try (ZipInputStream in = new ZipInputStream(new FileInputStream(zip))) {
        ZipEntry entry;
        byte[] buffer = new byte[32768];
        while ((entry = in.getNextEntry()) != null) {
          ReleaseDownloads.cancelled();
          String name = entry.getName();
          if (seen.size() >= 20002
              || !safeName(name)
              || !seen.add(name.toLowerCase(Locale.ROOT))
              || entry.isDirectory()) throw new IOException("Unsupported artwork archive contents");
          long size = 0;
          try (OutputStream out = new FileOutputStream(new File(stage, name))) {
            int n;
            while ((n = in.read(buffer)) != -1) {
              ReleaseDownloads.cancelled();
              size += n;
              total += n;
              if (size > 30_000_000 || total > 200_000_000)
                throw new IOException("Artwork archive exceeds size limit");
              out.write(buffer, 0, n);
            }
          }
          in.closeEntry();
        }
      }
      List<Item> items = read(stage);
      for (int i = 0; i < items.size(); i++) {
        Item item = items.get(i);
        verify(item.image(), item.sha);
        verify(new File(stage, item.thumbnail), item.thumbnailSha);
        progress.accept((i + 1) * 100 / items.size());
      }
      ReleaseDownloads.cancelled();
      AtomicFile pointer = new AtomicFile(new File(root, "active-pack.txt"));
      FileOutputStream out = null;
      try {
        out = pointer.startWrite();
        out.write(stage.getName().getBytes(StandardCharsets.UTF_8));
        pointer.finishWrite(out);
      } catch (IOException e) {
        pointer.failWrite(out);
        throw e;
      }
      activated = true;
      return items.size();
    } finally {
      if (!activated) {
        File[] files = stage.listFiles();
        if (files != null) for (File f : files) f.delete();
        stage.delete();
      }
    }
  }

  static boolean imageName(String name) {
    return leaf(name) && name.toLowerCase(Locale.ROOT).matches(".+\\.(gif|png|jpg|jpeg|bmp)");
  }

  static boolean safeName(String name) {
    return imageName(name) || name.equals("manifest.json") || name.equals("ATTRIBUTION.txt");
  }

  static boolean leaf(String name) {
    return !name.isEmpty()
        && !name.equals(".")
        && !name.equals("..")
        && !name.matches(".*[\\\\/:*?\"<>|\\p{Cntrl}].*");
  }

  private static void verify(File file, String expected) throws Exception {
    if (!file.isFile() || !ReleaseDownloads.hash(file).equalsIgnoreCase(expected))
      throw new IOException("Artwork file checksum mismatch");
  }
}
