package com.campusresolve;

import com.campusresolve.config.DatabaseConfig;
import com.campusresolve.db.DatabaseManager;
import com.campusresolve.model.User;
import com.campusresolve.repository.AnalyticsRepository;
import com.campusresolve.repository.ComplaintRepository;
import com.campusresolve.repository.UserRepository;
import com.campusresolve.service.ApiClient;
import com.campusresolve.service.AuthService;
import com.campusresolve.service.ComplaintService;
import com.campusresolve.service.CsvExportService;
import com.campusresolve.service.PythonAnalyzerService;
import com.campusresolve.ui.ConnectedPortalFrame;
import com.campusresolve.ui.LoginFrame;
import com.campusresolve.ui.MainFrame;
import com.campusresolve.ui.Theme;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * CampusResolve desktop application entry point.
 * Runs non-destructive DB initialization/migration (with automatic SQLite backup),
 * then opens the role-based LoginFrame.
 */
public class Main {

    public static void main(String[] args) {
        Theme.installLookAndFeel();

        DatabaseConfig dbConfig = DatabaseConfig.fromEnvironment();
        DatabaseManager dbManager = new DatabaseManager(dbConfig);

        try {
            dbManager.initialize();
        } catch (Exception ex) {
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
                    null,
                    "Failed to initialize database (" + dbConfig.getDisplayTarget() + "):\n" + ex.getMessage(),
                    "CampusResolve Startup Error",
                    JOptionPane.ERROR_MESSAGE
            ));
            return;
        }

        ComplaintRepository complaintRepository = new ComplaintRepository(dbManager);
        UserRepository userRepository = new UserRepository(dbManager);
        AnalyticsRepository analyticsRepository = new AnalyticsRepository(complaintRepository);
        PythonAnalyzerService analyzerService = new PythonAnalyzerService();
        AuthService authService = new AuthService(userRepository);
        ComplaintService complaintService = new ComplaintService(complaintRepository, userRepository, analyzerService);
        CsvExportService csvExportService = new CsvExportService();

        SwingUtilities.invokeLater(() -> showLogin(
                dbManager,
                complaintRepository,
                userRepository,
                analyticsRepository,
                analyzerService,
                authService,
                complaintService,
                csvExportService
        ));
    }

    private static void showLogin(
            DatabaseManager dbManager,
            ComplaintRepository complaintRepository,
            UserRepository userRepository,
            AnalyticsRepository analyticsRepository,
            PythonAnalyzerService analyzerService,
            AuthService authService,
            ComplaintService complaintService,
            CsvExportService csvExportService
    ) {
        LoginFrame login = new LoginFrame(
                authService,
                user -> openPortalForUser(
                        user,
                        dbManager,
                        complaintRepository,
                        userRepository,
                        analyticsRepository,
                        analyzerService,
                        authService,
                        complaintService,
                        csvExportService
                ),
                (user, apiClient) -> {
                    ConnectedPortalFrame connected = new ConnectedPortalFrame(
                            user,
                            apiClient,
                            () -> SwingUtilities.invokeLater(() -> showLogin(
                                    dbManager,
                                    complaintRepository,
                                    userRepository,
                                    analyticsRepository,
                                    analyzerService,
                                    authService,
                                    complaintService,
                                    csvExportService
                            ))
                    );
                    connected.setVisible(true);
                }
        );
        login.setVisible(true);
    }

    private static void openPortalForUser(
            User user,
            DatabaseManager dbManager,
            ComplaintRepository complaintRepository,
            UserRepository userRepository,
            AnalyticsRepository analyticsRepository,
            PythonAnalyzerService analyzerService,
            AuthService authService,
            ComplaintService complaintService,
            CsvExportService csvExportService
    ) {
        MainFrame frame = new MainFrame(
                user,
                dbManager,
                complaintRepository,
                userRepository,
                analyticsRepository,
                analyzerService,
                complaintService,
                csvExportService,
                () -> {
                    authService.logout();
                    SwingUtilities.invokeLater(() -> showLogin(
                            dbManager,
                            complaintRepository,
                            userRepository,
                            analyticsRepository,
                            analyzerService,
                            authService,
                            complaintService,
                            csvExportService
                    ));
                }
        );
        frame.setVisible(true);
    }
}
