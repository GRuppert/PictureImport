package org.nyusziful.pictureorganizer.Main;

import org.nyusziful.pictureorganizer.DAL.DAO.ImageDAOImplHib;
import org.nyusziful.pictureorganizer.DAL.DAO.MediaFileInstanceDAO;
import org.nyusziful.pictureorganizer.DAL.DAO.MediaFileInstanceDAOImplHib;
import org.nyusziful.pictureorganizer.DAL.Entity.Drive;
import org.nyusziful.pictureorganizer.DAL.Entity.Image;
import org.nyusziful.pictureorganizer.DAL.Entity.MediaFileInstance;
import org.nyusziful.pictureorganizer.DAL.JPAConnection;
import org.nyusziful.pictureorganizer.DTO.ImageDTO;
import org.nyusziful.pictureorganizer.DTO.MediafileInstanceDTO;
import org.nyusziful.pictureorganizer.Service.DriveService;
import org.nyusziful.pictureorganizer.Service.ExifUtils.ExifService;
import org.nyusziful.pictureorganizer.Service.FolderService;
import org.nyusziful.pictureorganizer.Service.ImageService;
import org.nyusziful.pictureorganizer.Service.MediaFileInstanceService;
import org.nyusziful.pictureorganizer.Service.Rename.RenameService;
import org.nyusziful.pictureorganizer.UI.Model.TableViewMediaFileInstance;
import org.nyusziful.pictureorganizer.UI.StaticTools;

import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.List;

import static org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash.getFullHash;
import static org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash.getHash;
import static org.nyusziful.pictureorganizer.UI.StaticTools.*;

/**
 * Toolbox of one-off maintenance and repair utilities for the picture library.
 * None of these are reachable from the UI: a utility is run by name,
 * {@code PresetUseCases <tool> [--force]} — see {@link #main}. Run without arguments
 * to list the available tools. Hardcoded paths/IDs still need review before each run.
 *
 * <p>Utilities fall into three groups:
 * <ul>
 *   <li><b>Live</b> — compile against the current MediaFile/Version/Instance model and
 *       can be run as-is: {@link #read}, {@link #readJPGBakHash}, {@link #repairMP4},
 *       {@link #getDirHash}, {@link #ReadSequence}, {@link #progressDiag}.</li>
 *   <li><b>Dormant</b> — bodies commented out because they predate the
 *       MediaFile → MediaFileVersion/MediaFileInstance split (2023) and their entities or
 *       DAO queries no longer exist: {@link #readDBExif2}, {@link #readDBExif},
 *       {@link #addOrigFilename}, {@link #migrationV4}, {@link #osNev}, {@link #recover},
 *       {@code updateFolder}.</li>
 *   <li><b>Scratchpad</b> — {@link #test} is a graveyard of nested commented experiments,
 *       kept for reference only.</li>
 * </ul>
 *
 * <p><b>Warning:</b> most utilities mutate the database and/or move, rename, or delete
 * files under the hardcoded paths. Review the target paths and the DB mode
 * ({@link JPAConnection#setMode}) before every run, and do not run them while a
 * classification writer-freeze ({@code ClassificationLock}) is active.
 *
 * <p><b>Promote on touch:</b> this class is a transitional catalog, not a destination.
 * Whenever a tool here is next actually needed, promote it instead of running it as-is:
 * move it to its own class in a {@code Main.tools} package behind a small interface
 * ({@code name()}, {@code description()}, {@code destructive()}, {@code run(String[] args)}),
 * and turn its hardcoded paths/IDs into arguments whose defaults are today's values —
 * {@code BaselineScan} ({@code <root> [--sample ...] [--force]}) is the house pattern to copy.
 * Once a dormant method's javadoc records what it did, its commented body can be deleted;
 * git history is the archive, the javadoc is the index.
 */
public class PresetUseCases {
    private static long fileSizeCountTotal = 0;
    private static long fileSizeCount = 0;
    private static long fileCountTotal = 0;
    private static long fileCount = 0;
    private static long prevTime = System.nanoTime();

    /** A runnable utility: one-line description, whether it needs {@code --force}, and the action. */
    private record Tool(String description, boolean requiresForce, Runnable action) {}

    /** Catalog of runnable (LIVE) utilities. Dormant methods are documented but not registered. */
    private static final Map<String, Tool> TOOLS = new LinkedHashMap<>();
    static {
        TOOLS.put("read", new Tool(
                "register all media files under the hardcoded root into the DEV DB (edit root in read())",
                false, PresetUseCases::read));
        TOOLS.put("readJPGBakHash", new Tool(
                "fill originalFileHash of invalid JPG images from .bak siblings (DB update only)",
                false, PresetUseCases::readJPGBakHash));
        TOOLS.put("repairMP4", new Tool(
                "re-hash invalid MP4 images; corrects or merges image rows (merge DELETES the duplicate row)",
                true, PresetUseCases::repairMP4));
        TOOLS.put("readSequence", new Tool(
                "generate shotnumber UPDATE SQL from EXIF SequenceNumber into e:\\sequence.csv (old schema)",
                false, PresetUseCases::ReadSequence));
    }

    /**
     * Entry point: {@code PresetUseCases <tool> [--force]}.
     * Without arguments, lists the registered tools with their descriptions. Tools whose
     * {@link Tool#requiresForce()} flag is set refuse to run unless {@code --force} is passed.
     * Dormant utilities (commented-out bodies) are not registered — see the class javadoc.
     *
     * <p>The comment block at the end of this method preserves invocations of dormant tools
     * from past maintenance sessions as usage examples.
     */
    public static void main(String[] args) {
        if (args.length == 0) {
            System.out.println("Usage: PresetUseCases <tool> [--force]");
            System.out.println("Available tools:");
            TOOLS.forEach((name, tool) -> System.out.printf("  %-16s %s%s%n",
                    name, tool.description(), tool.requiresForce() ? " [--force required]" : ""));
            return;
        }
        Tool tool = TOOLS.get(args[0]);
        if (tool == null) {
            System.err.println("Unknown tool: " + args[0] + " - run without arguments to list tools.");
            System.exit(1);
        }
        if (tool.requiresForce() && !Arrays.asList(args).contains("--force")) {
            System.err.println(args[0] + " modifies or deletes DB rows; re-run with --force.");
            System.exit(2);
        }
        tool.action().run();
/*      Invocations of dormant tools from past sessions, kept as usage examples:
        ReadSequence();
        addOrigFilename();
        repairMP4();
        ExifService.originalJPG(new File("e:\\Work\\Testfiles\\jpgOrig\\comp\\1\\V5_K2015-07-1_1@13-5_9-01(+0200)(Sat)-9d4a49eac2a2f1881ec75b8ec7cc3303-ae3af2ee22193e0d8d39ae3df3c6a441-WP_20150711_15_59_03_Pro__highres.jpg"));
        ExifService.originalJPG(new File("e:\\Work\\Testfiles\\jpgOrig\\comp\\1\\V5_K2015-07-1_2@05-1_9-31(+0200)(Sun)-a2612d542f9e0349e6247811e0e973c5-b182d0b5f660f245d4ec3fe9973246ea-DSC08954.JPG "));
        ExifService.originalJPG(new File("e:\\Work\\Testfiles\\jpgOrig\\comp\\2\\V5_K2015-07-1_1@13-5_9-01(+0200)(Sat)-9d4a49eac2a2f1881ec75b8ec7cc3303-ae3af2ee22193e0d8d39ae3df3c6a441-WP_20150711_15_59_03_Pro__highres.jpg"));
        ExifService.originalJPG(new File("e:\\Work\\Testfiles\\jpgOrig\\comp\\2\\V5_K2015-07-1_2@05-1_9-31(+0200)(Sun)-a2612d542f9e0349e6247811e0e973c5-b182d0b5f660f245d4ec3fe9973246ea-DSC08954.JPG "));
        FolderService folderService = new FolderService();
        Folder folder = folderService.getFolder(Paths.get("E:\\ŰÜüű"));
        System.out.println(folder);
        updateFolder(Paths.get("G:\\Pictures\\Photos"), 1, 0);
        updateFolder(Paths.get("D:\\Képek"), drives.get(7), 0, false, "arw", ZoneId.systemDefault());
        updateFolder(Paths.get("E:\\temp"), 2, 0);
        recover();
        updateFolder(Paths.get("E:\\Képek\\ExifBackupTest\\try1"), true,null, ZoneId.systemDefault());
        // pre-split bulk rename example:
        Set<MediaFile> filesFailing = new HashSet<>();
        MediafileService mfs = new MediafileService();
        final Set<MediaFile> mediaFiles = mfs.readMediaFilesFromFolderRecursive(Paths.get("E:\\Work\\Testfiles\\New folder"), true, false, ZoneId.systemDefault(), filesFailing);
        HashMap<String, MediaFile> renaming = new HashMap<>();
        mediaFiles.forEach(mf -> renaming.put(mfs.getMediaFileName(mf, "6"), mf));
        renaming.forEach((newName,mf) -> mfs.renameMediaFile(mf, Paths.get(mf.getFilePath().getParent()+"\\"+newName), TableViewMediaFile.WriteMethod.MOVE, false));
        System.out.println("done");
        updateFolder(Paths.get("e:\\Képek\\PreImportTest\\Run"), true,null, ZoneId.systemDefault());
*/
    }

