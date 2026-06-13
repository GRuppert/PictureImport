package org.nyusziful.pictureorganizer.Service;

import org.apache.commons.io.FilenameUtils;
import org.nyusziful.pictureorganizer.DAL.DAO.MediaDAO;
import org.nyusziful.pictureorganizer.DAL.DAO.MediaDAOImplHib;
import org.nyusziful.pictureorganizer.DAL.DAO.MediaFileInstanceDAO;
import org.nyusziful.pictureorganizer.DAL.DAO.MediaFileInstanceDAOImplHib;
import org.nyusziful.pictureorganizer.DAL.Entity.*;
import org.nyusziful.pictureorganizer.DTO.ImageDTO;
import org.nyusziful.pictureorganizer.DTO.MediafileInstanceDTO;
import org.nyusziful.pictureorganizer.DTO.Meta;
import org.nyusziful.pictureorganizer.Main.CommonProperties;
import org.nyusziful.pictureorganizer.Service.ExifUtils.ExifService;
import org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash;
import org.nyusziful.pictureorganizer.Service.Rename.RenameService;
import org.nyusziful.pictureorganizer.UI.Contoller.MainController;
import org.nyusziful.pictureorganizer.UI.Model.TableViewMediaFileInstance;
import org.nyusziful.pictureorganizer.UI.ProgressLeakingTask;

import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.BasicFileAttributes;
import java.sql.Timestamp;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.TimeUnit;

import static java.lang.Boolean.TRUE;
import static org.nyusziful.pictureorganizer.Service.ExifUtils.ExifService.createXmp;
import static org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash.getHash;
import static org.nyusziful.pictureorganizer.UI.StaticTools.*;

public class MediaFileInstanceService {
    private final MediaFileInstanceDAO mediaFileInstanceDAO;
    private final MediaDAO mediaDAO;
    private final DriveService driveService;
    private final FolderService folderService;
    private final ImageService imageService;
    private static MediaFileInstanceService instance;

    private MediaFileInstanceService() {
        driveService = new DriveService();
        folderService = new FolderService();
        imageService = new ImageService();
        mediaFileInstanceDAO = new MediaFileInstanceDAOImplHib();
        mediaDAO = new MediaDAOImplHib();
    }

    public static MediaFileInstanceService getInstance() {
        if (instance == null) {
            instance = new MediaFileInstanceService();
        }
        return instance;
    }

    public MediaFileInstance getMediaFileInstance(Drive drive, Path path, boolean withImage) {
        return mediaFileInstanceDAO.getByFile(drive, path, withImage);
    }

    public MediaFileInstance getMediaFileInstance(Path path, boolean withImage) {
        Drive localDrive = driveService.getLocalDrive(path);
        return getMediaFileInstance(localDrive, path, withImage);
    }

    public MediaFileInstance getMediaFileInstance(MediafileInstanceDTO mediafileDTO, boolean withImage) {
        Path path = Paths.get(mediafileDTO.abolutePath);
        return getMediaFileInstance(path, withImage);
    }

    public MediafileInstanceDTO getMediafileInstanceDTO(MediaFileInstance mediaFileInstance) {
        MediafileInstanceDTO mediafileDTO = new MediafileInstanceDTO();
        if (mediaFileInstance != null) {
            mediafileDTO.abolutePath = mediaFileInstance.getFilePath().toString();
            mediafileDTO.filename = mediaFileInstance.getFilename();
            mediafileDTO.dateMod = mediaFileInstance.getDateMod();
            mediafileDTO.fileHash = mediaFileInstance.getMediaFileVersion().getFilehash();
            mediafileDTO.size = mediaFileInstance.getMediaFileVersion().getSize();
            mediafileDTO.isOriginal = TRUE.equals(mediaFileInstance.getMediaFileVersion().isOriginal());
        }
        return mediafileDTO;
    }

    public static MediafileInstanceDTO getMediafileInstanceDTO(File file) {
        MediafileInstanceDTO mediafileDTO = new MediafileInstanceDTO();
        if (file != null) {
            mediafileDTO.abolutePath = file.getAbsolutePath();
            mediafileDTO.filename = file.getName();
        }
        return mediafileDTO;
    }

