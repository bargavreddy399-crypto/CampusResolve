package com.campusresolve.ui.components;

import com.campusresolve.ui.Theme;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.TableCellRenderer;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * Pill badge cell renderer for meaningful priority and status colors in JTables.
 */
public class BadgeRenderer extends JPanel implements TableCellRenderer {

    public enum Mode {
        STATUS,
        PRIORITY,
        DUPLICATE
    }

    private final Mode mode;
    private final PillLabel pill = new PillLabel();

    public BadgeRenderer(Mode mode) {
        this.mode = mode;
        setLayout(new FlowLayout(FlowLayout.CENTER, 0, 5));
        setOpaque(true);
        add(pill);
    }

    @Override
    public Component getTableCellRendererComponent(
            JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column
    ) {
        String text = value == null ? "" : value.toString();
        setBackground(isSelected ? table.getSelectionBackground()
                : (row % 2 == 0 ? Color.WHITE : Theme.TABLE_ALT_ROW));

        if (text.isBlank() || "-".equals(text)) {
            pill.setVisible(false);
            return this;
        }

        pill.setVisible(true);
        pill.setText(text);
        if (mode == Mode.STATUS) {
            pill.setColors(Theme.statusBackground(text), Theme.statusForeground(text));
        } else if (mode == Mode.PRIORITY) {
            pill.setColors(Theme.priorityBackground(text), Theme.priorityForeground(text));
        } else {
            pill.setColors(Theme.ORANGE_SOFT, Theme.ORANGE_TEXT);
        }
        return this;
    }

    private static class PillLabel extends JLabel {
        private Color bgColor = Theme.BLUE_SOFT;

        PillLabel() {
            setFont(Theme.FONT_SMALL.deriveFont(java.awt.Font.BOLD));
            setHorizontalAlignment(SwingConstants.CENTER);
            setOpaque(false);
            setBorder(javax.swing.BorderFactory.createEmptyBorder(3, 10, 3, 10));
        }

        void setColors(Color bg, Color fg) {
            this.bgColor = bg;
            setForeground(fg);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(bgColor);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