    /**
     * DORMANT (pre-split entity model). Loaded two specific JPGs of the same shot from the
     * DB and re-parsed their EXIF from the DB-stored blob via {@code JPGMediaFile.readDBExif()},
     * to compare what was persisted for a timezone-shifted duplicate pair.
     *
     * <p>Not resurrected: {@code JPGMediaFileInstance.readDBExif()} is itself commented out
     * in the current entity model, and the EXIF blob now lives on {@link Image#getExif()}.
     */
    private static void readDBExif2() {
/*
        MediaFile mediaFile = MediafileService.getInstance().getMediaFile(Paths.get("G:\\Pictures\\Photos\\Régi képek\\Original\\Idozona\\2016-03-25 - 2016-04-17 Japán\\Európa\\20160324_060559_GT-I9195I-20160324_060559.jpg"), false);
        if (mediaFile instanceof JPGMediaFile) {
            ((JPGMediaFile) mediaFile).readDBExif();
        }
        mediaFile = MediafileService.getInstance().getMediaFile(Paths.get("G:\\Pictures\\Photos\\Régi képek\\Original\\Idozona\\2016-03-24 - 2016-04-17 Japán Nyers\\2403\\20160324_060559.jpg"), false);
        if (mediaFile instanceof JPGMediaFile) {
            ((JPGMediaFile)mediaFile).readDBExif();
//            MediafileService.getInstance().saveMediaFile(mediaFile);
        }
*/
    }

    /**
     * DORMANT (pre-split entity model). Reconstructed a parseable JPEG in memory from the
     * EXIF blob stored in the DB — {@code ffd8} SOI header + stored EXIF segment +
     * {@code ffda ffd9} SOS/EOI trailer — and ran a metadata parse over it, to verify the
     * DB-stored EXIF backups were readable without touching the original file.
     *
     * <p>Not resurrected: fetched the blob via the pre-split {@code MediafileService.getMediaFile()};
     * today the blob lives on {@link Image#getExif()} and the byte-stitching would need re-testing.
     */
    private static void readDBExif() {
/*
        ExifReadWriteIMR.readFileMeta(new File("G:\\Pictures\\Photos\\Régi képek\\Original\\Idozona\\2016-03-25 - 2016-04-17 Japán\\Európa\\20160324_060559_GT-I9195I-20160324_060559.jpg"), ZoneId.systemDefault());
        byte[] jpgHeader = parseHexBinary("ffd8");//ffe000124A46494600010200000100010000");
        byte[] exif = MediafileService.getInstance().getMediaFile(Paths.get("G:\\Pictures\\Photos\\Régi képek\\Original\\Idozona\\2016-03-25 - 2016-04-17 Japán\\Európa\\20160324_060559_GT-I9195I-20160324_060559.jpg"), false).getExif();
        byte[] jpgClose = parseHexBinary("ffdaffd9");
        int length = exif.length;
        byte[] file = new byte[2 + length + 4];  //resultant array of size first array and second array
        System.arraycopy(jpgHeader, 0, file, 0, 2);
        System.arraycopy(exif, 0, file, 2, length);
        System.arraycopy(jpgClose, 0, file, length + 2, 4);

        InputStream stream = new ByteArrayInputStream(file);
/*
        File file = new File("e:\\temp.jpg");
        file.delete();
        try (FileOutputStream outputStream = new FileOutputStream(file)) {
            outputStream.write(jpgHeader);
            outputStream.write(exif);
            outputStream.write(jpgClose);
        } catch (FileNotFoundException e) {
            e.printStackTrace();
        } catch (IOException e) {
            e.printStackTrace();
        }
* /
        try {
            Metadata metadata = JpegMetadataReader.readMetadata(stream);
            System.out.println(metadata);
        } catch (JpegProcessingException e) {
            e.printStackTrace();
        } catch (IOException e) {
            e.printStackTrace();
        }

 */
    }

    /**
     * DORMANT (pre-split entity model). Data repair: for every media file whose
     * {@code originalFilename} column still held a generated V-format name (i.e.
     * {@code FileNameFactory.getV()} could parse it), re-derived the true original
     * filename via {@code MediaFile.updateVersion()} and saved the batch.
     *
     * <p>Not resurrected: {@code MediaFile.updateVersion()} no longer exists — the
     * closest current equivalent, {@code MediaFileInstance.updateVersion()}, has
     * different semantics (re-links the instance to a version by filename match).
     */
    private static void addOrigFilename() {
/*
        MediafileDAOImplHib hib = new MediafileDAOImplHib();
        List<MediaFile> all = hib.getAll();
        List<MediaFile> empty = new ArrayList<>();
        all.forEach(a-> {if (FileNameFactory.getV(a.getOriginalFilename()) != null) empty.add(a);});
        empty.forEach(MediaFile::updateVersion);
        MediafileService.getInstance().saveMediaFiles(empty, true);
        MediafileService.getInstance().close();
*/
    }