    public MediaFileInstance createMediaFileInstance(String name, Folder folder, Path filePath, Timestamp dateMod, MediaFileVersion mediafileVersion) {
        if (supportedRAWFileType(name)) {
            return new RAWMediaFileInstance(folder, filePath, dateMod, (RAWMediaFileVersion)mediafileVersion);
        } else if (supportedJPGFileType(name)) {
            return new JPGMediaFileInstance(folder, filePath, dateMod, (JPGMediaFileVersion)mediafileVersion);
        } else if (supportedVideoFileType(name)) {
            return new VideoMediaFileInstance(folder, filePath, dateMod, (VideoMediaFileVersion)mediafileVersion);
        } else {
            return new MediaFileInstance(folder, filePath, dateMod, mediafileVersion);
        }
    }

    public void saveMediaFileInstance(MediaFileInstance mediaFileInstance) {
        saveMediaFileInstance(mediaFileInstance, false);
    }

    private void saveMediaFileInstance(MediaFileInstance mediaFileInstance, boolean batch) {
        saveMediaFileInstances(Collections.singleton(mediaFileInstance), batch);
    }

    public void saveMediaFileInstances(Collection<? extends MediaFileInstance> mediaFileInstances) {
        saveMediaFileInstances(mediaFileInstances, false);
    }

    public void saveMediaFileInstances(Collection<? extends MediaFileInstance> mediaFileInstances, boolean batch) {
        for (MediaFileInstance file : mediaFileInstances) {
            if (file.getId() > -1)
                mediaFileInstanceDAO.merge(file, batch);
            else
                mediaFileInstanceDAO.persist(file, batch);
        }
    }

    public void deleteMediaFileInstances(Collection<? extends MediaFileInstance> mediaFileInstances) {
        for (MediaFileInstance file : mediaFileInstances) {
            if (file.getId() > -1)
                mediaFileInstanceDAO.delete(file);
        }
    }

    public void updateMediafileInstance(MediaFileInstance Mediafile) {
        mediaFileInstanceDAO.merge(Mediafile);
    }

    public static void main(String[] args) {
        final MediaFileInstanceService mediafileService = new MediaFileInstanceService();
//        mediafileService.syncFolder(Paths.get("g:\\Pictures\\Photos\\DBSaved\\"), Paths.get("h:\\Képek\\Photos\\Processed"));
    }

    public List<MediaFileInstance> getMediaFilesInstancesFromPath(Path path, boolean recursive) {
        final Drive localDrive = driveService.getLocalDrive(path.toString().substring(0, 1));
        return mediaFileInstanceDAO.getByPath(localDrive, path, recursive, true);
    }

    public void flush() {
        mediaFileInstanceDAO.flush();
    }

    public void close() {
        mediaFileInstanceDAO.close();
    }

