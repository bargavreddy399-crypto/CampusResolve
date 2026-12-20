package com.campusresolve.ui;

import com.campusresolve.model.User;
import com.campusresolve.model.UserRole;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Modern role-aware navy sidebar navigation rail with signed-in user badge and Sign Out.
 */
public class SidebarPanel extends JPanel {

    public static final String PAGE_DASHBOARD = "dashboard";
    public static final String PAGE_NEW = "new";
    public static final String PAGE_ALL = "all";
    public static final String PAGE_DETAILS = "details";
    public static final String PAGE_ANALYTICS = "analytics";
    public static final String PAGE_SETTINGS = "settings";

    public static final String PAGE_STUDENT_SUBMIT = "student_submit";
    public static final String PAGE_STUDENT_MINE = "student_mine";
    public static final String PAGE_STAFF_TASKS = "staff_tasks";

    private final Map<String, NavButton> buttons = new LinkedHashMap<>();
    private final Consumer<String> onNavigate;
    private String activeKey = PAGE_DASHBOARD;

    public SidebarPanel(User currentUser, Consumer<String> onNavigate, Runnable onSignOut) {
        this.onNavigate = onNavigate;
        setLayout(new BorderLayout());
        setBackground(Theme.NAVY_DARK);
        setPreferredSize(new Dimension(240, 720));

        // Brand header
        JPanel brandPanel = new JPanel();
        brandPanel.setOpaque(false);
        brandPanel.setLayout(new BoxLayout(brandPanel, BoxLayout.Y_AXIS));
        brandPanel.setBorder(BorderFactory.createEmptyBorder(22, 20, 18, 18));

        JLabel badge = new JLabel("CAMPUSRESOLVE");
        badge.setFont(new Font("Segoe UI", Font.BOLD, 16));
        badge.setForeground(Color.WHITE);

        JLabel tagline = new JLabel("Smart Issue Analysis System");
        tagline.setFont(Theme.FONT_SMALL);
        tagline.setForeground(Theme.TEXT_ON_DARK_MUTED);

        brandPanel.add(badge);
        brandPanel.add(Box.createVerticalStrut(3));
        brandPanel.add(tagline);
        brandPanel.add(Box.createVerticalStrut(12));

        // Authenticated user badge
        JPanel userBox = new JPanel();
        userBox.setBackground(new Color(0x16, 0x29, 0x47));
        userBox.setLayout(new BoxLayout(userBox, BoxLayout.Y_AXIS));
        userBox.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x27, 0x41, 0x6B), 1, true),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)
        ));
        userBox.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel nameLbl = new JLabel(currentUser.getFullName());
        nameLbl.setFont(Theme.FONT_BODY_BOLD);
        nameLbl.setForeground(Color.WHITE);
        JLabel roleLbl = new JLabel(currentUser.getRole().getLabel() + " · " + currentUser.getUserId());
        roleLbl.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        roleLbl.setForeground(Theme.BLUE_ACCENT);
        userBox.add(nameLbl);
        userBox.add(Box.createVerticalStrut(2));
        userBox.add(roleLbl);
        brandPanel.add(userBox);

        add(brandPanel, BorderLayout.NORTH);

        // Role-based Navigation items
        JPanel navList = new JPanel();
        navList.setOpaque(false);
        navList.setLayout(new BoxLayout(navList, BoxLayout.Y_AXIS));
        navList.setBorder(BorderFactory.createEmptyBorder(4, 12, 12, 12));

        if (currentUser.getRole() == UserRole.ADMIN) {
            addNavItem(navList, PAGE_DASHBOARD, "Dashboard");
            addNavItem(navList, PAGE_NEW, "New Complaint");
            addNavItem(navList, PAGE_ALL, "All Complaints");
            addNavItem(navList, PAGE_DETAILS, "Review & Assign");
            addNavItem(navList, PAGE_ANALYTICS, "Analytics");
            navList.add(Box.createVerticalStrut(10));
            addNavItem(navList, PAGE_SETTINGS, "Settings");
            setActive(PAGE_DASHBOARD);
        } else if (currentUser.getRole() == UserRole.STUDENT_FACULTY) {
            addNavItem(navList, PAGE_STUDENT_SUBMIT, "Submit Complaint");
            addNavItem(navList, PAGE_STUDENT_MINE, "My Complaints");
            setActive(PAGE_STUDENT_SUBMIT);
        } else {
            addNavItem(navList, PAGE_STAFF_TASKS, "Assigned Tasks");
            setActive(PAGE_STAFF_TASKS);
        }

        add(navList, BorderLayout.CENTER);

        // Footer with Sign Out button
        JPanel footer = new JPanel();
        footer.setOpaque(false);
        footer.setLayout(new BoxLayout(footer, BoxLayout.Y_AXIS));
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(0x1E, 0x33, 0x52)),
                BorderFactory.createEmptyBorder(12, 16, 16, 16)
        ));

        JButton signOutBtn = new JButton("Sign Out");
        signOutBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        signOutBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        signOutBtn.setBackground(new Color(0x1F, 0x35, 0x58));
        signOutBtn.setForeground(Color.WHITE);
        signOutBtn.setFont(Theme.FONT_BODY_BOLD);
        signOutBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        signOutBtn.addActionListener(e -> onSignOut.run());

        JLabel note = new JLabel("Human review required for priority");
        note.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        note.setForeground(new Color(0x70, 0x87, 0xA8));
        note.setAlignmentX(Component.LEFT_ALIGNMENT);

        footer.add(signOutBtn);
        footer.add(Box.createVerticalStrut(8));
        footer.add(note);
        add(footer, BorderLayout.SOUTH);
    }

    private void addNavItem(JPanel container, String key, String label) {
        NavButton btn = new NavButton(label);
        btn.addActionListener(e -> {
            setActive(key);
            onNavigate.accept(key);
        });
        btn.setAlignmentX(Component.LEFT_ALIGNMENT);
        buttons.put(key, btn);
        container.add(btn);
        container.add(Box.createVerticalStrut(4));
    }

    public void setActive(String key) {
        this.activeKey = key;
        buttons.forEach((k, btn) -> btn.setActive(k.equals(key)));
    }

    public String getActiveKey() {
        return activeKey;
    }

    private static class NavButton extends JButton {
        private boolean active;
        private boolean hovered;

        NavButton(String text) {
            super(text);
            setHorizontalAlignment(SwingConstants.LEFT);
            setFont(Theme.FONT_NAV);
            setForeground(Theme.TEXT_ON_DARK);
            setOpaque(true);
            setContentAreaFilled(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
            setPreferredSize(new Dimension(212, 42));
            setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 12));

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovered = true;
                    updateVisuals();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovered = false;
                    updateVisuals();
                }
            });
            updateVisuals();
        }

        void setActive(boolean active) {
            this.active = active;
            updateVisuals();
        }

        private void updateVisuals() {
            if (active) {
                setBackground(Theme.NAVY_ACTIVE);
                setForeground(Color.WHITE);
                setFont(Theme.FONT_NAV_BOLD);
                setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 4, 0, 0, Theme.BLUE_ACCENT),
                        BorderFactory.createEmptyBorder(0, 12, 0, 12)
                ));
            } else if (hovered) {
                setBackground(Theme.NAVY_HOVER);
                setForeground(Color.WHITE);
                setFont(Theme.FONT_NAV);
                setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 12));
            } else {
                setBackground(Theme.NAVY_DARK);
                setForeground(Theme.TEXT_ON_DARK);
                setFont(Theme.FONT_NAV);
                setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 12));
            }
            repaint();
        }
    }
}
