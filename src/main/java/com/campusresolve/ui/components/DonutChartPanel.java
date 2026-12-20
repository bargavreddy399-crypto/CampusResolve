package com.campusresolve.ui.components;

import com.campusresolve.model.CategoryCount;
import com.campusresolve.ui.Theme;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.Collections;
import java.util.List;

/**
 * Lightweight Java2D donut chart for status and priority breakdowns.
 */
public class DonutChartPanel extends JPanel {

    private List<CategoryCount> slices = Collections.emptyList();
    private List<Color> colors = Collections.emptyList();
    private String centerLabel = "Total";

    public DonutChartPanel() {
        setBackground(Theme.CARD_BG);
        setOpaque(true);
        setPreferredSize(new Dimension(280, 210));
    }

    public void setData(List<CategoryCount> slices, List<Color> colors, String centerLabel) {
        this.slices = slices == null ? Collections.emptyList() : slices;
        this.colors = colors == null ? Collections.emptyList() : colors;
        this.centerLabel = centerLabel == null ? "Total" : centerLabel;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int w = getWidth();
        int h = getHeight();
        int total = slices.stream().mapToInt(CategoryCount::count).sum();

        int diameter = Math.min(Math.min(h - 24, w / 2), 160);
        if (diameter < 60) {
            diameter = 60;
        }
        int x = 14;
        int y = (h - diameter) / 2;

        if (total == 0) {
            g2.setColor(Theme.BORDER_SUBTLE);
            g2.fillOval(x, y, diameter, diameter);
        } else {
            double startAngle = 90.0;
            for (int i = 0; i < slices.size(); i++) {
                int count = slices.get(i).count();
                if (count <= 0) continue;
                double extent = -(count * 360.0) / total;
                Color c = i < colors.size() ? colors.get(i) : Theme.CHART_COLORS[i % Theme.CHART_COLORS.length];
                g2.setColor(c);
                g2.fillArc(x, y, diameter, diameter, (int) Math.round(startAngle), (int) Math.round(extent) - 1);
                startAngle += extent;
            }
        }

        // Inner white cutout
        int inner = (int) (diameter * 0.60);
        int ix = x + (diameter - inner) / 2;
        int iy = y + (diameter - inner) / 2;
        g2.setColor(Theme.CARD_BG);
        g2.fillOval(ix, iy, inner, inner);

        // Center total text
        g2.setColor(Theme.TEXT_PRIMARY);
        Font numFont = Theme.FONT_TITLE.deriveFont(Font.BOLD, 20f);
        g2.setFont(numFont);
        String numStr = String.valueOf(total);
        FontMetrics nfm = g2.getFontMetrics();
        g2.drawString(numStr, x + (diameter - nfm.stringWidth(numStr)) / 2, y + diameter / 2 + 2);

        g2.setColor(Theme.TEXT_MUTED);
        g2.setFont(Theme.FONT_SMALL);
        FontMetrics lfm = g2.getFontMetrics();
        g2.drawString(centerLabel, x + (diameter - lfm.stringWidth(centerLabel)) / 2, y + diameter / 2 + 18);

        // Legend on the right
        int lx = x + diameter + 22;
        int ly = y + Math.max(8, (diameter - slices.size() * 26) / 2);
        for (int i = 0; i < slices.size(); i++) {
            CategoryCount s = slices.get(i);
            Color c = i < colors.size() ? colors.get(i) : Theme.CHART_COLORS[i % Theme.CHART_COLORS.length];
            g2.setColor(c);
            g2.fillRoundRect(lx, ly + i * 26, 12, 12, 4, 4);

            g2.setColor(Theme.TEXT_PRIMARY);
            g2.setFont(Theme.FONT_SMALL.deriveFont(Font.BOLD));
            double pct = total == 0 ? 0.0 : (s.count() * 100.0) / total;
            String text = String.format("%s: %d (%.0f%%)", s.label(), s.count(), pct);
            g2.drawString(text, lx + 18, ly + i * 26 + 11);
        }

        g2.dispose();
    }
}
