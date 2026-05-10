package com.rag.mcp.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Database service for MCP tools — executes parameterized SQL queries
 * against the 6 HR tables using NamedParameterJdbcTemplate.
 *
 * <p>All queries use named parameters to prevent SQL injection.
 * FIX: added getTeamStats() for the team_stats tool.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class McpDatabaseService {

    private final NamedParameterJdbcTemplate namedJdbc;

    // ── Employee queries ──────────────────────────────────────────────────────

    public List<Map<String, Object>> getEmployees(String department, String status) {
        String sql = "SELECT id, employee_id, first_name, last_name, email, department, job_title, hire_date, status " +
                     "FROM employees WHERE 1=1 " +
                     (department != null ? "AND LOWER(department) = LOWER(:department) " : "") +
                     (status != null ? "AND status = :status " : "") +
                     "ORDER BY last_name, first_name";

        MapSqlParameterSource params = new MapSqlParameterSource();
        if (department != null) params.addValue("department", department);
        if (status != null)     params.addValue("status", status);

        return namedJdbc.queryForList(sql, params);
    }

    public Map<String, Object> getEmployeeById(int employeeId) {
        String sql = "SELECT * FROM employees WHERE id = :id";
        List<Map<String, Object>> rows = namedJdbc.queryForList(sql,
                new MapSqlParameterSource("id", employeeId));
        return rows.isEmpty() ? Map.of("error", "Employee not found") : rows.get(0);
    }

    // ── Leave request queries ─────────────────────────────────────────────────

    public List<Map<String, Object>> getLeaveRequests(Integer employeeId, String status) {
        String sql = "SELECT lr.*, e.first_name, e.last_name FROM leave_requests lr " +
                     "JOIN employees e ON lr.employee_id = e.id WHERE 1=1 " +
                     (employeeId != null ? "AND lr.employee_id = :employeeId " : "") +
                     (status != null ? "AND lr.status = :status " : "") +
                     "ORDER BY lr.created_at DESC";

        MapSqlParameterSource params = new MapSqlParameterSource();
        if (employeeId != null) params.addValue("employeeId", employeeId);
        if (status != null)     params.addValue("status", status);

        return namedJdbc.queryForList(sql, params);
    }

    // ── Expense report queries ────────────────────────────────────────────────

    public List<Map<String, Object>> getExpenseReports(Integer employeeId, String status) {
        String sql = "SELECT er.*, e.first_name, e.last_name FROM expense_reports er " +
                     "JOIN employees e ON er.employee_id = e.id WHERE 1=1 " +
                     (employeeId != null ? "AND er.employee_id = :employeeId " : "") +
                     (status != null ? "AND er.status = :status " : "") +
                     "ORDER BY er.report_date DESC";

        MapSqlParameterSource params = new MapSqlParameterSource();
        if (employeeId != null) params.addValue("employeeId", employeeId);
        if (status != null)     params.addValue("status", status);

        return namedJdbc.queryForList(sql, params);
    }

    // ── Attendance queries ────────────────────────────────────────────────────

    public List<Map<String, Object>> getAttendance(int employeeId, String fromDate, String toDate) {
        String sql = "SELECT * FROM attendance WHERE employee_id = :employeeId " +
                     "AND work_date BETWEEN :fromDate AND :toDate ORDER BY work_date DESC";

        return namedJdbc.queryForList(sql, new MapSqlParameterSource()
                .addValue("employeeId", employeeId)
                .addValue("fromDate", fromDate)
                .addValue("toDate", toDate));
    }

    // ── Performance review queries ────────────────────────────────────────────

    public List<Map<String, Object>> getPerformanceReviews(Integer employeeId, String period) {
        String sql = "SELECT pr.*, e.first_name, e.last_name FROM performance_reviews pr " +
                     "JOIN employees e ON pr.employee_id = e.id WHERE 1=1 " +
                     (employeeId != null ? "AND pr.employee_id = :employeeId " : "") +
                     (period != null ? "AND pr.review_period = :period " : "") +
                     "ORDER BY pr.review_date DESC";

        MapSqlParameterSource params = new MapSqlParameterSource();
        if (employeeId != null) params.addValue("employeeId", employeeId);
        if (period != null)     params.addValue("period", period);

        return namedJdbc.queryForList(sql, params);
    }

    // ── Open positions queries ────────────────────────────────────────────────

    public List<Map<String, Object>> getOpenPositions(String department, String status) {
        String sql = "SELECT * FROM open_positions WHERE 1=1 " +
                     (department != null ? "AND LOWER(department) = LOWER(:department) " : "") +
                     (status != null ? "AND status = :status " : "") +
                     "ORDER BY posted_date DESC";

        MapSqlParameterSource params = new MapSqlParameterSource();
        if (department != null) params.addValue("department", department);
        if (status != null)     params.addValue("status", status);

        return namedJdbc.queryForList(sql, params);
    }

    // ── Team stats (aggregated) ───────────────────────────────────────────────

    /**
     * Returns aggregated HR stats: headcount by department, open positions,
     * pending leave requests, and pending expenses.
     * Optionally scoped to a single department.
     */
    public Map<String, Object> getTeamStats(String department) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        if (department != null) params.addValue("department", department);

        // Headcount by department
        String headcountSql = "SELECT department, COUNT(*) as headcount FROM employees " +
                              "WHERE status = 'ACTIVE' " +
                              (department != null ? "AND LOWER(department) = LOWER(:department) " : "") +
                              "GROUP BY department ORDER BY headcount DESC";
        List<Map<String, Object>> headcount = namedJdbc.queryForList(headcountSql, params);

        // Open positions
        String openPosSql = "SELECT COUNT(*) FROM open_positions WHERE status = 'OPEN'" +
                            (department != null ? " AND LOWER(department) = LOWER(:department)" : "");
        Long openPositions = namedJdbc.queryForObject(openPosSql, params, Long.class);

        // Pending leave requests
        String pendingLeaveSql = "SELECT COUNT(*) FROM leave_requests lr " +
                                 "JOIN employees e ON lr.employee_id = e.id " +
                                 "WHERE lr.status = 'PENDING'" +
                                 (department != null ? " AND LOWER(e.department) = LOWER(:department)" : "");
        Long pendingLeave = namedJdbc.queryForObject(pendingLeaveSql, params, Long.class);

        // Pending expenses
        String pendingExpSql = "SELECT COUNT(*) FROM expense_reports er " +
                               "JOIN employees e ON er.employee_id = e.id " +
                               "WHERE er.status = 'PENDING'" +
                               (department != null ? " AND LOWER(e.department) = LOWER(:department)" : "");
        Long pendingExpenses = namedJdbc.queryForObject(pendingExpSql, params, Long.class);

        return Map.of(
                "headcountByDepartment", headcount,
                "openPositions",         openPositions != null ? openPositions : 0L,
                "pendingLeaveRequests",  pendingLeave != null ? pendingLeave : 0L,
                "pendingExpenses",       pendingExpenses != null ? pendingExpenses : 0L,
                "scopedToDepartment",    department != null ? department : "ALL"
        );
    }
}
