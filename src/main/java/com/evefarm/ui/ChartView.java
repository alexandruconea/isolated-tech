package com.evefarm.ui;

import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.Sizes;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.ChartRenderingInfo;
import org.jfree.chart.JFreeChart;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

final class ChartView extends ChartPanel {

    private BufferedImage picture;
    private BufferedImage ground;
    private Point groundAt;

    ChartView(JFreeChart chart, Dimension size) {
        super(chart, size.width, size.height, 0, 0, Integer.MAX_VALUE, Integer.MAX_VALUE, true, false, false,
                false, false, false, true);
        setMouseZoomable(false);
        Sizes.prefer(this, size.width, size.height);
        Scale.onChange(this, "picture", grown -> picture = null);
    }

    // the chart is drawn as it is at 100% and enlarged as a whole
    @Override
    public void paintComponent(Graphics g) {
        setMaximumDrawWidth(Scale.at100(getWidth()));
        setMaximumDrawHeight(Scale.at100(getHeight()));
        super.paintComponent(g);
    }

    @Override
    protected BufferedImage paintChartToBuffer(Graphics2D g2, Dimension bufferSize, Dimension chartSize,
                                               Point2D anchor, ChartRenderingInfo info) {
        if (picture == null || picture.getWidth() != bufferSize.width || picture.getHeight() != bufferSize.height) {
            picture = new BufferedImage(bufferSize.width, bufferSize.height, BufferedImage.TYPE_INT_RGB);
            ground = null;
            setRefreshBuffer(true);
        }
        double scaleX = bufferSize.getWidth() / chartSize.getWidth();
        double scaleY = bufferSize.getHeight() / chartSize.getHeight();
        if (WindowGround.isShown()) {
            paintGround(bufferSize.getWidth() / getWidth(), bufferSize.getHeight() / getHeight());
        }
        if (getRefreshBuffer()) {
            setRefreshBuffer(false);
            Graphics2D g = picture.createGraphics();
            g.setRenderingHint(PictureBands.PICTURE, picture);
            PictureBands.paint(g, band -> {
                if (ground == null) {
                    band.setColor(getBackground());
                    band.fillRect(0, 0, bufferSize.width, bufferSize.height);
                } else {
                    band.drawImage(ground, 0, 0, null);
                }
            });
            g.scale(scaleX, scaleY);
            getChart().draw(g, new Rectangle(chartSize), anchor, info);
            g.dispose();
        }
        return picture;
    }

    private void paintGround(double scaleX, double scaleY) {
        Point place = WindowGround.placeOf(this);
        if (ground != null && place.equals(groundAt)) {
            return;
        }
        groundAt = place;
        ground = new BufferedImage(picture.getWidth(), picture.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = ground.createGraphics();
        g.scale(scaleX, scaleY);
        WindowGround.paintWithCard(g, this);
        g.dispose();
        setRefreshBuffer(true);
    }

    void cover(Graphics2D graphics, Rectangle2D area) {
        Graphics2D g = (Graphics2D) graphics.create();
        if (ground == null) {
            g.setPaint(getBackground());
            g.fill(area);
        } else {
            g.clip(area);
            g.drawImage(ground, 0, 0, getWidth(), getHeight(), null);
        }
        g.dispose();
    }
}
