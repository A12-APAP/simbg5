package id.ac.ui.cs.apap.simbg5.query.dashboard;

import id.ac.ui.cs.apap.simbg5.dto.response.dashboard.DashboardResponseDTO;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;

public interface DashboardService {

    DashboardResponseDTO getDashboard(CurrentUser user);
}
