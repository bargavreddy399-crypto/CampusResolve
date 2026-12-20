package com.campusresolve.ui.components;

import com.campusresolve.ui.Theme;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;

/**
 * Clean KPI summary card with a colored left accent bar.
 */
public class MetricCard extends JPanel {

    private final JLabel valueLabel;
    private final JLabel hintLabel;

    public MetricCard(String title, String initialValue, String hint, Color accentColor) {
        setLayout(new BorderLayout(0, 0));
        setBackground(Theme.CARD_BG);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 4, 0, 0, accentColor),
                BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(1, 0, 1, 1, Theme.BORDER_SUBTLE),
                        BorderFactory.createEmptyBorder(14, 16, 14, 16)
                )
        ));

        JPanel content = new JPanel();
        content.setOpaque(false);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(Theme.FONT_SMALL);
        titleLabel.setForeground(Theme.TEXT_MUTED);

        valueLabel = new JLabel(initialValue);
        valueLabel.setFont(Theme.FONT_KPI);
        valueLabel.setForeground(Theme.TEXT_PRIMARY);

        hintLabel = new JLabel(hint == null ? "" : hint);
        hintLabel.setFont(Theme.FONT_SMALL);
        hintLabel.setForeground(Theme.TEXT_SECONDARY);

        content.add(titleLabel);
        content.add(Box.createVerticalStrut(4));
        content.add(valueLabel);
        content.add(Box.createVerticalStrut(2));
        content.add(hintLabel);

        add(content, BorderLayout.CENTER);
        setPreferredSize(new Dimension(180, 102));
    }

    public void setValue(String value) {
        valueLabel.setText(value);
    }

    public void setHint(String hint) {
        hintLabel.setText(hint == null ? "" : hint);
    }
}
