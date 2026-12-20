package com.campusresolve.ui;

import com.campusresolve.model.AnalyticsSummary;
import com.campusresolve.model.CategoryCount;
import com.campusresolve.model.RecurringIssue;
import com.campusresolve.repository.AnalyticsRepository;
import com.campusresolve.ui.components.BarChartPanel;
import com.campusresolve.ui.components.DonutChartPanel;
import com.campusresolve.ui.components.MetricCard;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.sql.SQLException;
import java.util.List;

/**
 * Analytics page powered exclusively by real database aggregations.
 */
public class AnalyticsPanel extends JPanel {

    private final AnalyticsRepository analyticsRepository;

    private final MetricCard resolutionRateCard = new MetricCard("Resolution Rate", "0%", "Resolved / Total", Theme.GREEN_SOLID);
    private final MetricCard avgResolutionCard = new MetricCard("Avg. Resolution Time", "N/A", "Based on resolved timestamps", Theme.BLUE_PRIMARY);
    private final MetricCard reviewCoverageCard = new MetricCard("Priority Review Coverage", "0%", "Human-reviewed complaints", Theme.BLUE_ACCENT);
    private final MetricCard duplicatesCard = new MetricCard("Flagged Duplicates", "0", "Preserved for review", Theme.ORANGE_SOLID);

    private final DonutChartPanel statusDonut = new DonutChartPanel();
    private final DonutChartPanel priorityDonut = new DonutChartPanel();
    private final BarChartPanel categoryBar = new BarChartPanel();
    private final DefaultTableModel recurringModel;

    public AnalyticsPanel(AnalyticsRepository analyticsRepository) {
        this.analyticsRepository = analyticsRepository;

        setLayout(new BorderLayout(0, 14));
        setBackground(Theme.CANVAS_BG);
        setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        // Header
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        JLabel h1 = new JLabel("Analytics & Insights");
        h1.setFont(Theme.FONT_TITLE);
        h1.setForeground(Theme.TEXT_PRIMARY);
        JLabel sub = new JLabel("All charts and statistics are computed dynamically from stored complaints in real time.");
        sub.setFont(Theme.FONT_SUBTITLE);
        sub.setForeground(Theme.TEXT_MUTED);
        titles.add(h1);
        titles.add(Box.createVerticalStrut(2));
        titles.add(sub);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        right.setOpaque(false);
        JButton refreshBtn = new JButton("Refresh Analytics");
        refreshBtn.addActionListener(e -> refreshData());
        right.add(refreshBtn);
        header.add(titles, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        JPanel content = new JPanel(new BorderLayout(0, 14));
        content.setOpaque(false);

        JPanel topMetrics = new JPanel(new GridLayout(1, 4, 14, 0));
        topMetrics.setOpaque(false);
        topMetrics.add(resolutionRateCard);
        topMetrics.add(avgResolutionCard);
        topMetrics.add(reviewCoverageCard);
        topMetrics.add(duplicatesCard);
        content.add(topMetrics, BorderLayout.NORTH);

        JPanel chartsGrid = new JPanel(new GridLayout(2, 2, 14, 14));
        chartsGrid.setOpaque(false);

        chartsGrid.add(wrapCard("Status Breakdown", statusDonut));
        chartsGrid.add(wrapCard("Priority Distribution", priorityDonut));
        chartsGrid.add(wrapCard("Category Distribution", categoryBar));

        recurringModel = new DefaultTableModel(new String[]{"Building", "Category", "Complaints", "Unresolved"}, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        JTable recurringTable = new JTable(recurringModel);
        recurringTable.getColumnModel().getColumn(0).setPreferredWidth(145);
        recurringTable.getColumnModel().getColumn(1).setPreferredWidth(125);
        recurringTable.getColumnModel().getColumn(2).setPreferredWidth(75);
        recurringTable.getColumnModel().getColumn(3).setPreferredWidth(75);
        chartsGrid.add(wrapCard("Recurring Maintenance Issues (Hotspots)", new JScrollPane(recurringTable)));

        content.add(chartsGrid, BorderLayout.CENTER);
        add(content, BorderLayout.CENTER);
    }

    public void refreshData() {
        try {
            AnalyticsSummary s = analyticsRepository.computeSummary();
            resolutionRateCard.setValue(String.format("%.1f%%", s.resolutionRatePercent()));
            resolutionRateCard.setHint(s.resolvedCount() + " of " + s.totalComplaints() + " resolved");

            if (s.averageResolutionHours() == null) {
                avgResolutionCard.setValue("N/A");
                avgResolutionCard.setHint("No resolved records yet");
            } else {
                avgResolutionCard.setValue(String.format("%.1f hrs", s.averageResolutionHours()));
                avgResolutionCard.setHint("Avg. submitted → resolved");
            }

            double reviewPct = s.totalComplaints() == 0 ? 0.0 : (s.reviewedPriorityCount() * 100.0) / s.totalComplaints();
            reviewCoverageCard.setValue(String.format("%.0f%%", reviewPct));
            reviewCoverageCard.setHint(s.reviewedPriorityCount() + " / " + s.totalComplaints() + " reviewed");

            duplicatesCard.setValue(String.valueOf(s.potentialDuplicateCount()));

            statusDonut.setData(
                    List.of(
                            new CategoryCount("Pending", s.pendingCount()),
                            new CategoryCount("In Progress", s.inProgressCount()),
                            new CategoryCount("Resolved", s.resolvedCount())
                    ),
                    List.of(Theme.BLUE_PRIMARY, Theme.ORANGE_SOLID, Theme.GREEN_SOLID),
                    "Status"
            );

            priorityDonut.setData(
                    List.of(
                            new CategoryCount("High", s.highPriorityCount()),
                            new CategoryCount("Medium", s.mediumPriorityCount()),
                            new CategoryCount("Low", s.lowPriorityCount())
                    ),
                    List.of(Theme.RED_SOLID, Theme.ORANGE_SOLID, Theme.GREEN_SOLID),
                    "Priority"
            );

            categoryBar.setData(s.categoryDistribution());

            recurringModel.setRowCount(0);
            for (RecurringIssue ri : s.recurringIssues()) {
                recurringModel.addRow(new Object[]{ri.building(), ri.category(), ri.count(), ri.unresolvedCount()});
            }
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Error computing analytics: " + ex.getMessage(), "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private JPanel wrapCard(String title, java.awt.Component comp) {
        JPanel card = new JPanel(new BorderLayout(0, 8));
        card.setBackground(Theme.CARD_BG);
        card.setBorder(Theme.cardBorder());
        JLabel l = new JLabel(title);
        l.setFont(Theme.FONT_SECTION);
        l.setForeground(Theme.TEXT_PRIMARY);
        card.add(l, BorderLayout.NORTH);
        card.add(comp, BorderLayout.CENTER);
        return card;
    }
}
