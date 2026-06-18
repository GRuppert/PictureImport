/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package org.nyusziful.pictureorganizer.Service.Hash;

import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import org.nyusziful.pictureorganizer.DTO.ImageDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.nyusziful.pictureorganizer.Service.Hash.BasicFileReader.readEndianValue;


/**
 *
 * @author gabor
 */
public class TIFFHash implements Hasher {
    private static final Logger LOG = LoggerFactory.getLogger(TIFFHash.class);
    /** Hard cap on IFDs parsed per file — far above any real TIFF (which has a
     *  handful); a backstop for malformed files alongside the cyclic-pointer guard. */
    private static final int MAX_IFDS = 4096;
    
    private static byte[] getPointers(ArrayList<IfdTag> imageLocationFields, TIFFMediaFileStruct tiffMediaFileStruct) throws IOException {
/*      RawImageDigest
        Tag 50972 (C71C.H)
        Type BYTE
        Count 16
        Value See below
        Default Optional
        Usage IFD 0
        Description
        This tagId is an MD5 digest of the raw image data. All pixels in the image are processed in rowscan
        order. Each pixel is zero padded to 16 or 32 bits deep (16-bit for data less than or equal to
        16 bits deep, 32-bit otherwise). The data for each pixel is processed in little-endian byte order         */
        long imageLength;
        long imageWidth;
        long pieceOffsets = 0;
        long pieceOffsetsCount = 0;
        int pieceOffsetsLength = 0;
        long pieceLength;
        long pieceWidth = 1;
        long pieceByteCounts = 0;
        long pieceByteCountsCount = 0;
        int pieceByteLength = 0;
        Iterator<IfdTag> iterator = imageLocationFields.iterator();
        while (iterator.hasNext()) {
            IfdTag field = iterator.next();
            switch (field.tagId) {
                case 256:
                    imageWidth = field.offset;
                    break;
                case 257:
                    imageLength = field.offset;
                    break;
                case 273:
                case 324:
                    pieceOffsets = field.offset;
                    pieceOffsetsCount = field.count;
                    pieceOffsetsLength = field.getTypeLength();
                    break;
                case 322:
                    pieceWidth = field.offset;
                    break;
                case 278:
                case 323:
                    pieceLength = field.offset;
                    break;
                case 279:
                case 325:
                    pieceByteCounts = field.offset;
                    pieceByteCountsCount = field.count;
                    pieceByteLength = field.getTypeLength();
                    break;
            }
        }
        if (pieceByteCountsCount != pieceOffsetsCount) return null;
        RandomAccessStream fileRand = tiffMediaFileStruct.getRandomAccessStream();
        MessageDigest md5Digest = null;
        try {
            md5Digest = MessageDigest.getInstance("MD5");
        } catch (NoSuchAlgorithmException ex) {
            return null;
        }
        if (pieceOffsetsCount == 1) {
            System.out.println(" bytes readed: " + pieceByteCounts + " File size " + tiffMediaFileStruct.length() + " % " + (100*pieceByteCounts/tiffMediaFileStruct.length()));
            tiffMediaFileStruct.jumpTo(pieceOffsets);

            long readed = 0;
            int bufferSize = Integer.MAX_VALUE;
            while (readed + bufferSize < pieceByteCounts) {
                byte chunk[] = new byte[bufferSize];
                int read = fileRand.read(chunk);
                if (read == -1) return null;
                readed += read;
                md5Digest.update(chunk);
            }
            int residue = (int)(pieceByteCounts - readed);
            byte chunk[] = new byte[residue];
            int read = fileRand.read(chunk);
            if (read == -1) return null;
            md5Digest.update(chunk);
        } else {
            long totalread = 0;
            for (int j = 0; j < pieceOffsetsCount; j++) {
                tiffMediaFileStruct.jumpTo(pieceByteCounts + j * pieceByteLength);
                long actualPieceBytes = 0;
                for(int i=0; i<pieceByteLength; i++) {
                        long c = fileRand.read();
                        if (tiffMediaFileStruct.getEndian()) {
                            c = (long) (c * Math.pow(256, i));
                        } else {
                            c = (long) (c * Math.pow(256, pieceByteLength-i));
                        }
                        actualPieceBytes += c;
                }
    //            System.out.println("Count [" + j + "] =" + actualPieceBytes);
                tiffMediaFileStruct.jumpTo(pieceOffsets + j * pieceOffsetsLength);
                long actualPieceOffset = 0;
                for(int i=0; i<pieceOffsetsLength; i++) {
                        long c = fileRand.read();
                        if (tiffMediaFileStruct.getEndian()) {
                            c = (long) (c * Math.pow(256, i));
                        } else {
                            c = (long) (c * Math.pow(256, pieceOffsetsLength-i));
                        }
                        actualPieceOffset += c;
                }
                totalread += actualPieceBytes;
    //            System.out.println("Offset [" + j + "] =" + actualPieceOffset);
                tiffMediaFileStruct.jumpTo(actualPieceOffset);
                long readed = 0;
                int bufferSize = 4096;
                while (readed + bufferSize < actualPieceBytes) {
                    byte chunk[] = new byte[bufferSize];
                    int read = fileRand.read(chunk);
                    if (read == -1) return null;
                    readed += read;
                    md5Digest.update(chunk);
                }
                int residue = (int)(actualPieceBytes - readed);
                byte chunk[] = new byte[residue];
                int read = fileRand.read(chunk);
                if (read == -1) return null;
                md5Digest.update(chunk);
            }
            System.out.println(" bytes readed: " + totalread + " File size " + tiffMediaFileStruct.length() + " % " + (100*totalread/tiffMediaFileStruct.length()));
        }
        return md5Digest.digest();
    }
    
