-- ============================================================
-- RAG Chatbot App — Sample Data (dev profile)
-- ============================================================

-- Employees (10 records)
INSERT INTO employees (employee_id, first_name, last_name, email, department, job_title, hire_date, salary, status)
VALUES
  ('EMP-001', 'Alice',   'Johnson',  'alice.johnson@acmecorp.example.com',  'Engineering',  'Senior Software Engineer', '2020-03-15', 115000.00, 'ACTIVE'),
  ('EMP-002', 'Bob',     'Martinez', 'bob.martinez@acmecorp.example.com',   'Engineering',  'Software Engineer',        '2021-07-01', 95000.00,  'ACTIVE'),
  ('EMP-003', 'Carol',   'Williams', 'carol.williams@acmecorp.example.com', 'HR',           'HR Manager',               '2018-01-10', 90000.00,  'ACTIVE'),
  ('EMP-004', 'David',   'Lee',      'david.lee@acmecorp.example.com',      'Finance',      'Financial Analyst',        '2022-04-20', 85000.00,  'ACTIVE'),
  ('EMP-005', 'Emma',    'Brown',    'emma.brown@acmecorp.example.com',     'Marketing',    'Marketing Specialist',     '2023-01-05', 75000.00,  'ACTIVE'),
  ('EMP-006', 'Frank',   'Davis',    'frank.davis@acmecorp.example.com',    'Engineering',  'DevOps Engineer',          '2019-09-12', 105000.00, 'ACTIVE'),
  ('EMP-007', 'Grace',   'Wilson',   'grace.wilson@acmecorp.example.com',   'Sales',        'Account Executive',        '2021-11-30', 80000.00,  'ACTIVE'),
  ('EMP-008', 'Henry',   'Taylor',   'henry.taylor@acmecorp.example.com',   'Engineering',  'Tech Lead',                '2017-06-01', 130000.00, 'ACTIVE'),
  ('EMP-009', 'Iris',    'Anderson', 'iris.anderson@acmecorp.example.com',  'Legal',        'Legal Counsel',            '2020-08-15', 120000.00, 'ACTIVE'),
  ('EMP-010', 'James',   'Thomas',   'james.thomas@acmecorp.example.com',   'Engineering',  'Junior Developer',         '2024-02-01', 70000.00,  'ACTIVE')
ON CONFLICT DO NOTHING;

-- Leave Requests
INSERT INTO leave_requests (employee_id, leave_type, start_date, end_date, days_requested, status, reason)
VALUES
  (1, 'PTO',  '2026-07-14', '2026-07-18', 5.0, 'APPROVED', 'Summer vacation'),
  (2, 'SICK', '2026-06-03', '2026-06-04', 2.0, 'APPROVED', 'Flu'),
  (3, 'PTO',  '2026-08-01', '2026-08-05', 5.0, 'PENDING',  'Family trip'),
  (5, 'PTO',  '2026-09-10', '2026-09-12', 3.0, 'PENDING',  'Personal time')
ON CONFLICT DO NOTHING;

-- Expense Reports
INSERT INTO expense_reports (employee_id, report_date, category, amount, description, status)
VALUES
  (1, '2026-05-20', 'TRAINING',  1800.00, 'Spring AI conference registration', 'APPROVED'),
  (6, '2026-05-15', 'TRAVEL',     450.00, 'Flight to AWS re:Invent',           'PENDING'),
  (8, '2026-05-10', 'EQUIPMENT',  299.00, 'Mechanical keyboard for home office','APPROVED'),
  (4, '2026-04-28', 'MEALS',       62.50, 'Client lunch',                      'APPROVED')
ON CONFLICT DO NOTHING;

-- Attendance (last 5 working days for a few employees)
INSERT INTO attendance (employee_id, work_date, check_in, check_out, hours_worked, work_type)
VALUES
  (1, '2026-05-04', '09:00', '17:30', 8.5, 'OFFICE'),
  (1, '2026-05-05', '09:15', '17:00', 7.75,'REMOTE'),
  (2, '2026-05-04', '08:45', '17:15', 8.5, 'OFFICE'),
  (2, '2026-05-05', '09:00', '17:00', 8.0, 'OFFICE'),
  (6, '2026-05-04', '10:00', '18:30', 8.5, 'REMOTE')
ON CONFLICT DO NOTHING;

-- Performance Reviews
INSERT INTO performance_reviews (employee_id, reviewer_id, review_period, review_date, rating, goals_score, skills_score, comments, merit_increase, status)
VALUES
  (1, 8, '2025-ANNUAL', '2025-12-15', 5, 4.8, 4.9, 'Exceptional contributor, led AI migration project.', 7.5, 'COMPLETED'),
  (2, 8, '2025-ANNUAL', '2025-12-15', 4, 4.2, 4.0, 'Strong performer, growing fast.',                    4.0, 'COMPLETED'),
  (6, 8, '2025-ANNUAL', '2025-12-16', 4, 4.5, 4.3, 'Excellent DevOps work, improved CI/CD pipeline.',    5.0, 'COMPLETED'),
  (10,8, '2025-ANNUAL', '2025-12-17', 3, 3.0, 3.2, 'Good start, needs more ownership.',                  2.0, 'COMPLETED')
ON CONFLICT DO NOTHING;

-- Open Positions
INSERT INTO open_positions (job_code, title, department, location, employment_type, salary_min, salary_max, description, posted_date, status)
VALUES
  ('ENG-2026-01', 'Senior Java Engineer',       'Engineering', 'Remote / Atlanta, GA', 'FULL_TIME', 110000, 140000, 'Build production AI systems with Spring Boot and Spring AI.', '2026-04-01', 'OPEN'),
  ('ENG-2026-02', 'ML Platform Engineer',       'Engineering', 'Remote',               'FULL_TIME', 120000, 155000, 'Design and operate the ML training and serving platform.',    '2026-04-15', 'OPEN'),
  ('HR-2026-01',  'HR Business Partner',        'HR',          'Atlanta, GA',          'FULL_TIME',  80000,  95000, 'Partner with engineering teams on talent strategy.',          '2026-05-01', 'OPEN'),
  ('FIN-2026-01', 'Senior Financial Analyst',   'Finance',     'Atlanta, GA',          'FULL_TIME',  90000, 110000, 'Financial planning and analysis for tech division.',          '2026-03-20', 'FILLED')
ON CONFLICT DO NOTHING;
