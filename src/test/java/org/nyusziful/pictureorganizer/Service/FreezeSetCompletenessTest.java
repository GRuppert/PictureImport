package org.nyusziful.pictureorganizer.Service;

import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.Assert.fail;

/**
 * Guards the AUD-05 writer-freeze-set inventory (REPORT.md classification rec 4):
 * every source file under {@code pictureorganizer.**} that uses a file-mutation
 * primitive must either be gated by {@link ClassificationLock} or appear on the
 * exempt list below with a reason. A new file-writer that is neither breaks this
 * test — the code-review rule made executable.
 */
public class FreezeSetCompletenessTest {

    private static final Path SOURCE_ROOT =
            Paths.get("src/main/java/org/nyusziful/pictureorganizer");

    /** File-mutation primitives that indicate a writer. */
    private static final Pattern MUTATION = Pattern.compile(
            "Files\\.move\\(|Files\\.copy\\(|Files\\.delete\\(|Files\\.deleteIfExists\\(|new FileOutputStream\\(|new RandomAccessFile\\([^)]*\"rw\"");

    /**
     * Files (path relative to {@link #SOURCE_ROOT}) allowed to contain mutation
     * primitives. Value = why. Everything else that mutates must call
     * ClassificationLock.assertWritesAllowed.
     */
    private static final Map<String, String> EXEMPT = Map.of(
            "Service/Hash/XmpAppSegment.java", "internal write engine — reachable only via the gated JpegXmpStore.update",
            "Service/Hash/JPGHash.java", "gated: addBackupExif asserts the lock before any write",
            "Service/Rename/RenameService.java", "gated: write(Path,...) asserts the lock; remaining usages are inside that path",
            "Service/ExifUtils/XmpHistoryWriter.java", "sidecar-only writes (.xmp next to the file) — explicitly not freeze-set members (01-07); the JPG path routes through the gated JpegXmpStore.update",
            "Service/Hash/HashToFile.java", "CLI hash-report writer (hash.exe) — writes report files, not library media",
            "Service/Hash/VerifyHash.java", "CLI verify tool (verify.exe) — writes report files, not library media",
            "Service/ExifUtils/ExifReadWriteET.java", "gated: updateExif asserts the lock before forking ExifTool; createXmp is sidecar-only (01-07)"
    );

    @Test
    public void everyFileMutatorIsGatedOrExempt() throws IOException {
        Map<String, List<String>> violations = new TreeMap<>();
        try (Stream<Path> walk = Files.walk(SOURCE_ROOT)) {
            walk.filter(p -> p.toString().endsWith(".java")).forEach(p -> {
                String name = SOURCE_ROOT.relativize(p).toString().replace('\\', '/');
                String body;
                try {
                    body = stripComments(Files.readString(p));
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
                List<String> hits = MUTATION.matcher(body).results()
                        .map(java.util.regex.MatchResult::group)
                        .distinct()
                        .toList();
                if (!hits.isEmpty()
                        && !EXEMPT.containsKey(name)
                        && !body.contains("ClassificationLock.assertWritesAllowed")) {
                    violations.put(name, hits);
                }
            });
        }
        if (!violations.isEmpty()) {
            fail("File-mutation primitives outside the writer-freeze set — gate with "
                    + "ClassificationLock.assertWritesAllowed or add to EXEMPT with a reason:\n"
                    + violations);
        }
    }

    /** Removes block and line comments so commented-out writers don't count. */
    private static String stripComments(String source) {
        return source
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("//[^\\n]*", "");
    }
}