    //0x8769 34665 Exif offset
    //700	, "	XMP

    private static boolean readSubDirectories(List<IfdTag> tags, TIFFMediaFileStruct tiffMediaFileStruct, ImageFileDirectory parent, Set<Long> visited) throws IOException {
        RandomAccessStream bufferedInputStream = tiffMediaFileStruct.getRandomAccessStream();
        for (IfdTag ifdTag : tags) {
            long subIFDsPointer = ifdTag.offset;
            long subIFDs = ifdTag.count;
            int subIFDsPointerLength = ifdTag.getTypeLength();
            if (subIFDsPointerLength == 0) {tiffMediaFileStruct.addWarningMessage("Unknown pointer type " + ifdTag.type + " in tag " + ifdTag.tagIdName + " at " + ifdTag.address + " count " + subIFDs); continue;}
            if (subIFDs == 1) {
                if(!readIFDirectory(subIFDsPointer, IfdNames.getTag(ifdTag.tagId), tiffMediaFileStruct, parent, visited)) return false;
            } else if (subIFDs > 1) {
                for (int j = 0; j < subIFDs; j++) {
                    if (!tiffMediaFileStruct.jumpTo(subIFDsPointer + j * subIFDsPointerLength)) return false;
    /*                bufferedInputStream.reset();
    //                    bufferedInputStream = new BufferedInputStream(new FileInputStream(cursor.getFile().toString()));
                    if (!skipBytes(bufferedInputStream, subIFDsPointer)) {return false;}
                    if (!skipBytes(bufferedInputStream, j * subIFDsPointerLength)) {return false;}*/
                    long nextSubIFD = BasicFileReader.readEndianValue(bufferedInputStream, subIFDsPointerLength, tiffMediaFileStruct.getEndian());
                    if (nextSubIFD == 0) continue;
                    if(!readIFDirectory(nextSubIFD, IfdNames.getTag(ifdTag.tagId), tiffMediaFileStruct, parent, visited)) return false;
                }
            }
        }
        return true;
    }