    public <V> Boolean syncFolder(Path source, Path target, ProgressLeakingTask<V> progress) {
/*        final Drive targetDrive = driveService.getLocalDrive(target.toString().substring(0, 1));
        if (targetDrive == null) return false;
        List<MediaFileInstance> filesInFolderFromDB = getMediaFilesInstancesFromPath(source, true);
        int progressing = 0;
        progress.updateProgress(progressing, filesInFolderFromDB.size());
        inputLoop:
        for (MediaFileInstance sourceMediaFile : filesInFolderFromDB) {
            progress.updateProgress(progressing++, filesInFolderFromDB.size());
            List<MediaFileInstance> filesInTarget = mediaFileInstanceDAO.getMediaFilesFromPathOfImage(sourceMediaFile.getImage(), targetDrive, target);
            if (filesInTarget.size() == 0) continue;
            final String subFolder = sourceMediaFile.getFilePath().toString().substring(source.toString().length());
            HashMap<String, Set<MediaFileInstance>> versions = new HashMap<>();
            MediaFileInstance atPlace = null;
            boolean atPlaceMatch = false;
            for (MediaFileInstance mediaFileToMove : filesInTarget) {
                Set<MediaFileInstance> mediaFiles = versions.get(mediaFileToMove.getFilehash());
                if (mediaFiles == null) {
                    mediaFiles = new HashSet<>();
                }
                mediaFiles.add(mediaFileToMove);
                for (MediaFileInstance mediaFile : mediaFiles) {
                    if (mediaFile.getFilePath().getParent().toString().equals(target.toString() + subFolder)) {
                        atPlace = mediaFile;
                        atPlaceMatch = mediaFile.getFilehash().equals(sourceMediaFile.getFilehash());
                        break;
                    }
                }
                versions.put(mediaFileToMove.getFilehash(), mediaFiles);
            }
            Set<MediaFileInstance> exactMatch = versions.get(sourceMediaFile.getFilehash());
            boolean originalPlace = true;
            if (atPlace != null) {
                if (atPlaceMatch || (exactMatch == null && versions.size() == 1)) {
                    originalPlace = false;
                    Set<MediaFileInstance> mediaFiles = versions.get(atPlace.getFilehash());
                    mediaFiles.remove(atPlace);
                    versions.put(atPlace.getFilehash(), mediaFiles);
                }
            }
            if (exactMatch != null) {
                versions.remove(sourceMediaFile.getFilehash());
                int j = 1;
                for (Set<MediaFileInstance> value : versions.values()) {
                    for (MediaFileInstance mediaFileToMove : value) {
                        renameMediaFile(mediaFileToMove, Paths.get(getFreeDir(target.toString()+"\\conflict\\", subFolder) + subFolder), TableViewMediaFile.WriteMethod.MOVE, false);
                        j++;
                    }
                }
                for (MediaFileInstance mediaFileToMove : exactMatch) {
                    renameMediaFile(mediaFileToMove, Paths.get((originalPlace ? target.toString() : getFreeDir(target.toString()+"\\duplicate\\", subFolder)) + subFolder), TableViewMediaFile.WriteMethod.MOVE, false);
                    originalPlace = false;
                }
            } else if (versions.size() == 1) {
                for (Set<MediaFileInstance> value : versions.values()) {
                    for (MediaFileInstance mediaFileToMove : value) {
                        renameMediaFile(mediaFileToMove, Paths.get((originalPlace ? target.toString() : getFreeDir(target.toString()+"\\duplicate\\", subFolder)) + subFolder), TableViewMediaFile.WriteMethod.MOVE, false);
                        originalPlace = false;
                    }
                }
            } else {
                for (Set<MediaFileInstance> value : versions.values()) {
                    for (MediaFileInstance mediaFileToMove : value) {
                        renameMediaFile(mediaFileToMove, Paths.get(getFreeDir(target.toString()+"\\conflict\\", subFolder) + subFolder), TableViewMediaFile.WriteMethod.MOVE, false);
                    }
                }
            }
        }*/
        return true;
    }
    private String getFreeDir(String input, String subFolder) {
        int i  = 1;
        while (true) {
            if (!new File(input+i+subFolder).exists()) return input+i;
            i++;
        }
    }

    public Set<MediafileInstanceDTO> reOrganizeFilesInSubFolders(Path path, ProgressLeakingTask progress) {
        Set<MediafileInstanceDTO> result = new HashSet<>();
        //TODO this is missing
/*        if (driveService.getLocalDrive(path.toString().substring(0, 1)) == null) return result;
        List<MediaFileInstance> filesInFolderFromDB = getMediaFilesInstancesFromPath(path, true);
        HashMap<String, MediaFileInstance> pathToMediaFile = new HashMap<>();
        filesInFolderFromDB.forEach(f -> pathToMediaFile.put(f.getFilePath().toString().toLowerCase(), f));
        HashSet<Path> paths = new HashSet<>();
        try {
            Files.find(path, Integer.MAX_VALUE,
                    (filePath, fileAttr) -> fileAttr.isRegularFile() && supportedFileType(filePath.toFile()))
                    .forEach(paths::add);
        } catch (IOException e) {
            e.printStackTrace();
        }
        int progressing = 0;
        progress.updateProgress(progressing, paths.size());
        HashSet<File> unknownFiles = new HashSet<>();
        //remove exact matches
        for (Path path1 : paths) {
             MediaFileInstance found = null;
/*            for (MediaFileInstance mediaFile : filesInFolderFromDB) {
                if (mediaFile.getFilePath().equals(path1)) {
                    found = mediaFile;
                    break;
                }
            }
* /
            found = pathToMediaFile.get(path1.toString().toLowerCase());
            if (found != null) {
                filesInFolderFromDB.remove(found);
                pathToMediaFile.remove(path1.toString().toLowerCase());
            } else {
                unknownFiles.add(path1.toFile());
            }
            progressing++;
            progress.updateProgress(progressing, paths.size() + unknownFiles.size());
        }
        //pick the first matching
        Set<MediaFileInstance> toSave = new HashSet<>();
        for (File unknownFile : unknownFiles) {
            System.out.println(unknownFile);
            progressing++;
            progress.updateProgress(progressing, paths.size() + unknownFiles.size());
            MediaFileInstance mediaFile = null;
            String fileName = unknownFile.getName().toLowerCase();
            BasicFileAttributes attrs = org.nyusziful.pictureorganizer.Service.Rename.StaticTools.getFileAttributes(unknownFile);
            final Timestamp dateMod = new Timestamp(attrs.lastModifiedTime().toMillis());
            for (MediaFileInstance potentialMediaFileFromList : filesInFolderFromDB) {
                if (fileName.equals(potentialMediaFileFromList.getFilename().toLowerCase()) && potentialMediaFileFromList.getSize() == attrs.size() && potentialMediaFileFromList.getDateMod().toInstant().toEpochMilli() == dateMod.toInstant().toEpochMilli()) {
                    mediaFile = potentialMediaFileFromList;
                    break;
                }
            }
            if (mediaFile == null) {
                result.add(getMediafileDTO(readMediaFileInstance(unknownFile)));
            } else {
                mediaFile.updateFolder(folderService.getFolder(unknownFile.getParentFile().toPath()));
                toSave.add(mediaFile);
                filesInFolderFromDB.remove(mediaFile);
            }
        }
        saveMediaFiles(toSave);
        deleteMediaFiles(filesInFolderFromDB);*/
        return result;
    }

