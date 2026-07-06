/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package org.nyusziful.pictureorganizer.Service.Hash;

import java.io.*;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.commons.io.FilenameUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.nyusziful.pictureorganizer.DTO.ImageDTO;
import org.nyusziful.pictureorganizer.UI.StaticTools;


/**
 *
 * @author gabor
 */
public class MediaFileHash {
    public static String EMPTYHASH = "XXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXX";
    public static String UNKNOWN = "ZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZ";

    /** Sentinel hashes (EMPTYHASH/UNKNOWN) mark unhashable files — placeholders, not
     *  identities; they must never cluster or dedup. Prefix match per the established
     *  XXXXX%/ZZZZZ% convention; real digests are hex so no collision is possible. */
    public static boolean isSentinel(String hash) {
        return hash != null && (hash.startsWith("XXXXX") || hash.startsWith("ZZZZZ"));
    }

    public enum Type {
        MP4 ("mp4", new String[] {"mp4", "3gp"}),
        JPG ("jpg", new String[] {"jpg", "jpeg"}),
        TIFF ("tif", new String[] {"arw", "dng", "nef", "tif", "tiff"}),
        HEIC ("heic", new String[] {"heic", "heif", "hif"}),
        UNKNOWN ("n/a", new String[] {});

        private final String name;
        private final String[] extensions;

        Type(String name, String[] extensions) {
            this.name = name;
            this.extensions = extensions;
        }

        public String getDBName() {
            return name;
        }

        public static Type getType(File file) {
            String ext = FilenameUtils.getExtension(file.getName().toLowerCase());
            for (Type type : Type.values()) {
                for (String extension : type.extensions) {
                    if (extension.equals(ext)) return type;
                }
            }
            return UNKNOWN;
        }
    };

    private static final Logger LOG = LoggerFactory.getLogger(MediaFileHash.class);

    public static void main(String[] args) {
        ImageDTO hashJ = getHash(new File("H:\\Képek\\Photos\\Új\\Frankfurt\\5100\\PRIVATE\\M4ROOT\\CLIP\\C0006.MP4"));
/*
        ImageDTO hashJ = getHash(new File("G:\\Képek\\Photos\\Regi Kepek\\Meg nem\\!Válogatós\\Gabus\\!IMAG\\2005-07-04 - 2005-07-04\\x\\IMAG0001.JPG"));
        ImageDTO hash = getHash(new File("e:\\Work\\Testfiles\\failingmp4\\diff\\2\\V6_K2017-08-3_1@16-2_6-35(+0200)(Thu)-2104cc0ae509423700f1c0a6695f76f0-0-C0018.MP4"));
        ImageDTO hash2 = getHash(new File("e:\\Work\\Testfiles\\failingmp4\\diff\\1\\V6_K2017-08-3_1@16-2_6-35(+0200)(Thu)-d2054e7f9e485f415a5e7bcc8b35b835-0-C0018.MP4"));

*/
        System.out.println(hashJ.mediaHash);
//        System.out.println(hash2.hash);
    }
    /**
     * Cache key: canonical path + mtime + size. Any on-disk mutation changes at
     * least one of the latter two fields, so a hit implies the result is still
     * valid for the bytes the caller is about to read.
     */
    private record CacheKey(String canonicalPath, long lastModified, long size) {}

    private static final ConcurrentHashMap<CacheKey, ImageDTO> CACHE = new ConcurrentHashMap<>();

    private static CacheKey keyFor(File file) {
        try {
            return new CacheKey(file.getCanonicalPath(), file.lastModified(), file.length());
        } catch (IOException e) {
            return new CacheKey(file.getAbsolutePath(), file.lastModified(), file.length());
        }
    }

    /**
     * Returns the cached {@link ImageDTO} for {@code file}, or computes and
     * caches one. Equivalent to {@link #getHash(File, boolean) getHash(file,
     * false)}.
     *
     * <p><strong>I/O cost:</strong> a cache miss reads the entire file
     * (O(filesize) bytes of I/O and, for files under 2 GB, O(filesize) heap
     * memory). For JPG ~3 MB this is negligible; for RAW (~30–100 MB) and video
     * (~GB) it is not. Prefer this cached form over {@link #getHash(File,
     * boolean)} with {@code forceCalc=true} unless the file is known to have
     * changed outside the cache's view (which, given the mtime/size key, should
     * be rare).
     */
    public static ImageDTO getHash(File file) {
        return getHash(file, false);
    }

