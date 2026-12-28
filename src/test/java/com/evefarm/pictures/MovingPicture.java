package com.evefarm.pictures;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;

final class MovingPicture {

    record Frame(BufferedImage picture, String title, String text, int hundredths) {
    }

    private static final int BAND = 92;
    private static final int BASELINE = 55;
    private static final int MARGIN = 26;
    private static final int GAP = 22;
    private static final int LINE = 4;
    private static final Color PAPER = new Color(0x08090a);
    private static final Color TEXT = new Color(0x9a9da1);
    private static final Color STILL_TO_COME = new Color(0x2a2c2f);

    static void write(List<Frame> frames, Path file) throws IOException {
        Font bold = Letters.font("Bold", 34);
        Font plain = Letters.font("Regular", 27);
        List<BufferedImage> pictures = IntStream.range(0, frames.size()).parallel()
                .mapToObj(i -> Palette.reduced(drawn(frames.get(i), i, frames.size(), bold, plain))).toList();
        Files.deleteIfExists(file);
        ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(file.toFile())) {
            writer.setOutput(out);
            writer.prepareWriteSequence(null);
            for (int i = 0; i < pictures.size(); i++) {
                writer.writeToSequence(new IIOImage(pictures.get(i), null,
                        timed(writer, pictures.get(i), frames.get(i).hundredths(), i == 0)), null);
            }
            writer.endWriteSequence();
        } finally {
            writer.dispose();
        }
    }

    private static BufferedImage drawn(Frame frame, int place, int all, Font bold, Font plain) {
        int width = frame.picture().getWidth();
        BufferedImage drawn = new BufferedImage(width, frame.picture().getHeight() + BAND, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = drawn.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setColor(PAPER);
        g.fillRect(0, 0, width, BAND);
        g.setFont(bold);
        g.setColor(Color.WHITE);
        g.drawString(frame.title(), MARGIN, BASELINE);
        int x = MARGIN + g.getFontMetrics().stringWidth(frame.title()) + GAP;
        g.setFont(plain);
        g.setColor(TEXT);
        g.drawString(frame.text(), x, BASELINE);
        if (x + g.getFontMetrics().stringWidth(frame.text()) > width - MARGIN) {
            Workshop.problem("The text of " + frame.title() + " doesn't fit above its picture");
        }
        for (int i = 0; i < all; i++) {
            int from = i * (width + LINE) / all;
            g.setColor(i == place ? Color.WHITE : STILL_TO_COME);
            g.fillRect(from, BAND - LINE, (i + 1) * (width + LINE) / all - LINE - from, LINE);
        }
        g.drawImage(frame.picture(), 0, BAND, null);
        g.dispose();
        return drawn;
    }

    private static IIOMetadata timed(ImageWriter writer, BufferedImage picture, int hundredths, boolean first)
            throws IOException {
        IIOMetadata metadata = writer.getDefaultImageMetadata(new ImageTypeSpecifier(picture), null);
        String format = metadata.getNativeMetadataFormatName();
        IIOMetadataNode root = (IIOMetadataNode) metadata.getAsTree(format);
        IIOMetadataNode control = part(root, "GraphicControlExtension");
        control.setAttribute("disposalMethod", "none");
        control.setAttribute("userInputFlag", "FALSE");
        control.setAttribute("transparentColorFlag", "FALSE");
        control.setAttribute("transparentColorIndex", "0");
        control.setAttribute("delayTime", String.valueOf(hundredths));
        if (first) {
            IIOMetadataNode forever = new IIOMetadataNode("ApplicationExtension");
            forever.setAttribute("applicationID", "NETSCAPE");
            forever.setAttribute("authenticationCode", "2.0");
            forever.setUserObject(new byte[] {1, 0, 0});
            part(root, "ApplicationExtensions").appendChild(forever);
        }
        metadata.setFromTree(format, root);
        return metadata;
    }

    private static IIOMetadataNode part(IIOMetadataNode root, String name) {
        for (int i = 0; i < root.getLength(); i++) {
            if (root.item(i).getNodeName().equals(name)) {
                return (IIOMetadataNode) root.item(i);
            }
        }
        IIOMetadataNode part = new IIOMetadataNode(name);
        root.appendChild(part);
        return part;
    }

    private MovingPicture() {
    }
}
