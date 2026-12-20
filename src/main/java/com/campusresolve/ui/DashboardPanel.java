package com.campusresolve.ui;

import com.campusresolve.model.AnalyticsSummary;
import com.campusresolve.model.Complaint;
import com.campusresolve.repository.AnalyticsRepository;
import com.campusresolve.repository.ComplaintRepository;
import com.campusresolve.ui.components.BadgeRenderer;
import com.campusresolve.ui.components.BarChartPanel;
import com.campusresolve.ui.components.MetricCard;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.sql.SQLException;
import java.util.List;
import java.util.function.Consumer;

/**
 * Live dashboard displaying real-time KPIs, category distribution, and recent complaints.
 */
public class DashboardPanel extends JPanel {

    private final AnalyticsRepository analyticsRepository;
    private final ComplaintRepository complaintRepository;
    private final Consumer<String> navigateToPage;
    private final Consumer<String> openComplaintDetails;

    private final MetricCard totalCard = new MetricCard("Total Complaints", "0", "Stored in database", Theme.BLUE_PRIMARY);
    private final MetricCard pendingCard = new MetricCard("Pending", "0", "Awaiting action", Theme.BLUE_ACCENT);
    private final MetricCard inProgressCard = new MetricCard("In Progress", "0", "Being handled", Theme.ORANGE_SOLID);
    private final MetricCard resolvedCard = new MetricCard("Resolved", "0", "0% resolution rate", Theme.GREEN_SOLID);
    private final MetricCard highPriorityCard = new MetricCard("High Priority", "0", "Urgent review items", Theme.RED_SOLID);
    private final MetricCard duplicateCard = new MetricCard("Potential Duplicates", "0", "Flagged, never deleted", Theme.ORANGE_TEXT);

    private final BarChartPanel categoryChart = new BarChartPanel();
    private final DefaultTableModel recentModel;
    private final JTable recentTable;
    private final JLabel statusMessage = new JLabel(" ");

    public DashboardPanel(
            AnalyticsRepository analyticsRepository,
            ComplaintRepository complaintRepository,
            Consumer<String> navigateToPage,
            Consumer<String> openComplaintDetails
    ) {
        this.analyticsRepository = analyticsRepository;
        this.complaintRepository = complaintRepository;
        this.navigateToPage = navigateToPage;
        this.openComplaintDetails = openComplaintDetails;

        setLayout(new BorderLayout(0, 16));
        setBackground(Theme.CANVAS_BG);
        setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        // Header row
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);

        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        JLabel h1 = new JLabel("Dashboard Overview");
        h1.setFont(Theme.FONT_TITLE);
        h1.setForeground(Theme.TEXT_PRIMARY);
        JLabel sub = new JLabel("Live metrics computed from stored complaints (includes clearly labeled synthetic demo records).");
        sub.setFont(Theme.FONT_SUBTITLE);
        sub.setForeground(Theme.TEXT_MUTED);
        titles.add(h1);
        titles.add(Box.createVerticalStrut(2));
        titles.add(sub);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        JButton refreshBtn = new JButton("Refresh");
        refreshBtn.addActionListener(e -> refreshData());
        JButton newBtn = new JButton("+ New Complaint");
        newBtn.setBackground(Theme.BLUE_PRIMARY);
        newBtn.setForeground(Color.WHITE);
        newBtn.setFont(Theme.FONT_BODY_BOLD);
        newBtn.addActionListener(e -> this.navigateToPage.accept(SidebarPanel.PAGE_NEW));
        actions.add(refreshBtn);
        actions.add(newBtn);

