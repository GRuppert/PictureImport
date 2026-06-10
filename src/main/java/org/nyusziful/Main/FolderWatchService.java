package org.nyusziful.Main;

import com.avantra.folderwatch.Filter;
import com.avantra.folderwatch.FolderWatcher;
import com.avantra.folderwatch.StableEvent;
import com.avantra.folderwatch.StableFileWatcher;
import org.nyusziful.pictureorganizer.Service.Hash.JpegXmpStore;
import org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash;
import org.nyusziful.pictureorganizer.DTO.ImageDTO;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Set;

/**
 * Watches a directory tree for newly arrived JPEG files and checks their import status.
 *
 * <p>Watching is delegated to the {@code com.avantra:folderwatch} library: a recursive
 * {@link FolderWatcher} (ReadDirectoryChangesW + IOCP via the FFM API) feeds a
 * {@link StableFileWatcher} that debounces write bursts and probes for writer locks, so a
 * file is surfaced only once it has finished being written — even a multi-minute copy of a
 * large file. This replaces the previous {@code java.nio.file.WatchService} implementation
 * and its fixed 200&nbsp;ms "hope the writer is done" sleep.
 *
 * <p>For each settled JPEG the service computes its image hash and checks:
 * <ol>
 *   <li>Whether the file is already recorded in the database.</li>
 *   <li>Whether an EXIF backup (.bak) file exists next to it.</li>
 *   <li>Whether an image hash is already embedded inside the file.</li>
 * </ol>
 * The result is reported to the registered {@link FileEventListener}.
 *
 * <p>Watching can be temporarily suspended with {@link #pause()} and restarted with
 * {@link #resume()} without tearing down the watcher; events raised while paused are
 * discarded.
 */
public class FolderWatchService {

    /** Flags describing what is still missing / already done for a detected file. */
    public enum FileStatus {
        NOT_IN_DB,
        EXIF_BACKUP_MISSING,
        HASH_MISSING
    }

    public interface FileEventListener {
        /**
         * Called (from the watcher's scheduler thread) when a new JPEG has settled.
         *
         * @param file   the detected file
         * @param status set of conditions that still need to be fulfilled (may be empty)
         */
        void onNewFile(File file, Set<FileStatus> status);
    }

    private final Path watchDir;
    private final HashChecker hashChecker;

    private volatile FileEventListener listener;
    private volatile boolean paused = false;
    private volatile boolean running = false;

    private FolderWatcher folderWatcher;
    private StableFileWatcher stableWatcher;

    public FolderWatchService(Path watchDir, HashChecker hashChecker) {
        this.watchDir = watchDir;
        this.hashChecker = hashChecker;
    }

    public void setFileEventListener(FileEventListener listener) {
        this.listener = listener;
    }

    public void start() throws IOException {
        if (running) return;
        folderWatcher = FolderWatcher.create();
        stableWatcher = StableFileWatcher.builder(this::onStableEvent).build();
        // Gate at the raw-event level so changes made while paused never settle into events.
        folderWatcher.setListener(ev -> {
            if (!paused) stableWatcher.accept(ev);
        });
        folderWatcher.watch(watchDir, Filter.defaults());
        running = true;
    }

    public void stop() {
        if (!running) return;
        running = false;
        if (folderWatcher != null) folderWatcher.close();
        if (stableWatcher != null) stableWatcher.close();
    }

    /** Temporarily ignore file-system events without stopping the watcher. */
    public void pause() {
        paused = true;
    }

    /** Re-enable event processing after a {@link #pause()}. */
    public void resume() {
        paused = false;
    }

    public boolean isPaused() {
        return paused;
    }

    // -------------------------------------------------------------------------

    private void onStableEvent(StableEvent ev) {
        switch (ev.kind()) {
            case READY, RENAMED -> {
                File file = ev.absolutePath().toFile();
                if (isJpeg(file)) {
                    handleNewFile(file);
                }
            }
            case DELETED, OVERFLOW -> {
                // Not acted on yet: deletes are out of scope for import detection, and an
                // overflow rescan belongs to a future milestone (full-directory reconcile).
            }
        }
    }

    private void handleNewFile(File file) {
        Set<FileStatus> status = EnumSet.noneOf(FileStatus.class);

        ImageDTO dto = MediaFileHash.getHash(file);
        String imageHash = (dto != null) ? dto.mediaHash : MediaFileHash.EMPTYHASH;

        // 1. Check database
        if (!hashChecker.isInDatabase(imageHash)) {
            status.add(FileStatus.NOT_IN_DB);
        }

        // 2. Check EXIF backup
        File bakFile = new File(file.getPath() + ".bak");
        if (!bakFile.exists()) {
            status.add(FileStatus.EXIF_BACKUP_MISSING);
        }

        // 3. Check image hash embedded in file
        if (!JpegXmpStore.getInstance().hasImageHash(file)) {
            status.add(FileStatus.HASH_MISSING);
        }

        FileEventListener l = listener;
        if (l != null) {
            l.onNewFile(file, status);
        }
    }

    private static boolean isJpeg(File file) {
        if (!file.isFile()) return false;
        String name = file.getName().toLowerCase();
        return name.endsWith(".jpg") || name.endsWith(".jpeg");
    }
}