    /**
     * DORMANT (pre-split entity model). One-shot V4→V5 library migration: registered every
     * media file under {@code G:\Pictures\Photos\V4\Gabus} into the DB, then (in a step that
     * was already disabled when this was last live) renamed each to its V6-format name and
     * moved it into {@code g:\Pictures\Photos\DBSaved\<subdir>}.
     *
     * <p>Not resurrected: written against the pre-split {@code MediafileService}/
     * {@code RenameMediaFile} API, and the migration it performed is long finished.
     */
    private static void migrationV4() {
/*
        File dir = new File("G:\\Pictures\\Photos\\V4\\Gabus");
        String toDir = "g:\\Pictures\\Photos\\DBSaved\\";
        File[] directories = dir.listFiles(new FilenameFilter() {
            public boolean accept(File dir, String name) {
                return (new File(dir + "\\" + name).isDirectory());
            }});
        MediafileService mediafileService = MediafileService.getInstance();
        for (File directory : directories) {
            final Set<MediafileDTO> mediaFiles = mediafileService.readMediaFilesFromFolder(directory.toPath(), null, false, CommonProperties.getInstance().getZone(), "", null);
            // rename+move step, already disabled when this was last live:
            //for (MediafileDTO mediafileDTO : mediaFiles) {
            //    RenameMediaFile renameMediaFile = new RenameMediaFile(mediafileDTO, "", "", toDir+directory.getName());
            //    final String newName = mediafileService.getMediaFileName(renameMediaFile.getMediafileDTO(), "6");
            //    renameMediaFile.write(TableViewMediaFile.WriteMethod.MOVE, false);
            //}
        }
*/
    }

    /**
     * LIVE. Bulk DB ingestion: walks every directory under the hardcoded root
     * (currently {@code H:\4TBRed\Képek\Photos}) and registers each folder's media files
     * into the DEV database via {@link MediaFileInstanceService#readMediaFilesFromFolder},
     * creating Drive/Folder/MediaFile/Version/Instance rows as needed (original=false,
     * force=false — already-known unchanged files are skipped).
     *
     * <p>The {@code skip} flag with the commented path-compare line is a manual resume
     * mechanism: after a crash, set the path of the last processed folder to fast-forward.
     * Edit the root dir and DB mode before each run.
     */
    private static void read() {
        //"f:\\Pictures\\Photos"
//        File dir = new File("f:\\Pictures\\Photos");
//        File dir = new File("G:\\Képek\\Photos");
//        File dir = new File("G:\\Pictures\\Photos");
//        File dir = new File("D:\\Képek\\Babi");
//        File dir = new File("D:\\Photos");
//        File dir = new File("E:\\Work\\Testfiles\\NewDBStructureRW");
        JPAConnection.setMode(JPAConnection.DBMode.DEV);

//        File dir = new File("H:\\Photos\\Fekete2TB");
        File dir = new File("H:\\4TBRed\\Képek\\Photos");

        ArrayList<File> directories = new ArrayList<>();
        try {
            Files.walk(dir.toPath())
                    .filter(Files::isDirectory)
                    .forEach(f -> directories.add(f.toFile()));
        } catch (IOException e) {
            e.printStackTrace();
        }
        MediaFileInstanceService mediafileInstanceService = MediaFileInstanceService.getInstance();
        boolean skip = false;
        for (File directory : directories) {
//            if ("H:\\Képek\\Photos\\Új\\Frankfurt\\5100\\PRIVATE\\M4ROOT\\CLIP".equals(directory.toPath().toString())) skip = false;
            if (skip) continue;
            final Set<MediafileInstanceDTO> mediaFiles = mediafileInstanceService.readMediaFilesFromFolder(directory.toPath(), false, false, CommonProperties.getInstance().getZone(), "", null);
/*            for (MediafileDTO mediafileDTO : mediaFiles) {
                RenameMediaFile renameMediaFile = new RenameMediaFile(mediafileDTO, "", "", toDir+directory.getName());
                final String newName = mediafileService.getMediaFileName(renameMediaFile.getMediafileDTO(), "6");
                renameMediaFile.write(TableViewMediaFile.WriteMethod.MOVE, false);
            }*/
        }


    }


    /**
     * RESURRECTED (2026, adapted from the pre-split original). DB repair for JPG images
     * flagged invalid ({@code image.valid = 0, type = 'jpg'}): finds an on-disk instance of
     * each under the target root and fills in {@code originalFileHash} from the pristine
     * bytes — either the {@code <file>.bak} EXIF-backup sibling, or the file itself when it
     * lives in the one hardcoded folder known to hold untouched camera originals — then
     * marks the image valid.
     *
     * <p>Mutates the {@code image} table only; never writes files. Edit the target root and
     * the known-pristine folder suffix before running.
     */
    private static void readJPGBakHash() {
        Path target = Paths.get("H:\\Képek\\Photos");
        DriveService driveService = new DriveService();
        ImageService imageService = new ImageService();
        ImageDAOImplHib imageDAO = new ImageDAOImplHib();
        MediaFileInstanceDAO mediaFileInstanceDAO = new MediaFileInstanceDAOImplHib();
        final Drive targetDrive = driveService.getLocalDrive(target.toString().substring(0, 1));
        List<Image> updateImages = imageDAO.getJPGUpdate();
        Set<Image> toSave = new HashSet<>();
        outerloop:
        for (Image updateImage : updateImages) {
            List<MediaFileInstance> filesInTarget = mediaFileInstanceDAO.getMediaFilesFromPathOfImage(updateImage, targetDrive, target);
            for (MediaFileInstance mediaFileInstance : filesInTarget) {
                if (FolderService.winToDataPath(mediaFileInstance.getFolder().getJavaPath()).endsWith("/Képek/Photos/Új2/6-3 Szilveszter Állatkert AnyuékRigi Frauenlauf/DCIM/100MSDCF")) {
                    updateImage.setOriginalFileHash(getFullHash(mediaFileInstance.getFilePath().toFile()));
                    updateImage.setValid(true);
                    toSave.add(updateImage);
                    continue outerloop;
                }

                File bak = new File(mediaFileInstance.getFilePath().toString() + ".bak");
                if (bak.exists()) {
                    updateImage.setOriginalFileHash(getFullHash(bak));
                    updateImage.setValid(true);
                    toSave.add(updateImage);
                    continue outerloop;
                }
            }
        }
        imageService.saveImage(toSave, false);
    }

