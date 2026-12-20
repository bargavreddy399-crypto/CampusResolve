package com.campusresolve.ui;

import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.BorderFactory;
import javax.swing.UIManager;
import javax.swing.border.Border;
import java.awt.Color;
import java.awt.Font;

/**
 * Centralized Navy, Blue, and Neutral design tokens + semantic status colors.
 */
public final class Theme {

    // Core brand & surface palette
    public static final Color NAVY_DARK = new Color(0x0F, 0x1E, 0x36);
    public static final Color NAVY_HOVER = new Color(0x1A, 0x2F, 0x52);
    public static final Color NAVY_ACTIVE = new Color(0x1E, 0x4D, 0x8C);
    public static final Color BLUE_PRIMARY = new Color(0x1D, 0x4E, 0xD8);
    public static final Color BLUE_ACCENT = new Color(0x3B, 0x82, 0xF6);
    public static final Color BLUE_SOFT = new Color(0xDB, 0xEA, 0xFE);
    public static final Color CANVAS_BG = new Color(0xF4, 0xF6, 0xFA);
    public static final Color CARD_BG = Color.WHITE;
    public static final Color BORDER_SUBTLE = new Color(0xE2, 0xE8, 0xF0);
    public static final Color TABLE_ALT_ROW = new Color(0xF8, 0xFA, 0xFC);

    // Typography colors
    public static final Color TEXT_PRIMARY = new Color(0x0F, 0x17, 0x2A);
    public static final Color TEXT_SECONDARY = new Color(0x47, 0x55, 0x69);
    public static final Color TEXT_MUTED = new Color(0x64, 0x74, 0x8B);
    public static final Color TEXT_ON_DARK = new Color(0xE2, 0xE8, 0xF0);
    public static final Color TEXT_ON_DARK_MUTED = new Color(0x94, 0xA3, 0xB8);

    // Semantic status / priority colors
    public static final Color RED_TEXT = new Color(0xB9, 0x1C, 0x1C);
    public static final Color RED_SOLID = new Color(0xDC, 0x26, 0x26);
    public static final Color RED_SOFT = new Color(0xFE, 0xE2, 0xE2);

    public static final Color ORANGE_TEXT = new Color(0xB4, 0x53, 0x09);
    public static final Color ORANGE_SOLID = new Color(0xEA, 0x58, 0x0C);
    public static final Color ORANGE_SOFT = new Color(0xFE, 0xF3, 0xC7);

    public static final Color GREEN_TEXT = new Color(0x15, 0x80, 0x3D);
    public static final Color GREEN_SOLID = new Color(0x16, 0xA3, 0x4A);
    public static final Color GREEN_SOFT = new Color(0xDC, 0xFC, 0xE7);

    // Chart palette
    public static final Color[] CHART_COLORS = new Color[]{
            new Color(0x1D, 0x4E, 0xD8),
            new Color(0x02, 0x84, 0xC7),
            new Color(0x0D, 0x94, 0x88),
            new Color(0x16, 0xA3, 0x4A),
            new Color(0xD9, 0x77, 0x06),
            new Color(0xDC, 0x26, 0x26),
            new Color(0x4F, 0x46, 0xE5),
            new Color(0x64, 0x74, 0x8B)
    };

    // Fonts
    public static final Font FONT_TITLE = new Font("Segoe UI", Font.BOLD, 22);
    public static final Font FONT_SUBTITLE = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_SECTION = new Font("Segoe UI", Font.BOLD, 15);
    public static final Font FONT_BODY = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_BODY_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    public static final Font FONT_SMALL = new Font("Segoe UI", Font.PLAIN, 12);
    public static final Font FONT_KPI = new Font("Segoe UI", Font.BOLD, 28);
    public static final Font FONT_NAV = new Font("Segoe UI", Font.PLAIN, 14);
    public static final Font FONT_NAV_BOLD = new Font("Segoe UI", Font.BOLD, 14);

    private Theme() {}

    public static void installLookAndFeel() {
        FlatLightLaf.setup();
        UIManager.put("defaultFont", FONT_BODY);
        UIManager.put("Component.arc", 10);
        UIManager.put("Button.arc", 8);
        UIManager.put("TextComponent.arc", 8);
        UIManager.put("ProgressBar.arc", 8);
        UIManager.put("Component.focusColor", BLUE_ACCENT);
        UIManager.put("Component.focusWidth", 1);
        UIManager.put("Panel.background", CANVAS_BG);
        UIManager.put("Table.rowHeight", 34);
        UIManager.put("Table.showHorizontalLines", true);
        UIManager.put("Table.showVerticalLines", false);
        UIManager.put("Table.gridColor", BORDER_SUBTLE);
        UIManager.put("Table.selectionBackground", BLUE_SOFT);
        UIManager.put("Table.selectionForeground", TEXT_PRIMARY);
        UIManager.put("TableHeader.background", new Color(0xF1, 0xF5, 0xF9));
        UIManager.put("TableHeader.foreground", TEXT_SECONDARY);
        UIManager.put("TableHeader.font", FONT_BODY_BOLD);
        UIManager.put("ScrollPane.border", BorderFactory.createLineBorder(BORDER_SUBTLE));
        UIManager.put("TabbedPane.selectedBackground", CARD_BG);
        UIManager.put("OptionPane.messageFont", FONT_BODY);
    }

    public static Border cardBorder() {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1, true),
                BorderFactory.createEmptyBorder(16, 18, 16, 18)
        );
    }

    public static Border cardBorderCompact() {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1, true),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)
        );
    }

    public static Color statusForeground(String status) {
        if ("Resolved".equalsIgnoreCase(status)) return GREEN_TEXT;
        if ("Closed".equalsIgnoreCase(status)) return new Color(0x33, 0x41, 0x55);
        if ("Reopened".equalsIgnoreCase(status)) return RED_TEXT;
        if ("In Progress".equalsIgnoreCase(status)) return ORANGE_TEXT;
        return BLUE_PRIMARY;
    }

    public static Color statusBackground(String status) {
        if ("Resolved".equalsIgnoreCase(status)) return GREEN_SOFT;
        if ("Closed".equalsIgnoreCase(status)) return new Color(0xE2, 0xE8, 0xF0);
        if ("Reopened".equalsIgnoreCase(status)) return RED_SOFT;
        if ("In Progress".equalsIgnoreCase(status)) return ORANGE_SOFT;
        return BLUE_SOFT;
    }

    public static Color priorityForeground(String priority) {
        if ("High".equalsIgnoreCase(priority)) return RED_TEXT;
        if ("Medium".equalsIgnoreCase(priority)) return ORANGE_TEXT;
        return GREEN_TEXT;
    }

    public static Color priorityBackground(String priority) {
        if ("High".equalsIgnoreCase(priority)) return RED_SOFT;
        if ("Medium".equalsIgnoreCase(priority)) return ORANGE_SOFT;
        return GREEN_SOFT;
    }
}
