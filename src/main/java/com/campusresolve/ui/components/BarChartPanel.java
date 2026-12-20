package com.campusresolve.ui.components;

import com.campusresolve.model.CategoryCount;
import com.campusresolve.ui.Theme;

import javax.swing.JPanel;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.Collections;
import java.util.List;

/**
 * Lightweight Java2D horizontal bar chart driven strictly by live database values.
 */
public class BarChartPanel extends JPanel {

    private List<CategoryCount> items = Collections.emptyList();
    private String emptyMessage = "No data available yet.";

    public BarChartPanel() {
        setBackground(Theme.CARD_BG);
        setOpaque(true);
        setPreferredSize(new Dimension(420, 260));
    }

    public void setData(List<CategoryCount> items) {
        this.items = items == null ? Collections.emptyList() : items;
        repaint();
    }

    public void setEmptyMessage(String emptyMessage) {
        this.emptyMessage = emptyMessage;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int w = getWidth();
        int h = getHeight();

        if (items.isEmpty() || items.stream().allMatch(i -> i.count() == 0)) {
            g2.setFont(Theme.FONT_BODY);
            g2.setColor(Theme.TEXT_MUTED);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(emptyMessage, (w - fm.stringWidth(emptyMessage)) / 2, h / 2);
            g2.dispose();
            return;
        }

        int maxVal = items.stream().mapToInt(CategoryCount::count).max().orElse(1);
        int labelWidth = Math.min(165, Math.max(115, w / 3));
        int rightPadding = 44;
        int topPadding = 10;
        int rowHeight = Math.max(24, (h - topPadding * 2) / Math.max(1, items.size()));
        int barHeight = Math.min(18, Math.max(10, rowHeight - 10));
        int trackWidth = Math.max(40, w - labelWidth - rightPadding);

        Font labelFont = Theme.FONT_SMALL;
        Font countFont = Theme.FONT_SMALL.deriveFont(Font.BOLD);

        for (int i = 0; i < items.size(); i++) {
            CategoryCount item = items.get(i);
            int yCenter = topPadding + i * rowHeight + rowHeight / 2;
            int barY = yCenter - barHeight / 2;

            // Label
            g2.setFont(labelFont);
            g2.setColor(Theme.TEXT_SECONDARY);
            String label = truncate(item.label(), g2.getFontMetrics(), labelWidth - 12);
            int textY = yCenter + g2.getFontMetrics().getAscent() / 2 - 1;
            g2.drawString(label, 4, textY);

            // Track background
            g2.setColor(new ColorHelper().track());
            g2.fillRoundRect(labelWidth, barY, trackWidth, barHeight, 6, 6);

            // Filled bar
            int barW = maxVal == 0 ? 0 : (int) Math.round((item.count() * 1.0 / maxVal) * trackWidth);
            if (item.count() > 0 && barW < 6) {
                barW = 6;
            }
            g2.setColor(Theme.CHART_COLORS[i % Theme.CHART_COLORS.length]);
            g2.fillRoundRect(labelWidth, barY, barW, barHeight, 6, 6);

            // Value text
            g2.setFont(countFont);
            g2.setColor(Theme.TEXT_PRIMARY);
            g2.drawString(String.valueOf(item.count()), labelWidth + trackWidth + 10, textY);
        }

        g2.dispose();
    }

    private String truncate(String text, FontMetrics fm, int maxWidth) {
        if (fm.stringWidth(text) <= maxWidth) {
            return text;
        }
        String suffix = "...";
        int idx = text.length();
        while (idx > 0 && fm.stringWidth(text.substring(0, idx) + suffix) > maxWidth) {
            idx--;
        }
        return text.substring(0, idx) + suffix;
    }

    private static class ColorHelper {
        java.awt.Color track() {
            return new java.awt.Color(0xE2, 0xE8, 0xF0);
        }
    }
}