    /**
     * RESURRECTED (2026, adapted from the pre-split original). DB repair for MP4 images
     * flagged invalid ({@code image.valid = false, type = 'mp4'}) — these got wrong hashes
     * before the MP4 hashing fix. For each, finds an on-disk instance under the target root
     * whose size still matches the DB record and recomputes the hash:
     * <ul>
     *   <li>no other image row has the recomputed hash → correct this row in place
     *       ({@link Image#correctHash});</li>
     *   <li>another row already owns the hash and the original-name check passes →
     *       re-point this row's media files at it and delete it ({@code ImageDAOImplHib.merge});</li>
     *   <li>otherwise count it as unresolved (printed at the end).</li>
     * </ul>
     *
     * <p>Mutates the {@code image} and {@code media_file} tables; never writes files.
     * TODO(from the original): the merge guard compares {@code getOriginalFilename()} against
     * {@code getOriginalFileHash()} — suspected typo for {@code getOriginalFilename()}, which
     * would make the merge branch nearly unreachable. Preserved as-is (made null-safe) until
     * verified against real data.
     */
    private static void repairMP4() {
//        Path target = Paths.get("G:\\Pictures\\Photos");
//        Path target = Paths.get("H:\\Képek\\Photos");
        Path target = Paths.get("I:\\Photos");
        DriveService driveService = new DriveService();
        ImageService imageService = new ImageService();
        ImageDAOImplHib imageDAO = new ImageDAOImplHib();
        MediaFileInstanceDAO mediaFileInstanceDAO = new MediaFileInstanceDAOImplHib();
        final Drive targetDrive = driveService.getLocalDrive(target.toString().substring(0, 1));
        List<Image> updateImages = imageDAO.getInvalid();
        int i = 0;
        outerloop:
        for (Image updateImage : updateImages) {
            List<MediaFileInstance> filesInTarget = mediaFileInstanceDAO.getMediaFilesFromPathOfImage(updateImage, targetDrive, target);
            for (MediaFileInstance mediaFileInstance : filesInTarget) {
                File file = mediaFileInstance.getFilePath().toFile();
                if (file.exists() && mediaFileInstance.getMediaFileVersion() != null
                        && file.length() == mediaFileInstance.getMediaFileVersion().getSize()) {
                    ImageDTO hash = getHash(file);
                    Image imageByHash = imageDAO.getImageByHash(hash, false);
                    if (imageByHash == null) {
                        updateImage.correctHash(hash);
                        imageService.saveImage(updateImage);
                        continue outerloop;
                    } else {
                        if ((updateImage.getOriginalFilename() == null && imageByHash.getOriginalFilename() == null)
                                || (updateImage.getOriginalFilename() != null
                                    && updateImage.getOriginalFilename().equals(imageByHash.getOriginalFileHash()))) {
                            imageDAO.merge(imageByHash, updateImage);
                            continue outerloop;
                        } else {
                            i++;
                        }
                    }
                }
            }
        }
        System.out.println(i + " invalid mp4 image(s) could not be repaired");
    }

    /**
     * DORMANT (pre-DB rename pipeline; "ősnév" = ancestral/original name). Walked the
     * subdirectories of a duplicates folder ({@code Régi képek\Dupla\Képek}), batch-read
     * EXIF via exiftool (100 files per call), wrapped each file in an
     * {@code AnalyzingMediaFile} and either moved/copied it to its canonical V5 name under
     * the target root or logged why it couldn't be processed.
     *
     * <p>Not resurrected: the {@code AnalyzingMediaFile(Meta)} constructor it needs no longer
     * exists (the body already carries a {@code TODO null!} placeholder from that API break),
     * and the flow is superseded by {@code RenameService}/{@code ImportService}.
     */
    private void osNev() {
/*        ZoneId zone = ZoneId.systemDefault();
        int copyOrMove = MOVE;
        File dirRoot = new File("G:\\Pictures\\Photos\\Régi képek\\Dupla\\Képek");
        Path toDir = Paths.get("G:\\Pictures\\Photos\\V5");
//        File dirRoot = new File("G:\\Pictures\\Photos\\Új");
        System.out.println("---- " + dirRoot.getName() + " ----\n\n");

        File[] dirs = dirRoot.updateFolder(new FilenameFilter() {
            public boolean accept(File dir, String name) {
                return (new File(dir + "\\" + name).isDirectory());
            }});
        Collection<DirectoryElement> directoryElements = getDirectoryElementsNonRecursive(Arrays.asList(dirs), (File dir, String name) -> supportedFileType(name));

        JProgressBar progressBar;
        JDialog progressDialog;
        for(int k = 0; k < dirs.length; k++) {
            File dir1 = dirs[k];
            if(dir1.isDirectory()) {
                System.out.println(dir1.getName());
                File[] content = dir1.updateFolder((File dir, String name) -> supportedFileType(name));
                int chunkSize = 100;//At least 2, exiftool has a different output format for single files
                progressBar = new JProgressBar(0, content.length);
                progressDialog = progressDiag(progressBar);
                for (int j = 0; j*chunkSize < content.length; j++) {
                    ArrayList<File> files = new ArrayList<>();
                    for (int f = 0; (f < chunkSize) && (j*chunkSize + f < content.length); f++) {
                        files.add(content[j*chunkSize + f].getName());
                    }
                    List<Meta> exifToMeta = readFileMeta(files, dir1, zone);
                    Iterator<Meta> iterator = exifToMeta.iterator();
                    int i = 0;
                    while (iterator.hasNext()) {
                        Meta next = iterator.next();
                        //TODO null!
                        AnalyzingMediaFile media = null;
//                        AnalyzingMediaFile media = new AnalyzingMediaFile(next);
                        if (media.getProcessing()) {
                            media.write(copyOrMove);
                        } else {
                            System.out.println(media.getNewName() + ": " + media.getNote());
                        }
                        i++;
                        progressBar.setValue(i + j*chunkSize);
                    }
                }
                progressDialog.dispose();
            }
        }*/
    }

