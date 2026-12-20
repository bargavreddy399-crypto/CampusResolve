package com.campusresolve.ui;

import com.campusresolve.model.Complaint;
import com.campusresolve.repository.ComplaintRepository;
import com.campusresolve.service.CsvExportService;
import com.campusresolve.ui.components.BadgeRenderer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Searchable, filterable, sortable complaint management table with CSV export.
 */
public class AllComplaintsPanel extends JPanel {

    private final ComplaintRepository repository;
    private final CsvExportService csvExportService;
    private final Consumer<String> openDetails;

    private final JTextField searchField = new JTextField(20);
    private final JComboBox<String> categoryFilter;
    private final JComboBox<String> priorityFilter = new JComboBox<>(new String[] { "All", "High", "Medium", "Low" });
    private final JComboBox<String> statusFilter = new JComboBox<>(
            new String[] { "All", "Pending", "In Progress", "Resolved" });
    private final JLabel countLabel = new JLabel("0 complaints");

    private final DefaultTableModel tableModel;
    private final JTable table;
    private List<Complaint> currentRows = new ArrayList<>();

    public AllComplaintsPanel(
            ComplaintRepository repository,
            CsvExportService csvExportService,
            Consumer<String> openDetails) {
        this.repository = repository;
        this.csvExportService = csvExportService;
        this.openDetails = openDetails;

        List<String> cats = new ArrayList<>();
        cats.add("All");
        cats.addAll(Complaint.CATEGORIES);
        this.categoryFilter = new JComboBox<>(cats.toArray(new String[0]));

        setLayout(new BorderLayout(0, 14));
        setBackground(Theme.CANVAS_BG);
        setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        // Header
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        JLabel h1 = new JLabel("All Complaints");
        h1.setFont(Theme.FONT_TITLE);
        h1.setForeground(Theme.TEXT_PRIMARY);
        JLabel sub = new JLabel(
                "Search by ID, title, description, or location. Filter by category, priority, and status.");
        sub.setFont(Theme.FONT_SUBTITLE);
        sub.setForeground(Theme.TEXT_MUTED);
        titles.add(h1);
        titles.add(Box.createVerticalStrut(2));
        titles.add(sub);

        JPanel rightBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rightBtns.setOpaque(false);
        JButton exportBtn = new JButton("Export CSV");
        exportBtn.setBackground(Theme.NAVY_ACTIVE);
        exportBtn.setForeground(Color.WHITE);
        exportBtn.setFont(Theme.FONT_BODY_BOLD);
        exportBtn.addActionListener(e -> exportCurrentView());

        JButton openBtn = new JButton("View / Edit Selected");
        openBtn.addActionListener(e -> openSelectedComplaint());
        rightBtns.add(openBtn);
        rightBtns.add(exportBtn);

        header.add(titles, BorderLayout.WEST);
        header.add(rightBtns, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        // Card wrapping filter bar + table
        JPanel card = new JPanel(new BorderLayout(0, 12));
        card.setBackground(Theme.CARD_BG);
        card.setBorder(Theme.cardBorder());

        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        filters.setOpaque(false);
        searchField.putClientProperty("JTextField.placeholderText", "Search ID, description, building, location...");
        filters.add(new JLabel("Search:"));
        filters.add(searchField);
        filters.add(new JLabel("Category:"));
        filters.add(categoryFilter);
        filters.add(new JLabel("Priority:"));
        filters.add(priorityFilter);
        filters.add(new JLabel("Status:"));
        filters.add(statusFilter);
        JButton resetBtn = new JButton("Reset");
        resetBtn.addActionListener(e -> {
            searchField.setText("");
            categoryFilter.setSelectedIndex(0);
            priorityFilter.setSelectedIndex(0);
            statusFilter.setSelectedIndex(0);
            refreshTable();
        });
        filters.add(resetBtn);
        card.add(filters, BorderLayout.NORTH);

        String[] columns = { "ID", "Title", "Submitter", "Building / Location", "Category", "Priority", "Status",
                "Assigned To", "Duplicates", "Tag" };
        tableModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        table = new JTable(tableModel);
        table.setRowSorter(new TableRowSorter<>(tableModel));
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(0).setPreferredWidth(76);
        table.getColumnModel().getColumn(1).setPreferredWidth(195);
        table.getColumnModel().getColumn(2).setPreferredWidth(105);
        table.getColumnModel().getColumn(3).setPreferredWidth(160);
        table.getColumnModel().getColumn(4).setPreferredWidth(120);
        table.getColumnModel().getColumn(5).setPreferredWidth(80);
        table.getColumnModel().getColumn(6).setPreferredWidth(92);
        table.getColumnModel().getColumn(7).setPreferredWidth(105);
        table.getColumnModel().getColumn(8).setPreferredWidth(88);
        table.getColumnModel().getColumn(9).setPreferredWidth(58);

        table.getColumnModel().getColumn(5).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.PRIORITY));
        table.getColumnModel().getColumn(6).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.STATUS));
        table.getColumnModel().getColumn(8).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.DUPLICATE));

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    openSelectedComplaint();
                }
            }
        });

        card.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        countLabel.setFont(Theme.FONT_SMALL);
        countLabel.setForeground(Theme.TEXT_MUTED);
        JLabel hint = new JLabel(
                "Tip: Click column headers to sort. Double-click a row to edit or update resolution history.");
        hint.setFont(Theme.FONT_SMALL);
        hint.setForeground(Theme.TEXT_MUTED);
        footer.add(countLabel, BorderLayout.WEST);
        footer.add(hint, BorderLayout.EAST);
        card.add(footer, BorderLayout.SOUTH);

        add(card, BorderLayout.CENTER);

        // Live filtering listeners
        DocumentListener dl = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                refreshTable();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                refreshTable();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                refreshTable();
            }
        };
        searchField.getDocument().addDocumentListener(dl);
        categoryFilter.addActionListener(e -> refreshTable());
        priorityFilter.addActionListener(e -> refreshTable());
        statusFilter.addActionListener(e -> refreshTable());
    }

    public void refreshTable() {
        try {
            currentRows = repository.search(
                    searchField.getText(),
                    String.valueOf(categoryFilter.getSelectedItem()),
                    String.valueOf(priorityFilter.getSelectedItem()),
                    String.valueOf(statusFilter.getSelectedItem()));
            tableModel.setRowCount(0);
            for (Complaint c : currentRows) {
                String dupLabel = c.hasPotentialDuplicates() ? c.getDuplicateOfIds() : "-";
                String submitter = (c.getSubmittedByName() == null || c.getSubmittedByName().isBlank())
                        ? (c.getSubmittedByUserId() == null ? "-" : c.getSubmittedByUserId())
                        : c.getSubmittedByName();
                String assignee = (c.getAssignedToName() == null || c.getAssignedToName().isBlank())
                        ? "Unassigned"
                        : c.getAssignedToName();
                tableModel.addRow(new Object[] {
                        c.getId(),
                        c.getTitle(),
                        submitter,
                        c.getBuilding() + " — " + c.getLocation(),
                        c.getCategory(),
                        c.getFinalPriority(),
                        c.getStatus(),
                        assignee,
                        dupLabel,
                        c.isDemo() ? "DEMO" : "USER"
                });
            }
            countLabel.setText(currentRows.size() + " complaint(s) shown");
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Error loading complaints: " + ex.getMessage(), "Database Error",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openSelectedComplaint() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            JOptionPane.showMessageDialog(this, "Select a complaint row first.", "No Selection",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int modelRow = table.convertRowIndexToModel(viewRow);
        String id = String.valueOf(tableModel.getValueAt(modelRow, 0));
        openDetails.accept(id);
    }

    private void exportCurrentView() {
        if (currentRows.isEmpty()) {
            JOptionPane.showMessageDialog(this, "There are no complaints to export with the current filter.",
                    "Empty Export", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Export Complaints to CSV");
        chooser.setSelectedFile(new java.io.File("campusresolve-report-" + LocalDate.now() + ".csv"));
        chooser.setFileFilter(new FileNameExtensionFilter("CSV Files (*.csv)", "csv"));

        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            Path target = chooser.getSelectedFile().toPath();
            if (!target.toString().toLowerCase().endsWith(".csv")) {
                target = Path.of(target + ".csv");
            }
            try {
                int exported = csvExportService.exportToCsv(currentRows, target);
                JOptionPane.showMessageDialog(this,
                        "Exported " + exported + " complaint(s) to:\n" + target.toAbsolutePath(),
                        "CSV Export Successful", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "CSV export failed: " + ex.getMessage(), "Export Error",
                        JOptionPane.ERROR_MESSAGE);
            }
        }
    }
}