    /**
     * Recursively reads the directory structure from the given start @param thisIFD.
     * @param thisIFD
     * @param id
     * @param tiffMediaFileStruct
     * @param parent
     * @return false if the read is interrupted, true if the last pointer is 0
     * @throws IOException
     */
    private static boolean readIFDirectory(long thisIFD, String id, TIFFMediaFileStruct tiffMediaFileStruct, ImageFileDirectory parent, Set<Long> visited) throws IOException {
        RandomAccessStream bufferedInputStream = tiffMediaFileStruct.getRandomAccessStream();
        // Cycle / runaway guard: a malformed TIFF (commonly a Sony MakerNote or
        // SubIFD whose pointer loops back) can make the IFD graph self-referential
        // or absurdly long, recursing until the stack overflows and the whole scan
        // dies. A well-formed file never revisits an offset or exceeds a handful of
        // IFDs, so this changes nothing for valid files — it only aborts the parse
        // of a broken one (treated as a broken sub-IFD below).
        if (!visited.add(thisIFD)) {
            tiffMediaFileStruct.addWarningMessage("Cyclic IFD pointer to " + thisIFD + " in " + id + " — aborting to avoid infinite recursion");
            return false;
        }
        if (visited.size() > MAX_IFDS) {
            tiffMediaFileStruct.addWarningMessage("IFD count exceeded " + MAX_IFDS + " in " + id + " — aborting (malformed TIFF)");
            return false;
        }
        if (!tiffMediaFileStruct.jumpTo(thisIFD)) return false;
        ImageFileDirectory imageFileDirectory = new ImageFileDirectory(thisIFD, id);
        parent.addTIFFDirectory(imageFileDirectory);
        int tagEntryCount = (int) BasicFileReader.readEndianValue(bufferedInputStream, 2, tiffMediaFileStruct.getEndian());
        ArrayList<IfdTag> recognizedSubDirs = new ArrayList<>();
        long subIFDs = 0;
        long subIFDsPointer = 0;
        int subIFDsPointerLength = 0;
        boolean mainImage = false;
        ArrayList<IfdTag> imageLocationFields = new ArrayList<>();
        for (int i = 0; i < tagEntryCount; i++) {
            IfdTag ifdTag = new IfdTag(tiffMediaFileStruct.getPosition());
            ifdTag.tagId = (int) BasicFileReader.readEndianValue(bufferedInputStream, 2, tiffMediaFileStruct.getEndian());
            ifdTag.tagIdName = ifdTag.getTagId();
            ifdTag.type = (int) BasicFileReader.readEndianValue(bufferedInputStream, 2, tiffMediaFileStruct.getEndian());
            ifdTag.count = BasicFileReader.readEndianValue(bufferedInputStream, 4, tiffMediaFileStruct.getEndian());
            ifdTag.offset = BasicFileReader.readEndianValue(bufferedInputStream, 4, tiffMediaFileStruct.getEndian());
/*
*Handling of known Tags
 */
            if (ifdTag.tagId == 330 ) recognizedSubDirs.add(ifdTag); //SubIFD
            if (tiffMediaFileStruct.getMode() == TIFFMediaFileStruct.MAPPING) {
                if (ifdTag.tagId == 34665 ) recognizedSubDirs.add(ifdTag); //Exif IFD
    //            if (ifdTag.tagId == 33723 ) recognizedSubDirs.add(ifdTag); //IPTC
    //            if (ifdTag.tagId == 34152 ) recognizedSubDirs.add(ifdTag); //IPTC
    //            if (ifdTag.tagId == 34377 ) recognizedSubDirs.add(ifdTag); //Photoshop
    //            if (ifdTag.tagId == 34675 ) recognizedSubDirs.add(ifdTag); //ICC
                if (ifdTag.tagId == 34853 ) recognizedSubDirs.add(ifdTag); //GPS
                //TODO kills it
                if (ifdTag.tagId == 37500 ) recognizedSubDirs.add(ifdTag); //MakerNote
                if (ifdTag.tagId == 37724 ) recognizedSubDirs.add(ifdTag); //Photoshop DocumentData Tags
                if (ifdTag.tagId == 40965 ) recognizedSubDirs.add(ifdTag); //InteropOffset
                if (ifdTag.tagId == 50740 ) recognizedSubDirs.add(ifdTag); //MakerNote
                if (ifdTag.tagId == 50828 ) recognizedSubDirs.add(ifdTag); //DNG OriginalRaw Tags
    //            if (ifdTag.tagId == 50831 ) recognizedSubDirs.add(ifdTag); //ICC*/
    //            if (ifdTag.tagId == 50833 ) recognizedSubDirs.add(ifdTag); //ICC
                if (ifdTag.tagId == 50933 ) recognizedSubDirs.add(ifdTag); //ProfileIFD
    //            if (ifdTag.tagId == 65024 ) recognizedSubDirs.add(ifdTag); //Kodak
            }

            if (ifdTag.tagId == 50972) System.out.println("!!!!!!!!!!" + ifdTag.count + " " + ifdTag.offset);
            if (ifdTag.tagId == 254 && ifdTag.offset == 0) {mainImage = true;}
            if (ifdTag.tagId == 330) {
                subIFDsPointer = ifdTag.offset;
                subIFDs = ifdTag.count;
                subIFDsPointerLength = ifdTag.getTypeLength();
            }
            if (ifdTag.tagId == 257 || ifdTag.tagId == 256) imageLocationFields.add(ifdTag); //Image
            if (ifdTag.tagId == 273 || ifdTag.tagId == 278 || ifdTag.tagId == 279) imageLocationFields.add(ifdTag); //Stripe
            if (ifdTag.tagId == 322 || ifdTag.tagId == 323 || ifdTag.tagId == 324 || ifdTag.tagId == 325) imageLocationFields.add(ifdTag); //Tile
            imageFileDirectory.addTag(ifdTag);
        }
        long nextIFD = BasicFileReader.readEndianValue(bufferedInputStream, 4, tiffMediaFileStruct.getEndian());
        if (tiffMediaFileStruct.getMode() == TIFFMediaFileStruct.HASHING) {
            if (mainImage) {
                long offset = tiffMediaFileStruct.getPosition();
                tiffMediaFileStruct.setDigestBytes(getPointers(imageLocationFields, tiffMediaFileStruct));
                tiffMediaFileStruct.jumpTo(offset);
            }
        }
        final boolean brokenSubdir = readSubDirectories(recognizedSubDirs, tiffMediaFileStruct, imageFileDirectory, visited);
/*        if (subIFDs == 1) {
            if(!readIFDirectory(subIFDsPointer, tiffMediaFileStruct, imageFileDirectory)) return false;
        } else if (subIFDs > 1) {
            for (int j = 0; j < subIFDs; j++) {
                if (!tiffMediaFileStruct.jumpTo(subIFDsPointer + j * subIFDsPointerLength)) return false;
/*                bufferedInputStream.reset();
//                    bufferedInputStream = new BufferedInputStream(new FileInputStream(cursor.getFile().toString()));
                if (!skipBytes(bufferedInputStream, subIFDsPointer)) {return false;}
                if (!skipBytes(bufferedInputStream, j * subIFDsPointerLength)) {return false;}* /
                long nextSubIFD = readEndianValue(bufferedInputStream, subIFDsPointerLength, tiffMediaFileStruct.getEndian());
                if(!readIFDirectory(nextSubIFD, tiffMediaFileStruct, imageFileDirectory)) return false;
            }
        }*/
        if (!brokenSubdir) {
            tiffMediaFileStruct.addWarningMessage("Broken sub IFD at " + thisIFD + " in " + id);
            return false;
        }
        if (nextIFD == 0) {
            return true;
        }
        if (nextIFD < 0) return false;
        return readIFDirectory(nextIFD, "IFD", tiffMediaFileStruct, parent, visited);
    }

