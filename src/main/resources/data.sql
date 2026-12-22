-- =============================================================================
-- ResolveFlow - Indian Corporate Seed Data (Idempotent MySQL 8.0 Script)
-- Demo Password for all seeded accounts: Demo@123
-- =============================================================================

-- 1. Users (1 LEAD, 2 AGENTs, 2 EMPLOYEEs)
INSERT IGNORE INTO users (id, full_name, email, password_hash, role, department, active, created_at) VALUES
(1, 'Vikramaditya Rao', 'vikram.rao@nexatech.in', '$2a$10$XeMr3GgYsxNh5V56Vzm61efTgDhcXfKLE7E1C1u8M7T8voqRuZnYC', 'LEAD', 'IT Operations & Governance', TRUE, DATE_SUB(NOW(), INTERVAL 90 DAY)),
(2, 'Ananya Deshmukh', 'ananya.deshmukh@nexatech.in', '$2a$10$XeMr3GgYsxNh5V56Vzm61efTgDhcXfKLE7E1C1u8M7T8voqRuZnYC', 'AGENT', 'Infrastructure & Network Support', TRUE, DATE_SUB(NOW(), INTERVAL 75 DAY)),
(3, 'Rohan Kulkarni', 'rohan.kulkarni@nexatech.in', '$2a$10$XeMr3GgYsxNh5V56Vzm61efTgDhcXfKLE7E1C1u8M7T8voqRuZnYC', 'AGENT', 'Endpoint & Application Support', TRUE, DATE_SUB(NOW(), INTERVAL 60 DAY)),
(4, 'Priya Sharma', 'priya.sharma@nexatech.in', '$2a$10$XeMr3GgYsxNh5V56Vzm61efTgDhcXfKLE7E1C1u8M7T8voqRuZnYC', 'EMPLOYEE', 'Product Engineering (Bengaluru)', TRUE, DATE_SUB(NOW(), INTERVAL 45 DAY)),
(5, 'Karthik Iyer', 'karthik.iyer@nexatech.in', '$2a$10$XeMr3GgYsxNh5V56Vzm61efTgDhcXfKLE7E1C1u8M7T8voqRuZnYC', 'EMPLOYEE', 'Finance & Compliance (Mumbai)', TRUE, DATE_SUB(NOW(), INTERVAL 30 DAY));

-- 2. Categories (4 Core IT Categories)
INSERT IGNORE INTO categories (id, name) VALUES
(1, 'Network & VPN'),
(2, 'Hardware & Laptop'),
(3, 'Software & Access'),
(4, 'Portal & Login Issues');

-- 3. SLA Policies (Response & Resolution minutes)
INSERT IGNORE INTO sla_policies (id, priority, response_time_minutes, resolution_time_minutes) VALUES
(1, 'CRITICAL', 15, 60),
(2, 'HIGH', 60, 240),
(3, 'MEDIUM', 240, 1440),
(4, 'LOW', 480, 4320);

-- 4. Realistic Sample Tickets (5 incidents across Bengaluru/Mumbai/Pune offices)
INSERT IGNORE INTO tickets (
    id, ticket_code, title, description, priority, status,
    category_id, requester_id, assignee_id,
    sla_due_at, paused_at, total_paused_minutes,
    is_escalated, escalation_reason, escalated_at,
    created_at, resolved_at
) VALUES
(
    1, 'INC-1001',
    'Bengaluru GlobalProtect VPN Gateway Timeout for Prod Deploy Squad',
    'Unable to establish GlobalProtect tunnel to BLR-DC2 gateway since 09:15 IST. Affecting 6 backend engineers during release window; receiving TLS handshake timeout.',
    'CRITICAL', 'IN_PROGRESS',
    1, 4, 2,
    DATE_ADD(NOW(), INTERVAL 8 MINUTE), NULL, 0,
    FALSE, NULL, NULL,
    DATE_SUB(NOW(), INTERVAL 52 MINUTE), NULL
),
(
    2, 'INC-1002',
    'SAP S/4HANA Cost Center Approval Role Missing After Q3 Transfer',
    'Post-transfer from Pune Finance to Mumbai HQ, my SAP Fiori approval tile shows authorization error SU53 for cost center MH-FIN-402.',
    'HIGH', 'PENDING_USER',
    3, 5, 3,
    DATE_ADD(NOW(), INTERVAL 175 MINUTE), DATE_SUB(NOW(), INTERVAL 25 MINUTE), 0,
    FALSE, NULL, NULL,
    DATE_SUB(NOW(), INTERVAL 65 MINUTE), NULL
),
(
    3, 'INC-1003',
    'MacBook Pro M3 Thunderbolt Port Not Detecting Dual Dell Displays',
    'Left-side USB-C ports stopped outputting DisplayPort signal after macOS Sequoia security patch. Right-side port works intermittently.',
    'MEDIUM', 'OPEN',
    2, 4, 2,
    DATE_ADD(NOW(), INTERVAL 1380 MINUTE), NULL, 0,
    FALSE, NULL, NULL,
    DATE_SUB(NOW(), INTERVAL 60 MINUTE), NULL
),
(
    4, 'INC-1004',
    'Okta MFA Push Notification Failing on Zoho People Payroll Portal',
    'Monthly payroll verification blocked because Okta Verify push fails with Error 403-SSO on Zoho People India tenant.',
    'HIGH', 'IN_PROGRESS',
    4, 5, 3,
    DATE_SUB(NOW(), INTERVAL 35 MINUTE), NULL, 10,
    TRUE, 'Automatic escalation: SLA resolution deadline breached during payroll cycle', DATE_SUB(NOW(), INTERVAL 34 MINUTE),
    DATE_SUB(NOW(), INTERVAL 285 MINUTE), NULL
),
(
    5, 'INC-1005',
    'IntelliJ IDEA Ultimate License Renewal for FY26 Engineering Pod',
    'Current JetBrains corporate floating license expires this Friday. Need allocation from NexaTech FY26 license pool.',
    'LOW', 'RESOLVED',
    3, 4, 3,
    DATE_ADD(NOW(), INTERVAL 3600 MINUTE), NULL, 0,
    FALSE, NULL, NULL,
    DATE_SUB(NOW(), INTERVAL 12 HOUR), DATE_SUB(NOW(), INTERVAL 2 HOUR)
);

