package org.nyusziful.Main;

import org.nyusziful.pictureorganizer.DAL.Entity.Drive;
import org.nyusziful.pictureorganizer.DAL.Entity.MediaFileInstance;
import org.nyusziful.pictureorganizer.Main.CommonProperties;
import org.nyusziful.pictureorganizer.Service.DriveService;
import org.nyusziful.pictureorganizer.Service.MediaFileInstanceService;
import org.nyusziful.pictureorganizer.UI.StaticTools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Headless baseline-scan runner (read-only with respect to media files: it
 * hashes, reads EXIF and persists the entity graph — it never rewrites a file).
 *
 * <pre>
 *   BaselineScan &lt;root&gt; [--sample &lt;percent&gt;] [--original] [--force] [--register-drive]
 * </pre>
 *
 * <ul>
 *   <li><b>full mode</b> (no {@code --sample}): walks every folder under the root
 *       and runs the folder-based scan
 *       ({@link MediaFileInstanceService#readMediaFilesFromFolderInternal}) —
 *       the production path with bulk reads + per-file transactions.</li>
 *   <li><b>sample mode</b> ({@code --sample 1}): deterministic every-Nth file over
 *       the sorted full file list (re-runs hit the same files), processed through
 *       the single-file path. Measures rate/heap and extrapolates the full-scan
 *       duration (conservative: the single-file path skips the bulk-read
 *       amortisation, so the real scan is somewhat faster). Per REPORT.md
 *       scale-prep rule 4: do not start the full scan if the extrapolation
 *       exceeds the time window or heap pressure is high — and make sure the
 *       sample includes at least one RAW-heavy directory (sorted every-Nth
 *       sampling covers the tree uniformly; verify in the printed per-extension
 *       counts).</li>
 * </ul>
 *
 * Telemetry: one CSV line per run appended to {@code scan_telemetry.csv} in the
 * working directory, so successive dry-runs are comparable.
 */
public final class BaselineScan {

    private static final Logger LOG = LoggerFactory.getLogger(BaselineScan.class);
    private static final String TELEMETRY_HEADER =
            "timestamp,mode,root,filesPlanned,filesProcessed,errors,durationMs,filesPerSec,mbPerSec,peakHeapMb,extrapolatedFullScanHours";

    private BaselineScan() {
    }

    public static void main(String[] args) {
        try {
            int exit = run(args);
            System.exit(exit);
        } catch (Exception e) {
            LOG.error("BaselineScan failed", e);
            System.exit(2);
        }
    }

    /** Separated from {@link #main} so tests can drive it without System.exit. */
    static int run(String[] args) throws IOException {
        // ── args ────────────────────────────────────────────────────────────
        Path root = null;
        Double samplePercent = null;
        boolean original = false;
        boolean force = false;
        boolean registerDrive = false;
        boolean createSchema = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--sample" -> samplePercent = Double.parseDouble(args[++i]);
                case "--original" -> original = true;
                case "--force" -> force = true;
                case "--register-drive" -> registerDrive = true;
                case "--create-schema" -> createSchema = true;
                default -> root = Paths.get(args[i]);
            }
        }
        if (root == null || !Files.isDirectory(root)) {
            System.err.println("Usage: BaselineScan <root> [--sample <percent>] [--original] [--force] [--register-drive] [--create-schema]");
            return 1;
        }

        // ── schema bootstrap (fresh PC): create the database + tables before any DB use ─
        if (createSchema) {
            org.nyusziful.pictureorganizer.DAL.JPAConnection.bootstrapSchema();
            LOG.info("Schema ensured: {}", org.nyusziful.pictureorganizer.DAL.JPAConnection.schemaName());
        }

        // ── drive precondition ──────────────────────────────────────────────
        DriveService driveService = new DriveService();
        Drive drive = driveService.getLocalDrive(root.toString().substring(0, 1));
        if (drive == null) {
            if (registerDrive) {
                driveService.addLocalDrive(root.toString().substring(0, 1));
                LOG.info("Registered drive {} for {}", root.toString().substring(0, 1), root);
            } else {
                System.err.println("Drive of " + root + " is not registered in the DB. Re-run with --register-drive.");
                return 1;
            }
        }

        // ── deterministic file inventory (sorted = re-runs hit the same files) ─
        TreeSet<Path> allFiles = new TreeSet<>();
        try (Stream<Path> walk = Files.find(root, Integer.MAX_VALUE,
                (p, attr) -> attr.isRegularFile() && StaticTools.supportedFileType(p.getFileName().toString()))) {
            walk.forEach(allFiles::add);
        }
        LOG.info("Found {} supported files under {}", allFiles.size(), root);

        long startNs = System.nanoTime();
        long bytesProcessed = 0;
        long peakHeap = 0;
        int processed = 0;
        int errors = 0;
        int planned;
        String mode;

        MediaFileInstanceService service = MediaFileInstanceService.getInstance();

        // Writer freeze (D-15): the baseline scan is non-mutating by construction —
        // any writer-freeze-set member invoked while the lock is held throws.
        org.nyusziful.pictureorganizer.Service.ClassificationLock.acquire("BaselineScan");
        try {
        if (samplePercent != null) {
            // ── sample mode: every Nth file across the sorted inventory ────────
            mode = "sample-" + samplePercent;
            int stride = Math.max(1, (int) Math.round(100.0 / samplePercent));
            List<Path> sampled = new ArrayList<>();
            int idx = 0;
            for (Path p : allFiles) {
                if (idx++ % stride == 0) sampled.add(p);
            }
            planned = sampled.size();
            LOG.info("Sample mode: every {}th file -> {} files", stride, planned);
            for (Path p : sampled) {
                try {
                    MediaFileInstance instance = service.readMediaFileInstance(p.toFile());
                    if (instance == null) errors++;
                    bytesProcessed += Files.size(p);
                } catch (RuntimeException | IOException e) {
                    errors++;
                    LOG.warn("sample scan failed for {}: {}", p, e.getMessage());
                }
                processed++;
                peakHeap = Math.max(peakHeap, usedHeap());
                if (processed % 50 == 0) {
                    LOG.info("{} / {} sampled files done", processed, planned);
                }
            }
        } else {
            // ── full mode: folder-based production path ───────────────────────
            mode = "full";
            TreeSet<Path> folders = new TreeSet<>();
            for (Path p : allFiles) folders.add(p.getParent());
            planned = allFiles.size();
            LOG.info("Full mode: {} folders", folders.size());
            // Across-file compute parallelism: a bounded read→compute pipeline
            // runs hash + EXIF ahead of this single-threaded DB loop. Two knobs:
            //   read.threads    — size to storage (1-2 single disk, 3-4 array)
            //   compute.threads — size to cores
            // The folder loop below consumes prepared results while doing DB work.
            boolean parallel = Boolean.getBoolean("porg.scan.parallel");
            if (parallel) {
                int readThreads = Integer.getInteger("porg.scan.read.threads", 2);
                int computeThreads = Integer.getInteger("porg.scan.compute.threads",
                        Runtime.getRuntime().availableProcessors());
                int inflightMb = Integer.getInteger("porg.scan.inflight.mb", 1024);
                service.beginParallelScan(new ArrayList<>(allFiles),
                        CommonProperties.getInstance().getZone(), readThreads, computeThreads, inflightMb);
                System.out.printf("Streaming parallel scan: read=%d compute=%d in-flight=%dMB%n",
                        readThreads, computeThreads, inflightMb);
            }
            try {
                for (Path folder : folders) {
                    try {
                        service.readMediaFilesFromFolderInternal(
                                folder, original, force, CommonProperties.getInstance().getZone(), "", null);
                    } catch (RuntimeException e) {
                        errors++;
                        LOG.warn("folder scan failed for {}: {}", folder, e.getMessage());
                    }
                    peakHeap = Math.max(peakHeap, usedHeap());
                }
            } finally {
                if (parallel) service.endParallelScan();
            }
            for (Path p : allFiles) {
                try {
                    bytesProcessed += Files.size(p);
                } catch (IOException ignored) {
                }
            }
            processed = planned;
        }
        } finally {
            org.nyusziful.pictureorganizer.Service.ClassificationLock.release();
        }

        // ── telemetry + extrapolation ───────────────────────────────────────
        long durationMs = (System.nanoTime() - startNs) / 1_000_000;
        double filesPerSec = durationMs == 0 ? 0 : processed * 1000.0 / durationMs;
        double mbPerSec = durationMs == 0 ? 0 : (bytesProcessed / 1024.0 / 1024.0) * 1000.0 / durationMs;
        double extrapolatedHours = (samplePercent != null && filesPerSec > 0)
                ? allFiles.size() / filesPerSec / 3600.0
                : durationMs / 3600_000.0;
        long peakHeapMb = peakHeap / 1024 / 1024;

        String line = String.format(java.util.Locale.ROOT, "%s,%s,%s,%d,%d,%d,%d,%.2f,%.2f,%d,%.2f",
                ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                mode, root, planned, processed, errors, durationMs, filesPerSec, mbPerSec,
                peakHeapMb, extrapolatedHours);
        Path telemetryFile = telemetryFile();
        if (!Files.exists(telemetryFile)) {
            Files.writeString(telemetryFile, TELEMETRY_HEADER + System.lineSeparator(), StandardOpenOption.CREATE);
        }
        Files.writeString(telemetryFile, line + System.lineSeparator(), StandardOpenOption.APPEND);

        System.out.println("─".repeat(72));
        System.out.printf("BaselineScan %s: %d/%d files, %d errors, %d ms (%.2f files/s, %.2f MB/s)%n",
                mode, processed, planned, errors, durationMs, filesPerSec, mbPerSec);
        System.out.printf("Peak heap: %d MB of %d MB%n", peakHeapMb, Runtime.getRuntime().maxMemory() / 1024 / 1024);
        if (samplePercent != null) {
            System.out.printf("Extrapolated full scan of %d files: %.1f hours%n", allFiles.size(), extrapolatedHours);
            if (extrapolatedHours > 24) {
                System.out.println("WARNING: extrapolation exceeds 24h — do not start the full scan before revisiting the scale-prep bottlenecks (REPORT.md rule 4).");
            }
            if (peakHeap > Runtime.getRuntime().maxMemory() * 0.8) {
                System.out.println("WARNING: peak heap exceeded 80% of max — do not start the full scan.");
            }
        }
        System.out.println("Telemetry appended to " + telemetryFile.toAbsolutePath());
        MediaFileInstanceService.printScanProfile();
        return errors == 0 ? 0 : 1;
    }

    /** Overridable for tests via -Dporg.telemetry.file=... */
    private static Path telemetryFile() {
        return Paths.get(System.getProperty("porg.telemetry.file", "scan_telemetry.csv"));
    }

    private static long usedHeap() {
        Runtime rt = Runtime.getRuntime();
        return rt.totalMemory() - rt.freeMemory();
    }
}