        header.add(titles, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        // Body
        JPanel body = new JPanel(new BorderLayout(0, 16));
        body.setOpaque(false);

        JPanel kpiGrid = new JPanel(new GridLayout(2, 3, 14, 14));
        kpiGrid.setOpaque(false);
        kpiGrid.add(totalCard);
        kpiGrid.add(pendingCard);
        kpiGrid.add(inProgressCard);
        kpiGrid.add(resolvedCard);
        kpiGrid.add(highPriorityCard);
        kpiGrid.add(duplicateCard);
        body.add(kpiGrid, BorderLayout.NORTH);

        // Bottom split: recent complaints + category chart
        JPanel bottomGrid = new JPanel(new GridLayout(1, 2, 16, 0));
        bottomGrid.setOpaque(false);

        JPanel chartCard = new JPanel(new BorderLayout(0, 10));
        chartCard.setBackground(Theme.CARD_BG);
        chartCard.setBorder(Theme.cardBorder());
        JLabel chartTitle = new JLabel("Complaints by Category");
        chartTitle.setFont(Theme.FONT_SECTION);
        chartTitle.setForeground(Theme.TEXT_PRIMARY);
        chartCard.add(chartTitle, BorderLayout.NORTH);
        chartCard.add(categoryChart, BorderLayout.CENTER);

        JPanel recentCard = new JPanel(new BorderLayout(0, 10));
        recentCard.setBackground(Theme.CARD_BG);
        recentCard.setBorder(Theme.cardBorder());
        JPanel recentHeader = new JPanel(new BorderLayout());
        recentHeader.setOpaque(false);
        JLabel recentTitle = new JLabel("Recent Complaints");
        recentTitle.setFont(Theme.FONT_SECTION);
        recentTitle.setForeground(Theme.TEXT_PRIMARY);
        JButton viewAllBtn = new JButton("View All");
        viewAllBtn.addActionListener(e -> this.navigateToPage.accept(SidebarPanel.PAGE_ALL));
        recentHeader.add(recentTitle, BorderLayout.WEST);
        recentHeader.add(viewAllBtn, BorderLayout.EAST);

        recentModel = new DefaultTableModel(new String[]{"ID", "Title", "Priority", "Status"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        recentTable = new JTable(recentModel);
        recentTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        recentTable.getColumnModel().getColumn(0).setPreferredWidth(85);
        recentTable.getColumnModel().getColumn(1).setPreferredWidth(230);
        recentTable.getColumnModel().getColumn(2).setPreferredWidth(90);
        recentTable.getColumnModel().getColumn(3).setPreferredWidth(100);
        recentTable.getColumnModel().getColumn(2).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.PRIORITY));
        recentTable.getColumnModel().getColumn(3).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.STATUS));
        recentTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && recentTable.getSelectedRow() >= 0) {
                    String id = String.valueOf(recentModel.getValueAt(recentTable.getSelectedRow(), 0));
                    openComplaintDetails.accept(id);
                }
            }
        });

        JScrollPane tableScroll = new JScrollPane(recentTable);
        tableScroll.setPreferredSize(new Dimension(420, 230));
        JLabel hint = new JLabel("Double-click any row to view details, edit, or update status.");
        hint.setFont(Theme.FONT_SMALL);
        hint.setForeground(Theme.TEXT_MUTED);

        recentCard.add(recentHeader, BorderLayout.NORTH);
        recentCard.add(tableScroll, BorderLayout.CENTER);
        recentCard.add(hint, BorderLayout.SOUTH);

        bottomGrid.add(chartCard);
        bottomGrid.add(recentCard);
        body.add(bottomGrid, BorderLayout.CENTER);

        statusMessage.setFont(Theme.FONT_SMALL);
        statusMessage.setForeground(Theme.RED_TEXT);
        body.add(statusMessage, BorderLayout.SOUTH);

        add(body, BorderLayout.CENTER);
    }

    public void refreshData() {
        try {
            AnalyticsSummary summary = analyticsRepository.computeSummary();
            totalCard.setValue(String.valueOf(summary.totalComplaints()));
            pendingCard.setValue(String.valueOf(summary.pendingCount()));
            inProgressCard.setValue(String.valueOf(summary.inProgressCount()));
            resolvedCard.setValue(String.valueOf(summary.resolvedCount()));
            resolvedCard.setHint(String.format("%.1f%% resolution rate", summary.resolutionRatePercent()));
            highPriorityCard.setValue(String.valueOf(summary.highPriorityCount()));
            highPriorityCard.setHint(summary.reviewedPriorityCount() + " / " + summary.totalComplaints() + " human-reviewed");
            duplicateCard.setValue(String.valueOf(summary.potentialDuplicateCount()));

            categoryChart.setData(summary.categoryDistribution());

            List<Complaint> recent = complaintRepository.findAll();
            recentModel.setRowCount(0);
            int limit = Math.min(8, recent.size());
            for (int i = 0; i < limit; i++) {
                Complaint c = recent.get(i);
                recentModel.addRow(new Object[]{c.getId(), c.getTitle(), c.getFinalPriority(), c.getStatus()});
            }
            statusMessage.setText(" ");
        } catch (SQLException ex) {
            statusMessage.setText("Database error loading dashboard: " + ex.getMessage());
        }
    }
}