    public Set<MediafileInstanceDTO> readMediaFilesFromFolder(Path path, Boolean original, boolean force, ZoneId zone, String notes, MainController.ReadTask progress) {
        Set<MediafileInstanceDTO> result = new HashSet<>();
        readMediaFilesFromFolderInternal(path, original, force, zone, notes, progress).forEach(mf -> result.add(getMediafileInstanceDTO(mf)));
        return result;
    }

    public Collection<MediaFileInstance> readMediaFilesFromFolderInternal(Path path, Boolean original, boolean force, ZoneId zone, String notes, MainController.ReadTask progress) {
        long start = System.nanoTime();
        HashMap<String, MediaFileInstance> mediaFileInstanceByFilename = new HashMap<>();
        Set<MediaFileInstance> sidecarJPGs = new HashSet<>();
        long getDrive = System.nanoTime();
        Drive drive = driveService.getLocalDrive(path.toString().substring(0, 1));
        if (drive == null) {
            throw new RuntimeException("Drive not found");
        }
        long getFolder = System.nanoTime();
        Folder folder = folderService.getFolder(path);
        long getFiles = System.nanoTime();
        List<MediaFileInstance> filesInFolderFromDB = getMediaFilesInstancesFromPath(path, false);
        // Batch discipline (scale-prep rule 3): the bulk read above ran batch=true and
        // left the shared EntityManager open — commit and release the connection
        // before any file I/O (hashing, EXIF reads) starts.
        mediaFileInstanceDAO.close();
        long lists = System.nanoTime();
        HashMap<String, MediaFileInstance> filesInFolderFromDBByFilename = new HashMap<>();
        for (MediaFileInstance file : filesInFolderFromDB) {
            filesInFolderFromDBByFilename.put(file.getFilePath().toString().toLowerCase(), file);
        }
        long readfiles = System.nanoTime();
        for (File file : path.toFile().listFiles()) {
            MediaFileInstance mediaFileInstance = readMediaFileInstance(file, filesInFolderFromDBByFilename, folder, original, force, zone, notes);
            if (mediaFileInstance != null) {
                if (original && mediaFileInstance instanceof JPGMediaFileInstance && !((JPGMediaFile)mediaFileInstance.getMediaFileVersion().getMediaFile()).isStandalone())
                    sidecarJPGs.add(mediaFileInstance);
                mediaFileInstanceByFilename.put(file.getName(), mediaFileInstance);
                if (progress != null) progress.increaseProgress();
            }
            // Batch discipline (scale-prep rule 3): one transaction per file — commit
            // this file's batched DB work and release the connection before the next
            // file's hashing/EXIF I/O runs. Also makes an interrupted scan resume at
            // file granularity (pairs with the ADR-001 idempotent guard).
            mediaFileInstanceDAO.close();
        }
        long writeDB = System.nanoTime();
        mediaFileInstanceDAO.close();
        long removeFiles = System.nanoTime();
        filesInFolderFromDB.removeAll(mediaFileInstanceByFilename.values());
        deleteMediaFileInstances(filesInFolderFromDB);
        long listupdate = System.nanoTime();
        mediaFileInstanceByFilename.remove(null);
        if (original) sidecarJPGs.forEach(JPGmediaFileInstance -> {
            String filename = JPGmediaFileInstance.getFilename();
            String ext = FilenameUtils.getExtension(filename);
            filename = filename.replaceFirst(ext+"$", "ARW");
            MediaFileInstance RAWmediaFileInstance = mediaFileInstanceByFilename.get(filename);
            if (RAWmediaFileInstance != null && !RAWmediaFileInstance.getMediaFileVersion().getMediaFile().equals(JPGmediaFileInstance.getMediaFileVersion().getMediaFile().getMainMediaFile())) {
                JPGmediaFileInstance.getMediaFileVersion().getMediaFile().setMainMediaFile(RAWmediaFileInstance.getMediaFileVersion().getMediaFile());
                MediaFileService.getInstance().saveMediaFile(JPGmediaFileInstance.getMediaFileVersion().getMediaFile());
            }
        });
        long end = System.nanoTime();
        if (false) System.out.println(
                "Init  " + TimeUnit.NANOSECONDS.toMillis(getDrive - start)
                        + "\nDrive " + TimeUnit.NANOSECONDS.toMillis(getFolder - getDrive)
                        + "\nFolde " + TimeUnit.NANOSECONDS.toMillis(getFiles - getFolder)
                        + "\nFiles  " + TimeUnit.NANOSECONDS.toMillis(lists - getFiles)
                        + "\nLists " + TimeUnit.NANOSECONDS.toMillis(readfiles - lists)
                        + "\nRead   " + TimeUnit.NANOSECONDS.toMillis(writeDB - readfiles)
                        + "\nComit   " + TimeUnit.NANOSECONDS.toMillis(removeFiles - writeDB)
                        + "\nDelet  " + TimeUnit.NANOSECONDS.toMillis(listupdate - removeFiles)
                        + "\nWhole " + TimeUnit.NANOSECONDS.toMillis(end - start)

        );
        System.out.println(path + " done in " + TimeUnit.NANOSECONDS.toMillis(end - start));
        return mediaFileInstanceByFilename.values();
    }

