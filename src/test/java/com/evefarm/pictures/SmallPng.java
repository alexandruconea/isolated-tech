package com.evefarm.pictures;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.awt.image.IndexColorModel;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

final class SmallPng {

    private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'};
    private static final int HEADER_SIZE = 13;
    private static final byte BITS_OF_A_POINT = 8;
    private static final byte WITH_A_PALETTE = 3;

    static void write(BufferedImage picture, Path file) throws IOException {
        BufferedImage reduced = Palette.reduced(picture);
        int width = reduced.getWidth();
        int height = reduced.getHeight();
        byte[] points = ((DataBufferByte) reduced.getRaster().getDataBuffer()).getData();
        ByteBuffer rows = ByteBuffer.allocate(height * (width + 1));
        for (int y = 0; y < height; y++) {
            rows.put((byte) 0).put(points, y * width, width);
        }
        IndexColorModel colors = (IndexColorModel) reduced.getColorModel();
        ByteBuffer palette = ByteBuffer.allocate(colors.getMapSize() * 3);
        for (int i = 0; i < colors.getMapSize(); i++) {
            palette.put((byte) colors.getRed(i)).put((byte) colors.getGreen(i)).put((byte) colors.getBlue(i));
        }
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(file)))) {
            out.write(SIGNATURE);
            writePart(out, "IHDR", ByteBuffer.allocate(HEADER_SIZE).putInt(width).putInt(height).put(BITS_OF_A_POINT)
                    .put(WITH_A_PALETTE).array());
            writePart(out, "PLTE", palette.array());
            writePart(out, "IDAT", packed(rows.array()));
            writePart(out, "IEND", new byte[0]);
        }
    }

    private static byte[] packed(byte[] rows) throws IOException {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (DeflaterOutputStream out = new DeflaterOutputStream(packed, new Deflater(Deflater.BEST_COMPRESSION))) {
            out.write(rows);
        }
        return packed.toByteArray();
    }

    private static void writePart(DataOutputStream out, String name, byte[] content) throws IOException {
        byte[] letters = name.getBytes(StandardCharsets.US_ASCII);
        CRC32 sum = new CRC32();
        sum.update(letters);
        sum.update(content);
        out.writeInt(content.length);
        out.write(letters);
        out.write(content);
        out.writeInt((int) sum.getValue());
    }

    private SmallPng() {
    }
}