    /**
     * Returns an {@link ImageDTO} for {@code file}. When {@code forceCalc} is
     * {@code true} the cache is bypassed for the read but the freshly-computed
     * result is still written back.
     *
     * <p>See {@link #getHash(File)} for the I/O-cost warning.
     */
    public static ImageDTO getHash(File file, boolean forceCalc) {
        CacheKey key = keyFor(file);
        if (!forceCalc) {
            ImageDTO hit = CACHE.get(key);
            if (hit != null) return hit;
        }
        ImageDTO dto = compute(file, null);
        CACHE.put(key, dto);
        return dto;
    }

    /**
     * The {@link ImageDTO} plus the raw file bytes that produced it, so a caller
     * can parse EXIF from the same buffer instead of re-reading the file from
     * disk. {@code bytes} is {@code null} on a cache hit or for {@code >= 2 GB}
     * files — the caller must fall back to reading the file in that case. The
     * bytes are deliberately NOT cached (they would balloon the DTO cache).
     */
    public record HashedBytes(ImageDTO dto, byte[] bytes) {}

    /**
     * Cached like {@link #getHash(File)} but also hands back the file buffer it
     * read on a cache miss, letting the caller feed the same bytes to EXIF
     * parsing and avoid a second read of the same file.
     */
    public static HashedBytes getHashWithBytes(File file) {
        CacheKey key = keyFor(file);
        ImageDTO hit = CACHE.get(key);
        if (hit != null) return new HashedBytes(hit, null);
        byte[][] holder = new byte[1][];
        ImageDTO dto = compute(file, holder);
        CACHE.put(key, dto);
        return new HashedBytes(dto, holder[0]);
    }

    /**
     * @param bufferOut when non-null, {@code bufferOut[0]} receives the full
     *                  file buffer this method read (only for {@code < 2 GB}
     *                  files); left untouched otherwise.
     */
    private static ImageDTO compute(File file, byte[][] bufferOut) {
        ImageDTO imageDTO = new ImageDTO();

        // Files >= 2GB: stream the whole-file digest only; no in-memory buffer, so
        // no media digest (unchanged from the original behaviour).
        if (file.length() >= Integer.MAX_VALUE - 5) {
            try (FileInputStream fileStream = new FileInputStream(file);
                 DigestInputStream in = new DigestInputStream(fileStream, MessageDigest.getInstance("MD5"))) {
                byte[] buffer = new byte[1 << 16];
                while (in.read(buffer) != -1) { }
                imageDTO.fullHash = processHash(in.getMessageDigest().digest());
            } catch (Exception ex) {
                LOG.warn("Returning EMPTYHASH: " + ex.getMessage());
                return imageDTO;
            }
            imageDTO.type = Type.getType(file).getDBName();
            return imageDTO;
        }

        // Read the whole file once, then compute fullHash and mediaHash CONCURRENTLY
        // over the shared, read-only buffer. The two digests cover different byte
        // ranges but never mutate the buffer, so sharing across threads is safe;
        // running them in parallel turns per-file hash time from
        // sum(fullHash, mediaHash) into max(...). HashTest guards the values.
        byte[] fileContent;
        try (FileInputStream fileStream = new FileInputStream(file)) {
            fileContent = fileStream.readAllBytes();
        } catch (Exception ex) {
            LOG.warn("Returning EMPTYHASH: " + ex.getMessage());
            return imageDTO;
        }
        if (bufferOut != null) bufferOut[0] = fileContent;
        return hashLoaded(file, fileContent, imageDTO);
    }

    /**
     * Computes the hashes for an already-read file buffer — the compute half of
     * the streaming scan, where a reader thread reads the bytes and a compute
     * thread hashes them. Equivalent to the in-buffer portion of {@link #compute};
     * not cached (the scan reads each file once).
     */
    public static ImageDTO hashLoaded(File file, byte[] fileContent) {
        return hashLoaded(file, fileContent, new ImageDTO());
    }