    public MediaFileInstance readMediaFileInstance(File file) {
        MediaFileInstance result = mediaFileInstanceDAO.getByFile(driveService.getLocalDrive(file.toPath()), file.toPath(), false);
        if (result == null) result = readMediaFileInstance(file, new HashMap<>(), folderService.getFolder(file.getParentFile().toPath()), null, false, CommonProperties.getInstance().getZone(), "");
        mediaFileInstanceDAO.close();
        return result;
    }

    private MediaFileInstance readMediaFileInstance(File file, HashMap<String, MediaFileInstance> filesInFolderByFilename, Folder folder, Boolean original, boolean force, ZoneId zone, String notes) {
        if (notes == null) notes = "";
        Path filePath = file.toPath();
        BasicFileAttributes attrs = org.nyusziful.pictureorganizer.Service.Rename.StaticTools.getFileAttributes(file);
        MediaFileInstance mediaFileInstance = null;
        long start = System.nanoTime();
        if (!attrs.isDirectory() && attrs.isRegularFile() && supportedFileType(filePath.getFileName().toString())) {
            Set<String> whatToSave = new HashSet<>();
            mediaFileInstance = filesInFolderByFilename.get(filePath.toString().toLowerCase());
            boolean newInstance = mediaFileInstance == null;
            assert folder != null;
            final Timestamp dateMod = new Timestamp(attrs.lastModifiedTime().toMillis());
            dateMod.setNanos(0);
            ArrayList<Long> times = new ArrayList<>();
            final long fileSize = attrs.size();
            // PRESERVATION RULE (ADR-001 / REPORT.md scale-prep rule 5): this
            // (drive,path) + size + mtime short-circuit IS the scan's resumability
            // mechanism. Do NOT replace it with a checkpoint file or an
            // "already scanned this folder, skip it" shortcut — new/changed files
            // surface via the size+mtime delta on every walk; untouched files are
            // a fast skip. A folder-level shortcut silently drops new-file detection.
            if (       force
                    || newInstance
                    || mediaFileInstance.getMediaFileVersion().getSize() != fileSize
                    || mediaFileInstance.getDateMod().compareTo(dateMod) != 0
//                    || (mediaFileInstance instanceof VideoMediaFileInstance && !file.getName().endsWith(".MTS") && ((VideoMediaFileVersion)mediaFileInstance.getMediaFileVersion().getMedia().)..getDuration() == 0))
            ) {
                final String name = filePath.getFileName().toString();
                System.out.println(file.toPath());
                ImageDTO imageDTO = getHash(filePath.toFile());
                times.add(System.nanoTime());
                Meta meta = ExifService.readMeta(filePath.toFile(), zone);
                times.add(System.nanoTime());
                Image image;
                image = imageService.getImage(imageDTO, true);
                if (image == null) {
                    image = new Image(imageDTO.mediaHash, imageDTO.type, meta.make, meta.model);
                    // Identity-stable parsed columns (PARSED-COLUMNS-PROPOSAL.md).
                    image.setCameraSerial(meta.cameraSerial);
                    image.setPixelWidth(meta.pixelWidth);
                    image.setPixelHeight(meta.pixelHeight);
                    whatToSave.add("image");
                } else if (image.getCamera_model() == null) {
                    image.setCamera_model(meta.model);
                    whatToSave.add("image");
                } else if (image.getCamera_make() == null) {
                    image.setCamera_make(meta.make);
                    whatToSave.add("image");
                }
                times.add(System.nanoTime());

                MediaFile mediaFile = newInstance ? null : mediaFileInstance.getMediaFileVersion().getMediaFile();

                MediaFileVersion mediafileVersion = MediaFileVersionService.getInstance().getMediafileVersion(imageDTO.fullHash);
                if (mediafileVersion == null) {
                    MediaFile fromDB = MediaFileService.getInstance().getMediafileByImage(imageDTO.mediaHash, imageDTO.type, meta.shotnumber);
                    if (mediaFile == null) mediaFile = fromDB;
                    else if (!mediaFile.equals(fromDB)) notes += " New versions (id="+mediafileVersion.getId()+") MediaFile doesn't match with the old (id=" + mediaFileInstance.getMediaFileVersion().getId() + ") ones.";
                    mediaFile = MediaFileService.getInstance().getMediafileByImage(imageDTO.mediaHash, imageDTO.type, meta.shotnumber);
                    if (mediaFile == null) {
                        mediaFile = MediaFileService.getInstance().createMediaFile(name, meta);
                        whatToSave.add("mediaFile");
                    }
                    mediafileVersion = MediaFileVersionService.getInstance().createMediaFileVersion(name, meta, imageDTO, fileSize, mediaFile, newInstance ? null : mediaFileInstance.getMediaFileVersion(), MediaFileHash.EMPTYHASH.equals(imageDTO.mediaHash));
                    Media mainMedia = MediaFileVersionService.getInstance().createMedia(mediafileVersion, image, meta, Media.MediaType.MAIN);
                    // exif_hash slot (HashSlots): store the real digest, NULL when absent.
                    mainMedia.setExifHash(org.nyusziful.pictureorganizer.Service.Hash.HashSlots.isContentHash(imageDTO.exifHash) ? imageDTO.exifHash : null);
                    mediafileVersion.getMedia().add(mainMedia);
                    whatToSave.add("version");
                } else if (!newInstance) {
                    if (!mediafileVersion.getMediaFile().equals(mediaFile)) notes += " New versions (id="+mediafileVersion.getId()+") MediaFile doesn't match with the old (id=" + mediaFileInstance.getMediaFileVersion().getId() + ") ones.";
                }

                if (newInstance) {
                    mediaFileInstance = createMediaFileInstance(name, folder, filePath, dateMod, mediafileVersion);
                    whatToSave.add("instance");
                } else {
                    if (!mediaFileInstance.getMediaFileVersion().equals(mediafileVersion)) {
                        mediaFileInstance.setMediaFileVersion(mediafileVersion);
                        whatToSave.add("instance");
                    }
                }
                times.add(System.nanoTime());
            }
            if (Boolean.TRUE.equals(original) && !mediaFileInstance.getMediaFileVersion().equals(mediaFileInstance.getMediaFileVersion().getMediaFile().getOriginalVersion())) {
                    mediaFileInstance.getMediaFileVersion().getMediaFile().setOriginalVersion(mediaFileInstance.getMediaFileVersion());
                    whatToSave.add("mediaFile");
            }


            long WriteToDBStart = System.nanoTime();
            if (whatToSave.contains("image")) {
                for (Media media : mediaFileInstance.getMediaFileVersion().getMedia()) {
                    imageService.saveImage(media.getImage(),true);
                }
            }
            if (whatToSave.contains("mediaFile")) {
                MediaFileService.getInstance().saveMediaFile(mediaFileInstance.getMediaFileVersion().getMediaFile(),true);
            }
            if (whatToSave.contains("version")) {
                MediaFileVersionService.getInstance().saveMediaFileVersion(mediaFileInstance.getMediaFileVersion(),true);
                for (Media media : mediaFileInstance.getMediaFileVersion().getMedia()) {
                    mediaDAO.persist(media, true);
                }
            }
            if (whatToSave.contains("instance")) {
                saveMediaFileInstance(mediaFileInstance,true);
                filesInFolderByFilename.put(mediaFileInstance.getFilePath().toString().toLowerCase(), mediaFileInstance);
            }
            mediaDAO.flush();
            long WriteToDBEnd = System.nanoTime();
            if (false) {
                Long prevTime = null;
                for (Long time : times) {
                    if (prevTime != null) System.out.println(TimeUnit.NANOSECONDS.toMillis(time - prevTime));
                    prevTime = time;
                }
            }
        }
        return mediaFileInstance;
    }