    /**
     * SCRATCHPAD — a graveyard of nested commented experiments, kept for reference only.
     * Layers found inside (newest first): rename-table listing for an import folder;
     * EXIF diff between an original and a damaged JPG; directory-content metadata dump;
     * Java-vs-PowerShell full-hash benchmark over a RAW folder; a one-off V5 file move;
     * corrupt-JPG hash probe; exiftool output diff between two shots of the same frame;
     * directory-tree hash log via {@link #getDirHash}.
     */
    public void test() {
/*        List<String> directories = defaultImportDirectories(new File("G:\\Pictures\\Photos\\Új\\Umag"));
        listOnScreen(createMediafileTable(fileRenameList(directories)));
/*        zone = ZoneId.of("America/Lima");
        /*
        try {
            ArrayList<String[]> readMeta = ExifReadWrite.readMeta(new File("e:\\Képek\\Dev\\ExifDamage\\orig\\DSC07620.JPG"));
            ArrayList<String[]> readMeta1 = ExifReadWrite.readMeta(new File("e:\\Képek\\Dev\\ExifDamage\\digi\\DSC07620.JPG"));
            readMeta.stream().forEach((Meta) -> System.out.println(Meta[0] + " : " + Meta[1]));
            System.out.println("-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-");
            readMeta1.stream().forEach((Meta) -> System.out.println(Meta[0] + " : " + Meta[1]));
        } catch (ImageProcessingException | IOException ex) {
            Logger.getLogger(PicOrganizes.class.getName()).log(Level.SEVERE, null, ex);
        }
        /*        ArrayList<ComparableMediaFile> readDirectoryContent = readDirectoryContent(Paths.get("E:\\temp\\compare\\"));
        for (ComparableMediaFile mFile : readDirectoryContent) {
        System.out.println(mFile.file.getName());
        System.out.println("-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-");
        ArrayList<String[]> readMeta = StaticTools.readMeta(mFile.file);
        for (String[] tagValue : readMeta) {
        System.out.println(tagValue[0] + " : " + tagValue[1]);
        }
        }
        /*        String fullHash = "";
        StringBuilder builder = new StringBuilder();
        File input = new File("K:\\Képek\\Photos\\Nagyok\\Japán\\Nyers");
        long startTime = System.nanoTime();
        try {
        Files.walkFileTree (input.toPath(), new SimpleFileVisitor<Path>() {
        @Override public FileVisitResult
        visitFile(Path file, BasicFileAttributes attrs) throws IOException {
        if (!attrs.isDirectory() && attrs.isRegularFile() && supportedFileType(file.getFileName().toString())) {
        builder.append(StaticTools.getFullHash(file.toFile())).append(" ").append(file.getFileName()).append("\n");
        }
        return FileVisitResult.CONTINUE;
        }
        @Override public FileVisitResult
        visitFileFailed(Path file, IOException exc) {
        StaticTools.errorOut(file.toString(), exc);
        // Skip folders that can't be traversed
        return FileVisitResult.CONTINUE;
        }
        @Override public FileVisitResult
        postVisitDirectory (Path dir, IOException exc) {
        if (exc != null)
        StaticTools.errorOut(dir.toString(), exc);
        // Ignore errors traversing a folder
        return FileVisitResult.CONTINUE;
        }
        });
        FileUtils.writeStringToFile(new File("e:\\java.md5"), builder.toString(), "ISO-8859-1");
        } catch (Exception ex) {
        Logger.getLogger(PicOrganizes.class.getName()).log(Level.SEVERE, null, ex);
        }
        System.out.println(fullHash + " : " + TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-startTime));
        startTime = System.nanoTime();
        try {
        fullHash = StaticTools.getFullHashPS(input);
        } catch (IOException ex) {
        Logger.getLogger(PicOrganizes.class.getName()).log(Level.SEVERE, null, ex);
        }
        System.out.println(fullHash + " : " + TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-startTime));
        /*
        osNev();
        try {
        Path move = Files.move(Paths.get("E:\\temp\\V5\\K2016-05-2_6@19-3_4-36(+0200)(Thu)-9e56374d932984f18cdf67adfdd5789d-9e56374d932984f18cdf67adfdd5789d-_DSC1920.ARW"), Paths.get("G:\\Pictures\\Photos\\V5\\Közös\\V5\\V5_K2016-05-2_6@19-3_4-36(+0200)(Thu)-null-4078f129a436f88812c97b9ae7500199-_DSC1920.ARW"));
        } catch (IOException e) {
        StaticTools.errorOut("Test", e);
        }
        /*        try {
        ArrayList<String> hash = StaticTools.getHash(Paths.get("E:\\rosszJPG"));
        System.out.println("h");
        } catch (IOException ex) {
        Logger.getLogger(PicOrganizes.class.getName()).log(Level.SEVERE, null, ex);
        }
        /*        StaticTools.copyAndBackup(new File("F:\\proba.arw"), new File("E:\\proba.arw"), new File("G:\\proba.arw"));
        String[] command = new String[]{"exiftool", "-a", "-G1", "20160325_130704_ILCE-5100-DSC05306.JPG"};
        //        String[] command = new String[]{"exiftool", "-overwrite_original", "-n", "-DateTimeOriginal=2017:05:10 21:10:36+02:00", "-DocumentID=\"48f57c56c937f9dfe8ffdf73ee979c56\" ", "-OriginalDocumentID=\"48f57c56c937f9dfe8ffdf73ee979c56\" ", "DSC06063.JPG"};
        ArrayList<String> exifTool = StaticTools.exifTool(command, new File("E:\\jatszoter\\jpg"));
        String[] command2 = new String[]{"exiftool", "-a", "-G1", "20160325_050704_ILCE-5100-DSC05306_2.JPG"};
        ArrayList<String> exifTool2 = StaticTools.exifTool(command2, new File("E:\\jatszoter\\jpg"));
        Iterator<String> iterator = exifTool.iterator();
        while (iterator.hasNext()) {
        String next = iterator.next();
        if (!exifTool2.remove(next)) {
        System.out.println(next);
        }
        }
        System.out.println("----------------------------------");
        Iterator<String> iterator2 = exifTool2.iterator();
        while (iterator2.hasNext()) {
        System.out.println(iterator2.next());
        }
         *       osNev();
        if (true) return;
        /*        StringBuffer str = getDirHash(new File("E:\\KÃƒÂ©pek"), new StringBuffer());
        PrintWriter writer = null;
        try {
        writer = new PrintWriter(new File("E:\\hash.txt"), "UTF-8");
        writer.println(str);
        } catch (FileNotFoundException ex) {
        Logger.getLogger(PicOrganizes.class.getName()).log(Level.SEVERE, null, ex);
        } catch (UnsupportedEncodingException ex) {
        Logger.getLogger(PicOrganizes.class.getName()).log(Level.SEVERE, null, ex);
        } finally {
        writer.flush();
        }
         */
//            readMetaDataTest(new File("e:\\DSC07914.ARW"));
//            removeFiles();
//            compare();


            /*        ArrayList<ComparableMediaFile> readDirectoryContent = readDirectoryContent(Paths.get("E:\\temp\\compare\\"));
            for (ComparableMediaFile mFile : readDirectoryContent) {
            System.out.println(mFile.file.getName());
            System.out.println("-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-o-");
            ArrayList<String[]> readMeta = StaticTools.readMeta(mFile.file);
            for (String[] tagValue : readMeta) {
            System.out.println(tagValue[0] + " : " + tagValue[1]);
            }
            }

            /*        String fullHash = "";
            StringBuilder builder = new StringBuilder();
            File input = new File("K:\\Képek\\Photos\\Nagyok\\Japán\\Nyers");
            long startTime = System.nanoTime();
            try {
            Files.walkFileTree (input.toPath(), new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult
            visitFile(Path file, BasicFileAttributes attrs) throws IOException {
            if (!attrs.isDirectory() && attrs.isRegularFile() && supportedFileType(file.getFileName().toString())) {
            builder.append(StaticTools.getFullHash(file.toFile())).append(" ").append(file.getFileName()).append("\n");
            }
            return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult
            visitFileFailed(Path file, IOException exc) {
            StaticTools.errorOut(file.toString(), exc);
            // Skip folders that can't be traversed
            return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult
            postVisitDirectory (Path dir, IOException exc) {
            if (exc != null)
            StaticTools.errorOut(dir.toString(), exc);
            // Ignore errors traversing a folder
            return FileVisitResult.CONTINUE;
            }
            });
            FileUtils.writeStringToFile(new File("e:\\java.md5"), builder.toString(), "ISO-8859-1");
            } catch (Exception ex) {
            Logger.getLogger(PicOrganizes.class.getName()).log(Level.SEVERE, null, ex);
            }
            System.out.println(fullHash + " : " + TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-startTime));
            startTime = System.nanoTime();
            try {
            fullHash = StaticTools.getFullHashPS(input);
            } catch (IOException ex) {
            Logger.getLogger(PicOrganizes.class.getName()).log(Level.SEVERE, null, ex);
            }
            System.out.println(fullHash + " : " + TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-startTime));
            /*
            osNev();
            try {
            Path move = Files.move(Paths.get("E:\\temp\\V5\\K2016-05-2_6@19-3_4-36(+0200)(Thu)-9e56374d932984f18cdf67adfdd5789d-9e56374d932984f18cdf67adfdd5789d-_DSC1920.ARW"), Paths.get("G:\\Pictures\\Photos\\V5\\Közös\\V5\\V5_K2016-05-2_6@19-3_4-36(+0200)(Thu)-null-4078f129a436f88812c97b9ae7500199-_DSC1920.ARW"));
            } catch (IOException e) {
            StaticTools.errorOut("Test", e);
            }
            /*        try {
            ArrayList<String> hash = StaticTools.getHash(Paths.get("E:\\rosszJPG"));
            System.out.println("h");
            } catch (IOException ex) {
            Logger.getLogger(PicOrganizes.class.getName()).log(Level.SEVERE, null, ex);
            }
            /*        StaticTools.copyAndBackup(new File("F:\\proba.arw"), new File("E:\\proba.arw"), new File("G:\\proba.arw"));
            String[] command = new String[]{"exiftool", "-a", "-G1", "20160325_130704_ILCE-5100-DSC05306.JPG"};
            //        String[] command = new String[]{"exiftool", "-overwrite_original", "-n", "-DateTimeOriginal=2017:05:10 21:10:36+02:00", "-DocumentID=\"48f57c56c937f9dfe8ffdf73ee979c56\" ", "-OriginalDocumentID=\"48f57c56c937f9dfe8ffdf73ee979c56\" ", "DSC06063.JPG"};
            ArrayList<String> exifTool = StaticTools.exifTool(command, new File("E:\\jatszoter\\jpg"));
            String[] command2 = new String[]{"exiftool", "-a", "-G1", "20160325_050704_ILCE-5100-DSC05306_2.JPG"};
            ArrayList<String> exifTool2 = StaticTools.exifTool(command2, new File("E:\\jatszoter\\jpg"));
            Iterator<String> iterator = exifTool.iterator();
            while (iterator.hasNext()) {
            String next = iterator.next();
            if (!exifTool2.remove(next)) {
            System.out.println(next);
            }
            }
            System.out.println("----------------------------------");
            Iterator<String> iterator2 = exifTool2.iterator();
            while (iterator2.hasNext()) {
            System.out.println(iterator2.next());
            }
            *       osNev();
            if (true) return;
            /*        StringBuffer str = getDirHash(new File("E:\\KÃƒÂ©pek"), new StringBuffer());
            PrintWriter writer = null;
            try {
            writer = new PrintWriter(new File("E:\\hash.txt"), "UTF-8");
            writer.println(str);
            } catch (FileNotFoundException ex) {
            Logger.getLogger(PicOrganizes.class.getName()).log(Level.SEVERE, null, ex);
            } catch (UnsupportedEncodingException ex) {
            Logger.getLogger(PicOrganizes.class.getName()).log(Level.SEVERE, null, ex);
            } finally {
            writer.flush();
            }
            */
//            readMetaDataTest(new File("e:\\DSC07914.ARW"));
//            removeFiles();
//            compare();

    }