    public static TIFFMediaFileStruct scan(File file, Long startPosition, int mode) {
        try (TIFFMediaFileStruct tiffMediaFileStruct = new TIFFMediaFileStruct(file, startPosition, mode)) {
            try {
                scan(tiffMediaFileStruct, startPosition);
            } catch (FileNotFoundException e) {
                tiffMediaFileStruct.setTerminationMessage("File couldn't be opened.");
            } catch (IOException e) {
                tiffMediaFileStruct.setTerminationMessage("IO error: "+ e.getMessage());
            }
            return tiffMediaFileStruct;
        } catch (IOException e) {
            return null;
        }
    }

    public static TIFFMediaFileStruct scan(byte[] fileContent, Long startPosition, int mode) {
        try (TIFFMediaFileStruct tiffMediaFileStruct = new TIFFMediaFileStruct(fileContent, startPosition, mode)) {
            try {
                scan(tiffMediaFileStruct, startPosition);
            } catch (FileNotFoundException e) {
                tiffMediaFileStruct.setTerminationMessage("File couldn't be opened.");
            } catch (IOException e) {
                tiffMediaFileStruct.setTerminationMessage("IO error: "+ e.getMessage());
            }
            return tiffMediaFileStruct;
        } catch (IOException e) {
            return null;
        }
    }