-- 5. Ticket Comments (Public replies + Internal Staff Notes)
INSERT IGNORE INTO ticket_comments (id, ticket_id, author_id, content, is_internal_note, created_at) VALUES
(1, 1, 2, 'Investigating BLR-DC2 Palo Alto firewall logs now. Observing elevated packet drops on ISP-2 uplink.', FALSE, DATE_SUB(NOW(), INTERVAL 40 MINUTE)),
(2, 1, 2, 'Internal note: Escalating ISP-2 BGP flap check to Tata Comm NOC if primary failover does not stabilize in 5 mins.', TRUE, DATE_SUB(NOW(), INTERVAL 20 MINUTE)),
(3, 2, 3, 'Hi Karthik, please attach a screenshot of your SAP SU53 authorization dump and confirm your new reporting manager email.', FALSE, DATE_SUB(NOW(), INTERVAL 25 MINUTE)),
(4, 4, 3, 'Internal note: Okta SAML certificate rotation on Zoho People tenant appears stale. Coordinating with IAM Lead.', TRUE, DATE_SUB(NOW(), INTERVAL 30 MINUTE)),
(5, 5, 3, 'License seat #NT-JB-204 assigned to priya.sharma@nexatech.in. Please restart IntelliJ to activate.', FALSE, DATE_SUB(NOW(), INTERVAL 2 HOUR));

-- 6. Immutable Ticket Audit Logs
INSERT IGNORE INTO ticket_audit_logs (id, ticket_id, actor_id, action_type, old_value, new_value, created_at) VALUES
(1, 1, 4, 'TICKET_CREATED', NULL, 'INC-1001 [CRITICAL]', DATE_SUB(NOW(), INTERVAL 52 MINUTE)),
(2, 1, NULL, 'AUTO_ASSIGNED', 'UNASSIGNED', 'Ananya Deshmukh', DATE_SUB(NOW(), INTERVAL 52 MINUTE)),
(3, 1, 2, 'STATUS_CHANGED', 'OPEN', 'IN_PROGRESS', DATE_SUB(NOW(), INTERVAL 42 MINUTE)),
(4, 2, 5, 'TICKET_CREATED', NULL, 'INC-1002 [HIGH]', DATE_SUB(NOW(), INTERVAL 65 MINUTE)),
(5, 2, NULL, 'AUTO_ASSIGNED', 'UNASSIGNED', 'Rohan Kulkarni', DATE_SUB(NOW(), INTERVAL 65 MINUTE)),
(6, 2, 3, 'STATUS_CHANGED', 'OPEN', 'IN_PROGRESS', DATE_SUB(NOW(), INTERVAL 50 MINUTE)),
(7, 2, 3, 'STATUS_CHANGED', 'IN_PROGRESS', 'PENDING_USER', DATE_SUB(NOW(), INTERVAL 25 MINUTE)),
(8, 2, 3, 'SLA_PAUSED', 'ACTIVE', 'Paused awaiting requester details', DATE_SUB(NOW(), INTERVAL 25 MINUTE)),
(9, 3, 4, 'TICKET_CREATED', NULL, 'INC-1003 [MEDIUM]', DATE_SUB(NOW(), INTERVAL 60 MINUTE)),
(10, 3, NULL, 'AUTO_ASSIGNED', 'UNASSIGNED', 'Ananya Deshmukh', DATE_SUB(NOW(), INTERVAL 60 MINUTE)),
(11, 4, 5, 'TICKET_CREATED', NULL, 'INC-1004 [HIGH]', DATE_SUB(NOW(), INTERVAL 285 MINUTE)),
(12, 4, NULL, 'AUTO_ASSIGNED', 'UNASSIGNED', 'Rohan Kulkarni', DATE_SUB(NOW(), INTERVAL 285 MINUTE)),
(13, 4, NULL, 'SYSTEM_AUTO_ESCALATION', 'NOT_ESCALATED', 'Automatic escalation: SLA resolution deadline breached during payroll cycle', DATE_SUB(NOW(), INTERVAL 34 MINUTE)),
(14, 5, 4, 'TICKET_CREATED', NULL, 'INC-1005 [LOW]', DATE_SUB(NOW(), INTERVAL 12 HOUR)),
(15, 5, 3, 'STATUS_CHANGED', 'IN_PROGRESS', 'RESOLVED', DATE_SUB(NOW(), INTERVAL 2 HOUR));