    public String getMediaFileName(MediafileInstanceDTO mediafileInstanceDTO, String nameVersion) {
        MediaFileInstance mediaFile = getMediaFileInstance(mediafileInstanceDTO, true);
        if (mediaFile == null) return mediafileInstanceDTO.filename;
        return RenameService.getName(mediaFile, nameVersion, Integer.toString(mediaFile.getMediaFileVersion().getVersionNumber()));
    }

    public boolean renameMediaFileInstance(MediafileInstanceDTO mediafileInstanceDTO, Path newPath, TableViewMediaFileInstance.WriteMethod writeMethod, boolean overwrite) {
        MediaFileInstance mediaFileInstance = getMediaFileInstance(mediafileInstanceDTO, true);
        return renameMediaFileInstance(mediaFileInstance, newPath, writeMethod, overwrite);
    }

    public boolean renameMediaFileInstance(MediaFileInstance mediaFileInstance, Path newPath, TableViewMediaFileInstance.WriteMethod writeMethod, boolean overwrite) {
        // Writer freeze (D-15): wraps RenameService.write and may create an .xmp sidecar.
        ClassificationLock.assertWritesAllowed("renameMediaFileInstance", mediaFileInstance.getFilePath());
        final boolean rename = RenameService.write(mediaFileInstance.getFilePath(), newPath, writeMethod, overwrite);
        if (overwrite || rename) {
            Folder folder = folderService.getFolder(newPath.getParent());
            if (TableViewMediaFileInstance.WriteMethod.COPY.equals(writeMethod)) {
                try {
                    mediaFileInstance = (MediaFileInstance) mediaFileInstance.clone();
                } catch (CloneNotSupportedException e) {
                    e.printStackTrace();
                }
//                mediaFileInstance = readMediaFile(newPath.toFile(), null, folder, mediaFileInstance.isOriginal(), false, mediaFileInstance.getDateStored().getZone(), null);
            }
            mediaFileInstance.updatePath(folder, newPath);

            if (mediaFileInstance instanceof RAWMediaFileInstance && !((RAWMediaFileInstance) mediaFileInstance).isXMPattached()) {
                ((RAWMediaFileInstance) mediaFileInstance).setXMPattached(createXmp(mediaFileInstance.getFilePath().toFile()) != null);
            }

            saveMediaFileInstance(mediaFileInstance);
        }

        return rename;
    }

    public List<MediaFileInstance> getMediaFilesInstancesByVersion(MediaFileVersion mediaFileVersion) {
        return mediaFileInstanceDAO.getByVersion(mediaFileVersion);
    }
    public List<MediaFileInstance> getMediaFilesInstancesByMediaFile(MediaFile mediaFile) {
        return mediaFileInstanceDAO.getByMediaFile(mediaFile);
    }

    public Collection<MediaFileInstance> getMediaFileInstances(Collection<Integer> mediaFileInstanceIDs) {
        return mediaFileInstanceDAO.getByIds(mediaFileInstanceIDs);
    }
}