    /**
     * LIVE helper. Wraps a {@link JProgressBar} in a modeless Swing dialog so the
     * long-running utilities in this class can show progress without a JavaFX UI.
     */
    public static JDialog progressDiag(JProgressBar bar) {
        JDialog progressDialog = new JDialog(null, Dialog.ModalityType.MODELESS);
        JPanel newContentPane = new JPanel();
        newContentPane.setOpaque(true); //content panes must be opaque
        progressDialog.setContentPane(newContentPane);
        bar.setValue(0);
        bar.setStringPainted(true);
        newContentPane.add(bar);
        progressDialog.pack();
        progressDialog.setVisible(true);
        return progressDialog;
    }

    /**
     * DORMANT (old schema). Disaster recovery from a botched V5 rename that left files
     * named {@code ...-null}: walked {@code E:\Képek}, extracted the 32-char media hash
     * embedded at position 39–71 of each broken filename, looked up the original filename
     * by hash on drive 7, and — when the match was unique and looked like a Sony RAW name
     * ({@code D.C#####.ARW}) — moved the file back to its original name.
     *
     * <p>Body commented out (was live but guaranteed to NPE): its lookup,
     * {@code MediaFileInstanceDAOImplHib.getByHash}, is itself commented out and queries the
     * dropped {@code image_id_oldtodel} column. Resurrecting would need a hash lookup against
     * the current {@code media_file_version.filehash}/{@code image} tables.
     */
    private static void recover()  {
/*
        Path path = Paths.get("E:\\Képek");
        MediaFileInstanceDAOImplHib dao = new MediaFileInstanceDAOImplHib();
        try {
            Files.walkFileTree (path, new SimpleFileVisitor<Path>() {
                @Override public FileVisitResult
                visitFile(Path filePath, BasicFileAttributes attrs) {
                    if (!attrs.isDirectory() && attrs.isRegularFile() && filePath.getFileName().toString().endsWith("-null") ) {
                        String hash = filePath.getFileName().toString().substring(39, 71);
                        List<String> mediaFile = null;//dao.getByHash(hash, 7);
                        if (mediaFile.size()==1) {
                            String oldFilename = mediaFile.get(0);
                            if (oldFilename.matches("D.C[0-9]{5}\\.ARW"))
                                RenameService.write(filePath, Paths.get(filePath.getParent() + "\\" + oldFilename), TableViewMediaFileInstance.WriteMethod.MOVE, false);
                        } else {
                            System.out.println("More filenames");
                        }

                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override public FileVisitResult
                visitFileFailed(Path file, IOException exc) {
    //                        StaticTools.errorOut(file.toString(), exc);
                    // Skip folders that can't be traversed
                    return FileVisitResult.CONTINUE;
                }

                @Override public FileVisitResult
                postVisitDirectory (Path dir, IOException exc) {
    //                        if (exc != null)
    //                        StaticTools.errorOut(dir.toString(), exc);
                    // Ignore errors traversing a folder
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            e.printStackTrace();
        }
*/
    }

