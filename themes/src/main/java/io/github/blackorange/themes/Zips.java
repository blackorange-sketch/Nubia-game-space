package io.github.blackorange.themes;

import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

// Reads an archive by the table at its end, like the phones the themes are made for. Theme editors leave the notes between the files
// damaged, and reading straight through stops there. A file that is broken itself is passed over, the others stay
final class Zips {
    interface Each { void take(ZipEntry e, InputStream in) throws IOException; }

    static void each(InputStream in, long max, Each f) throws IOException {
        File t = File.createTempFile("zip", null); // in the app's cache
        try {
            try (OutputStream o = new FileOutputStream(t)) {
                byte[] b = new byte[65536];
                long all = 0;
                for (int n; (n = in.read(b)) > 0; ) { o.write(b, 0, n); if ((all += n) > max) throw new IOException("the file is too large"); }
            }
            for (String names : new String[]{"UTF-8", "ISO-8859-1"}) { // old Chinese archives have names that are not UTF-8
                try (ZipFile z = new ZipFile(t, Charset.forName(names))) {
                    List<? extends ZipEntry> l;
                    try { l = Collections.list(z.entries()); } catch (IllegalArgumentException e) { continue; }
                    for (ZipEntry e : l) {
                        if (e.isDirectory()) continue;
                        try (InputStream i = z.getInputStream(e)) { if (i != null) f.take(e, i); } catch (ZipException | EOFException broken) {}
                    }
                    return;
                } catch (ZipException e) { } // no table: a download cut short
            }
            int n = 0;
            try (ZipInputStream z = new ZipInputStream(new java.io.BufferedInputStream(new FileInputStream(t)))) {
                for (ZipEntry e; (e = z.getNextEntry()) != null; ) if (!e.isDirectory()) { f.take(e, z); n++; }
            } catch (ZipException | EOFException | IllegalArgumentException e) { if (n == 0) throw new IOException("the archive is damaged: " + e.getMessage()); }
        } finally { t.delete(); }
    }
}