    private static ImageDTO hashLoaded(File file, byte[] fileContent, ImageDTO imageDTO) {
        Type type = Type.getType(file);
        imageDTO.type = type.getDBName();

        final byte[] buf = fileContent;
        CompletableFuture<String> fullHashFuture =
                CompletableFuture.supplyAsync(() -> processHash(md5(buf)));
        try {
            getDigest(type, buf, imageDTO);   // mediaHash + exifHash, on this thread
        } catch (Exception e) {
//            errorOut("Hash", e);
        }
        try {
            imageDTO.fullHash = fullHashFuture.join();
        } catch (Exception e) {
            LOG.warn("fullHash failed for {}: {}", file, e.getMessage());
        }
        return imageDTO;
    }

    /** MD5 of the whole array as a single block update. */
    private static byte[] md5(byte[] data) {
        try {
            MessageDigest m = MessageDigest.getInstance("MD5");
            m.update(data);
            return m.digest();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 unavailable", e);
        }
    }

    private static void getDigest(Type type, byte[] fileContent, ImageDTO imageDTO) throws IOException {
        imageDTO.mediaHash = MediaFileHash.EMPTYHASH;
        switch (type) {
            case TIFF:
                TIFFHash.readDigest(fileContent, imageDTO);
                break;
            case JPG:
                JPGHash.readDigest(fileContent, imageDTO);
                break;
            case MP4:
                MP4Hash.readDigest(fileContent, imageDTO);
                break;
            case HEIC:
                HEICHash.readDigest(fileContent, imageDTO);
                break;
            default:
                imageDTO.mediaHash = MediaFileHash.UNKNOWN;
        }
    }

    protected static String processHash(byte[] digest) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < digest.length; ++i) {
            sb.append(Integer.toHexString((digest[i] & 0xFF) | 0x100), 1, 3);
        }
        return sb.toString();
    }
    
    private static String getFullHashPS(File file) throws FileNotFoundException, IOException {
        String[] parameters = new String[]{"powershell.exe", "Get-ChildItem", "-File", "-Recurse", "|", "Get-FileHash", "-Algorithm", "MD5", ">>", "e:\\ps.md5"};
        String lines = "";
        try {
            Runtime runtime = Runtime.getRuntime();
            Process p = runtime.exec(parameters, null, file);
/*            final BufferedReader stdinReader = new BufferedReader(new InputStreamReader(p.getInputStream(), "ISO-8859-1"));
            final BufferedReader stderrReader = new BufferedReader(new InputStreamReader(p.getErrorStream(), "ISO-8859-1"));
            new Thread(() -> {
                try {
                    String s;
                    while (( s=stdinReader.readLine()) != null) {
                        System.out.println(s);
                    }
                }
                catch(IOException e) {
                }
            }).start();
            new Thread(() -> {
                try {
                    String s;
                    while (( s=stderrReader.readLine()) != null) {
                        System.out.println(s);
                    }
                }
                catch(IOException e) {
                }
            }).start();*/
            int returnVal = p.waitFor();
        } catch (Exception e) {
            StaticTools.errorOut("xmp", e);
        } 
        return lines;

    }
    
    /**
     * 
     * @param file
     * @return MD5 hash of the whole file 
     */
    public static String getFullHash(File file) {
        MessageDigest md5Digest = null;
        try {
            md5Digest = MessageDigest.getInstance("MD5");
        } catch (NoSuchAlgorithmException ex) {
            return UNKNOWN;
        }
        byte[] digestDef = md5Digest.digest();
        byte[] digest = null;
        try (BufferedInputStream fileStream = new BufferedInputStream(new FileInputStream(file.toString())); DigestInputStream in = new DigestInputStream(fileStream, md5Digest);) {            
            byte[] buffer = new byte[4096];
            in.on(true);
            while (in.read(buffer) != -1) {}
            digest = md5Digest.digest();
        } catch (IOException ex) {
            LOG.warn("Returning EMPTYHASH: " + ex.getMessage());
            return EMPTYHASH;
        }
        if (digest == null) {
            LOG.warn("Returning EMPTYHASH: no bytes read");
            return EMPTYHASH;
        }
        if (Arrays.equals(digest, digestDef)) {
            LOG.warn("Returning EMPTYHASH: no bytes read");
            return EMPTYHASH;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < digest.length; ++i) {
            sb.append(Integer.toHexString((digest[i] & 0xFF) | 0x100).substring(1,3));
        }
        return sb.toString();
    }
}