    /**
     * DORMANT (pre-split entity model; superseded by {@code BaselineScan}/{@code ImportService}).
     * The original full library scan/refresh: walked a root (optionally filtered by extension),
     * registered folders and media files into the DB, computed media + full hashes, read EXIF,
     * attached XMP sidecars for RAWs, added EXIF backups to original JPGs, renamed files to
     * their canonical names, batch-persisted every {@code blockSize} files with a Swing progress
     * dialog and ETA logging, and finally deleted DB rows for files no longer on disk.
     *
     * <p>Not resurrected: ~200 lines against the pre-split {@code MediafileService} API; its
     * responsibilities now live in {@code BaselineScan} (scan/hash/telemetry) and
     * {@code ImportService} (per-file import pipeline). Kept as the reference for what the
     * old pipeline did.
     */
/*    private static void updateFolder(Path path, boolean original, String extension, ZoneId zone) {
        fileSizeCountTotal = 0;
        fileSizeCount = 0;
        fileCountTotal = 0;
        fileCount = 0;
        String filename = "";
        int blockSize = 100;
//        int blockSize = 1000;
        boolean force = true;
        final DriveService driveService = new DriveService();
        final FolderService folderService = new FolderService();
        final MediafileService mediafileService = new MediafileService();
        final ImageService imageService = new ImageService();
        final RenameService renameService = new RenameService();
        Drive drive = driveService.getLocalDrive(path.toString().substring(0, 1));
        try {
            Set<Path> mediafolders = new HashSet<>();
            Files.walkFileTree (path, new SimpleFileVisitor<Path>() {
                @Override public FileVisitResult
                visitFile(Path filePath, BasicFileAttributes attrs) throws IOException {
                    if (!attrs.isDirectory() && attrs.isRegularFile() && supportedFileType(filePath.getFileName().toString()) && (extension == null || filePath.getFileName().toString().toLowerCase().endsWith(extension)) ) {
                        fileSizeCountTotal += attrs.size();
                        fileCountTotal++;
                        mediafolders.add(filePath.getParent());
//                            System.out.println(file.getFileName());
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override public FileVisitResult
                visitFileFailed(Path file, IOException exc) {
                    StaticTools.errorOut(file.toString(), exc);
                    // Skip folders that can't be traversed
                    return FileVisitResult.CONTINUE;
                }

                @Override public FileVisitResult
                postVisitDirectory (Path dir, IOException exc) {
                    if (exc != null)
                        StaticTools.errorOut(dir.toString(), exc);
                    // Ignore errors traversing a folder
                    return FileVisitResult.CONTINUE;
                }
            });
            HashMap<String, Folder> folders = new HashMap<>();
            Set<Folder> folderstosave = new HashSet<>();
            for (Path folder : mediafolders) {
                Folder folderSaved = folderService.getFolder(drive, folder);
                if (folderSaved == null) {
                    folderSaved = new Folder(drive, folder);
                    folderstosave.add(folderSaved);
                }
                folders.put(folderSaved.getJavaPath().toString().toLowerCase(), folderSaved);
            }
            folderService.persistFolder(folderstosave);
            JProgressBar progressBar = new JProgressBar(0, (int)(fileSizeCountTotal/1000000));
            JDialog progressDialog = progressDiag(progressBar);
            Set<MediaFile> filesFailing = new HashSet<>();
            Set<MediaFile> filesToSave = new HashSet<>();
            Set<Image> imagesToSave = new HashSet<>();
            final long startTime = System.nanoTime();
            HashMap<String,Image> images = new HashMap<String, Image>();
            imageService.getImages().forEach(image -> {images.put(image.getHash()+image.getType(), image);});
            HashMap<String, MediaFile> fileSet = new HashMap<>();
            List<MediaFile> byDriveId = mediafileService.getMediaFilesFromPath(path);
            for (MediaFile file : byDriveId) {
                fileSet.put(file.getFilePath().toString().toLowerCase(), file);
            }
            HashMap<String, MediaFile> processed = new HashMap<>();
            Files.walkFileTree (path, new SimpleFileVisitor<Path>() {
                @Override public FileVisitResult
                visitFile(Path filePath, BasicFileAttributes attrs) {
                    if (!attrs.isDirectory() && attrs.isRegularFile() && supportedFileType(filePath.getFileName().toString()) && (extension == null || filePath.getFileName().toString().toLowerCase().endsWith(extension)) && !processed.keySet().contains(filePath.toString().toLowerCase())) {
                        Boolean fileOriginal = original;
                        boolean fileToSave = false;
                        boolean imageToSave = false;
                        MediaFile actFile = fileSet.get(filePath.toString().toLowerCase());
                        final Folder folder = folders.get(filePath.getParent().toString().toLowerCase());
                        assert folder != null;
                        final Timestamp dateMod = new Timestamp(attrs.lastModifiedTime().toMillis());
                        dateMod.setNanos(0);
                        final long fileSize = attrs.size();
                        if (actFile == null) {
                            final String name = filePath.getFileName().toString();
                            if (supportedRAWFileType(name)) {
                                actFile = new RAWMediaFile(drive, folder, filePath, fileSize, dateMod, original);
                                if (!((RAWMediaFile)actFile).isXMPattached()) {
                                    ((RAWMediaFile)actFile).setXMPattached(createXmp(filePath.toFile()) != null);
                                }
                            } else if (supportedJPGFileType(name)) {
                                actFile = new JPGMediaFile(drive, folder, filePath, fileSize, dateMod, original);
                            } else {
                                actFile = new MediaFile(drive, folder, filePath, fileSize, dateMod, original);
                            }
                        } else {
                            fileOriginal = !Boolean.FALSE.equals(fileOriginal) && !Boolean.FALSE.equals(actFile.isOriginal()) && !(fileOriginal == null && actFile.isOriginal() == null);
                            if (fileOriginal) {
                                if (actFile instanceof JPGMediaFile && !((JPGMediaFile)actFile).isExifbackup()) {
                                    if (((JPGMediaFile) actFile).addExifbackup()) fileToSave = true;
                                }
                            }
                        }
                        if (force || actFile.getId() < 0 || actFile.getSize() != fileSize || actFile.getDateMod().compareTo(dateMod) != 0) {
                            System.out.println("Hashing: " + filePath + "/" + filename);
                            actFile.setDateMod(dateMod);
                            actFile.setSize(fileSize);
                            ImageDTO imageDTO = getHash(filePath.toFile());
                            Image image;
                            if (images.containsKey(imageDTO.hash+imageDTO.type)) {
                                image = images.get(imageDTO.hash+imageDTO.type);
                            } else {
                                image = imageService.getImage(imageDTO);
                                if (image == null) {
                                    image = new Image(imageDTO.hash, imageDTO.type);
                                    imageToSave = true;
                                }
                                images.put(image.getHash()+image.getType(), image);
                            }
                            final String fullHash = getFullHash(filePath.toFile());
                            Meta meta = ExifService.readMeta(filePath.toFile(), zone);
                            if (actFile instanceof JPGMediaFile) {
                                ((JPGMediaFile) actFile).setWithQuality(meta.quality);
                            }
                            actFile.setDateStored(meta.date);
                            actFile.setImage(image);
                            actFile.setFilehash(fullHash);
                            fileToSave = true;
                            fileSizeCount += fileSize;
                            fileCount++;
                        } else {
                            fileSizeCountTotal -= fileSize;
                            fileCountTotal--;
                        }
                        if (Boolean.TRUE.equals(fileOriginal)) {
                            try {
                                final boolean updated = mediafileService.updateOriginalImage(actFile);
                                fileToSave = fileToSave || updated;
                                if (updated) imageToSave = true;
                            } catch (Exception e) {
                                filesFailing.add(actFile);
                            }
                        }



                        if (renameService.rename(actFile)) fileToSave = true;

//                        long toSeconds2 = TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-startTime);
//                        System.out.println((toSeconds2-toSeconds) + "s to DAL.");
//                        long secondsBetween = TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-prevTime);
//                        System.out.println(secondsBetween + "s since the last iteration.");

                        if (actFile instanceof RAWMediaFile && !((RAWMediaFile)actFile).isXMPattached()) {
                            createXmp(filePath.toFile());
                        }
                        processed.put(actFile.getFilePath().toString().toLowerCase(), actFile);

                        prevTime = System.nanoTime();
                        if (imageToSave) {
                            imagesToSave.add(actFile.getImage());
                        }
                        if (fileToSave) {
                            filesToSave.add(actFile);
                            fileSet.put(actFile.getFilePath().toString().toLowerCase(), actFile);
                        }

                        if (filesToSave.size() > 0 && (filesToSave.size() % blockSize) == 0) {
                            System.out.println("Writting files to DAL");
                            long insertTime = System.nanoTime();
                            imageService.persistImage(imagesToSave);
                            imagesToSave.clear();
                            mediafileService.persistMediaFiles(filesToSave);
                            filesToSave.clear();
                            mediafileService.flush();
                            System.out.println(blockSize + " files written to DAL in " + TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-insertTime));
                        }
                        if (fileCount > 0 && (fileCount % 10000) == 0) {
                            long toSeconds3 = TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-startTime);
                            System.out.print("Time elasped: " + toSeconds3 + "s Data processed: " + fileSizeCount / 1048576 + "MB from " + fileCount + " files");
                            if (toSeconds3 > 0 && fileSizeCount > 0) {
                                System.out.println(" Avg. speed " + fileSizeCount / 1048576 / toSeconds3 + "MB/s ETA: " + toSeconds3 * (fileSizeCountTotal - fileSizeCount) / fileSizeCount + "s Data left: " + (fileSizeCountTotal - fileSizeCount) / 1048576 + "MB from " + (fileCountTotal - fileCount) + " files");
                            } else {
                                System.out.println();
                            }
                        }
                        progressBar.setValue((int)(fileSizeCount/1000000));
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override public FileVisitResult
                visitFileFailed(Path file, IOException exc) {
//                        StaticTools.errorOut(file.toString(), exc);
                    // Skip folders that can't be traversed
                    return FileVisitResult.CONTINUE;
                }

                @Override public FileVisitResult
                postVisitDirectory (Path dir, IOException exc) {
//                        if (exc != null)
//                        StaticTools.errorOut(dir.toString(), exc);
                    // Ignore errors traversing a folder
                    return FileVisitResult.CONTINUE;
                }
            });
            imageService.persistImage(imagesToSave);
            mediafileService.persistMediaFiles(filesToSave);
            //Clean up removed files
            processed.keySet().forEach(key -> {fileSet.remove(key);});
            mediafileService.deleteMediaFiles(fileSet.values());
            System.out.println("Failed Files:");
            filesFailing.forEach(file -> System.out.println(file.getFilePath()));

            System.out.println("Rédi");
            progressDialog.dispose();
        } catch (IOException e) {
            throw new AssertionError ("walkFileTree will not throw IOException if the FileVisitor does not");
        }
    }
*/
    /**
     * LIVE, DESTRUCTIVE. Recursively walks {@code dir} and, for every supported image file,
     * computes the media hash, appends a {@code "<hash>\t<path>"} line to {@code str}, and
     * <b>renames the file on disk to {@code <mediaHash><originalName>}</b>. Used once to
     * fingerprint a directory tree for out-of-DB duplicate comparison.
     *
     * <p>The rename is not reversible from the log alone if it is not saved — persist the
     * returned buffer (see the {@code hash.txt} writer in {@link #test}) before running.
     *
     * @param dir root directory to walk
     * @param str accumulator the log lines are appended to across recursive calls
     * @return the accumulated "hash + name" log
     */
    private StringBuffer getDirHash(File dir, StringBuffer str) {
        if(dir.isDirectory()) {
            File[] dirs = dir.listFiles(new FilenameFilter() {
                public boolean accept(File dir, String name) {
                    return (new File(dir + "\\" + name).isDirectory());
                }});
            for(int i = 0; i < dirs.length; i++) {
                str = getDirHash(dirs[i], str);
            }
            File[] content = dir.listFiles(new FilenameFilter() {
                public boolean accept(File dir, String name) {
                    return supportedImageFileType(name);
                }});
            for(int i = 0; i < content.length; i++) {
                ImageDTO image = getHash(content[i]);
                str.append(image.mediaHash + "\t" + content[i] + "\n");
                content[i].renameTo(new File(content[i].getParentFile() + "\\" + image.mediaHash + content[i].getName()));
            }
        }
        return str;
    }

