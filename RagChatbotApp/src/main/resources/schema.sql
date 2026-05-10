-- ============================================================
-- RAG Chatbot App — Database Schema
-- Compatible with H2 (dev) and PostgreSQL (prod)
-- ============================================================

-- Employees
CREATE TABLE IF NOT EXISTS employees (
    id          SERIAL PRIMARY KEY,
    employee_id VARCHAR(20)  NOT NULL UNIQUE,
    first_name  VARCHAR(100) NOT NULL,
    last_name   VARCHAR(100) NOT NULL,
    email       VARCHAR(255) NOT NULL UNIQUE,
    department  VARCHAR(100),
    job_title   VARCHAR(150),
    hire_date   DATE,
    salary      NUMERIC(12, 2),
    manager_id  INT REFERENCES employees(id),
    status      VARCHAR(20) DEFAULT 'ACTIVE',
    created_at  TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Leave Requests
CREATE TABLE IF NOT EXISTS leave_requests (
    id            SERIAL PRIMARY KEY,
    employee_id   INT NOT NULL REFERENCES employees(id),
    leave_type    VARCHAR(50) NOT NULL,   -- PTO, SICK, UNPAID
    start_date    DATE NOT NULL,
    end_date      DATE NOT NULL,
    days_requested NUMERIC(4,1),
    status        VARCHAR(20) DEFAULT 'PENDING', -- PENDING, APPROVED, REJECTED
    reason        TEXT,
    approved_by   INT REFERENCES employees(id),
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Expense Reports
CREATE TABLE IF NOT EXISTS expense_reports (
    id            SERIAL PRIMARY KEY,
    employee_id   INT NOT NULL REFERENCES employees(id),
    report_date   DATE NOT NULL,
    category      VARCHAR(100),           -- TRAVEL, MEALS, EQUIPMENT, TRAINING
    amount        NUMERIC(10, 2) NOT NULL,
    currency      VARCHAR(3) DEFAULT 'USD',
    description   TEXT,
    status        VARCHAR(20) DEFAULT 'PENDING',
    receipt_url   VARCHAR(500),
    approved_by   INT REFERENCES employees(id),
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Attendance
CREATE TABLE IF NOT EXISTS attendance (
    id            SERIAL PRIMARY KEY,
    employee_id   INT NOT NULL REFERENCES employees(id),
    work_date     DATE NOT NULL,
    check_in      TIME,
    check_out     TIME,
    hours_worked  NUMERIC(4, 2),
    work_type     VARCHAR(20) DEFAULT 'OFFICE', -- OFFICE, REMOTE, HYBRID
    notes         TEXT,
    UNIQUE (employee_id, work_date)
);

-- Performance Reviews
CREATE TABLE IF NOT EXISTS performance_reviews (
    id              SERIAL PRIMARY KEY,
    employee_id     INT NOT NULL REFERENCES employees(id),
    reviewer_id     INT REFERENCES employees(id),
    review_period   VARCHAR(20),           -- e.g. "2026-H1", "2026-ANNUAL"
    review_date     DATE,
    rating          INT CHECK (rating BETWEEN 1 AND 5),
    goals_score     NUMERIC(3,1),
    skills_score    NUMERIC(3,1),
    comments        TEXT,
    merit_increase  NUMERIC(5,2),          -- percentage
    status          VARCHAR(20) DEFAULT 'DRAFT',
    created_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Open Positions
CREATE TABLE IF NOT EXISTS open_positions (
    id              SERIAL PRIMARY KEY,
    job_code        VARCHAR(30) NOT NULL UNIQUE,
    title           VARCHAR(150) NOT NULL,
    department      VARCHAR(100),
    location        VARCHAR(150),
    employment_type VARCHAR(30) DEFAULT 'FULL_TIME',
    salary_min      NUMERIC(12, 2),
    salary_max      NUMERIC(12, 2),
    description     TEXT,
    requirements    TEXT,
    posted_date     DATE,
    closing_date    DATE,
    status          VARCHAR(20) DEFAULT 'OPEN',  -- OPEN, FILLED, CANCELLED
    created_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