    public static void scan(TIFFMediaFileStruct tiffMediaFileStruct, Long startPosition) throws IOException {
        RandomAccessStream bufferedInputStream = tiffMediaFileStruct.getRandomAccessStream();
        if (!tiffMediaFileStruct.jumpTo(0)) {
            tiffMediaFileStruct.setTerminationMessage("Starting point " + startPosition + " could not be reached");
            return;
        }
//                bufferedInputStream.mark(0);
        int readByte;
        Boolean endian = null;
        readByte = bufferedInputStream.read();
        if (readByte == 73) {
            if (bufferedInputStream.read() == 73) endian = true;
        } else if (readByte == 77) {
            if (bufferedInputStream.read() == 77) endian = false;
        }
        if (endian == null) {tiffMediaFileStruct.setTerminationMessage("Endian definition error."); return;}
        tiffMediaFileStruct.setEndian(endian);
        long tiffCheck = BasicFileReader.readEndianValue(bufferedInputStream, 2, endian);
        if (tiffCheck != 42) {tiffMediaFileStruct.setTerminationMessage("Not 42."); return;}
        long nextIFD = BasicFileReader.readEndianValue(bufferedInputStream, 4, endian);
        if (nextIFD == -1) {tiffMediaFileStruct.setTerminationMessage("File end reached before first directory."); return;}
        if (nextIFD == 0) {tiffMediaFileStruct.setTerminationMessage("File first pointer is zero."); return;}
        ImageFileDirectory root = new ImageFileDirectory(startPosition, "root");
        tiffMediaFileStruct.addSegment(root);
        if (readIFDirectory(nextIFD, "IFD0", tiffMediaFileStruct, root, new HashSet<>())) tiffMediaFileStruct.setTerminationMessage("Successful."); else tiffMediaFileStruct.setTerminationMessage("Unsuccessful.");
        return;
    }

    public static void main(String[] args) {
        final TIFFMediaFileStruct scan = scan(new File("E:\\work\\JAVA\\pictureOrganizer\\pictureOrganizer\\src\\test\\resources\\V5_K2015-07-2_5@12-3_2-29(+0200)(Sat)-cd293a213a3291ad280629d38e7d3a3c-47e0be579ef91106cdd6c818b2976ce2-DSC09461.ARW"), 0L, TIFFMediaFileStruct.MAPPING);
        scan.drawMap();
    }

    //returns the pointer to the main image data bufferedInputStream tiff based files
    /**
     * Reads the pixel-only MD5 digest from a TIFF/RAW byte buffer and stores it
     * on {@code imageDTO.mediaHash}.
     *
     * <p><strong>I/O cost:</strong> the caller must have loaded the full file
     * into {@code fileContent}. This method walks every IFD and, for RAW files,
     * hashes the pixel matrix — O(filesize) CPU over ~30–100 MB of heap-resident
     * bytes. Prefer the cached {@link MediaFileHash#getHash(File)} over
     * forcing recomputation.
     */
    public static void readDigest(byte[] fileContent, ImageDTO imageDTO) {        MessageDigest md5Digest = null;
        try {
            md5Digest = MessageDigest.getInstance("MD5");
        } catch (NoSuchAlgorithmException ex) {
            return;
        }
        try {
            byte[] digestDef = md5Digest.digest();
            try (TIFFMediaFileStruct tiffMediaFileStruct = new TIFFMediaFileStruct(fileContent, 0L, TIFFMediaFileStruct.HASHING)) {
                try {
                    scan(tiffMediaFileStruct, 0L);
                    byte[] digest = tiffMediaFileStruct.getDigestBytes();
                    if (digest != null && !Arrays.equals(digest, digestDef)) {
                        imageDTO.mediaHash = MediaFileHash.processHash(digest);
                    }
                } catch (FileNotFoundException e) {
                    tiffMediaFileStruct.setTerminationMessage("File couldn't be opened.");
                } catch (IOException e) {
                    tiffMediaFileStruct.setTerminationMessage("IO error: "+ e.getMessage());
                }
            } catch (IOException e) {
            }
        }  catch(Exception e) {
        }

    }
}