    /**
     * LIVE (targets the legacy {@code media_file_old} table). Walks the hardcoded photo root,
     * MD5-hashes every image, reads its EXIF {@code SequenceNumber} via exiftool (−1 = tag
     * missing, 0 = present but empty), and writes {@code e:\sequence.csv} full of
     * {@code UPDATE media_file_old SET shotnumber = ...} statements keyed by image hash —
     * the backfill that distinguishes burst shots sharing one timestamp.
     *
     * <p>Read-only on disk and DB; the generated SQL targets the old schema, so rewrite the
     * UPDATE template before using it against current tables.
     */
    private static void ReadSequence() {
        File dir = new File("T:\\G\\Pictures\\Photos");
//        File dir = new File("t:\\G\\Pictures\\Photos\\V5\\Dupla\\KépekÚj\\2015-07-25 - 2015-07-25 Strasburg\\");
        HashMap<String, Integer> sequences = new HashMap<>();
        int[] iarr = {0};
        long startTime = System.currentTimeMillis();
        try {
            Files.walk(dir.toPath())
                    .filter(Files::isRegularFile)
                    .filter(StaticTools::supportedImageFileType)
                    .forEach(f -> {
                        iarr[0]++;
                        if (iarr[0]%500 == 0) System.out.println(iarr[0] + " iteration in " + (System.currentTimeMillis()-startTime)/60000 + " min");
                        MessageDigest md = null;
                        try {
                            md = MessageDigest.getInstance("MD5");
                            md.update(Files.readAllBytes(f));
                            byte[] digest = md.digest();
                            String myChecksum = new String(digest, StandardCharsets.UTF_8);//DatatypeConverter.printHexBinary(digest).toUpperCase();
                            Integer sequence = sequences.get(myChecksum);
                            if (sequence != null && sequence > 0) return;
                            ArrayList<String> result = ExifService.getExif(new String[]{"-SequenceNumber"}, f.toFile());
                            Integer shotNumber = -1;
                            if (result.size() == 1) {
                                String s = result.get(0);
                                String[] split = s.split(":");
                                if (split.length == 2 && split[1].length()>0) {
                                    try {
                                        shotNumber = Integer.parseInt(split[1].trim());
                                    } catch (NumberFormatException ex) {
                                        shotNumber = 0;
                                    }
                                }
                            }
                            sequences.put(myChecksum, shotNumber);
                        } catch (NoSuchAlgorithmException e) {
                        } catch (IOException e) {
                        }
                    });
        } catch (IOException e) {
            e.printStackTrace();
        }
/*
            ArrayList<String> resutl = ExifService.getExif(new String[]{"-SequenceNumber"}, new File("t:\\G\\Pictures\\Photos\\V5\\Dupla\\KépekÚj\\2015-07-25 - 2015-07-25 Strasburg\\V5_K2015-07-2_5@12-3_2-49(+0200)(Sat)-9177e64514ec8ffd9deb8ff3d3fa0c5b-9e38b415d46f913693442b15012ab931-DSC09457.JPG"));
        ArrayList<String> resul = ExifService.getExif(new String[]{"-SequenceNumber"}, new File("t:\\G\\Pictures\\Photos\\V5\\Dupla\\KépekÚj\\2015-07-25 - 2015-07-25 Strasburg\\V5_K2015-07-2_5@12-3_0-37(+0200)(Sat)-ce949a393e41e85dcafcf6c51478ff5d-638c5cd53e0da1b408acf5f159f0494c-DSC09450.JPG"));
        ArrayList<String> result = ExifService.getExif(new String[]{"-SequenceNumber"}, new File("t:\\G\\Pictures\\Photos\\V4\\Gabus\\2004-05-15 - 2004-05-16 Borgáta\\K2004-05-1_5@18-1_8-50(+0200)(Sat)-dd20d8bc73e304eda5055a4b516ad408-dd20d8bc73e304eda5055a4b516ad408-117_1774.JPG"));
*/
        final File outFile = new File("e:\\sequence.csv");
        try (PrintWriter pw = new PrintWriter(outFile)) {
            StringBuilder sb = new StringBuilder();
            for (String hash : sequences.keySet()) {
                sb.append("UPDATE media_file_old SET shotnumber = ").append(sequences.get(hash)).append(" WHERE image_id = '").append(hash).append("';\n");
            }
            pw.write(sb.toString());
        } catch (FileNotFoundException e) {
            e.printStackTrace();
        }

    }

}
