package com.fitlog.n0moretosay;

import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Creates a recoverable snapshot without letting one broken photo block all user data. */
final class BackupArchive {
    static final class Result {
        final byte[] data;
        final int skippedPhotos;

        Result(byte[] data, int skippedPhotos) {
            this.data = data;
            this.skippedPhotos = skippedPhotos;
        }
    }

    private static final class PhotoEntry {
        final File file;
        final String name;

        PhotoEntry(File file, String name) {
            this.file = file;
            this.name = name;
        }
    }

    static Result create() throws Exception {
        JSONObject snapshot = Store.localDataCopy();
        List<PhotoEntry> entries = new ArrayList<>();
        int skipped = 0;

        JSONArray photos = Store.photos();
        for (int i = 0; photos != null && i < photos.length(); i++) {
            JSONObject source = photos.optJSONObject(i);
            PhotoEntry entry = validPhoto(source);
            if (entry == null) {
                skipped++;
                continue;
            }
            entries.add(entry);
        }

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8);
        putBytes(zip, "fitlog.json", snapshot.toString().getBytes(StandardCharsets.UTF_8));
        byte[] buffer = new byte[16384];
        for (PhotoEntry entry : entries) {
            ZipEntry zipEntry = new ZipEntry("照片/" + entry.name);
            zipEntry.setTime(entry.file.lastModified());
            zip.putNextEntry(zipEntry);
            FileInputStream in = new FileInputStream(entry.file);
            try {
                int count;
                while ((count = in.read(buffer)) > 0) zip.write(buffer, 0, count);
            } finally {
                in.close();
                zip.closeEntry();
            }
        }
        zip.close();
        return new Result(bytes.toByteArray(), skipped);
    }

    private static PhotoEntry validPhoto(JSONObject source) {
        if (source == null) return null;
        String id = source.optString("id").trim();
        String ext = source.optString("ext", "jpg").trim().toLowerCase(Locale.US);
        if ("jpeg".equals(ext)) ext = "jpg";
        if (!id.matches("[A-Za-z0-9_-]{1,128}")) return null;
        if (!("jpg".equals(ext) || "png".equals(ext) || "webp".equals(ext)
                || "heic".equals(ext) || "heif".equals(ext)))
            return null;
        File file = Store.photoFile(id, ext);
        if (!file.isFile() || file.length() <= 0) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        try {
            return new PhotoEntry(file, Store.archivePhotoId(source) + "." + ext);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void putBytes(ZipOutputStream zip, String name, byte[] data) throws Exception {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(System.currentTimeMillis());
        zip.putNextEntry(entry);
        zip.write(data);
        zip.closeEntry();
    }

    private BackupArchive() {}
}
