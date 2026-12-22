package com.resolveflow.helpdesk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resolveflow.helpdesk.entity.Category;
import com.resolveflow.helpdesk.entity.Priority;
import com.resolveflow.helpdesk.entity.Role;
import com.resolveflow.helpdesk.entity.SlaPolicy;
import com.resolveflow.helpdesk.entity.Ticket;
import com.resolveflow.helpdesk.entity.TicketStatus;
import com.resolveflow.helpdesk.entity.User;
import com.resolveflow.helpdesk.repository.CategoryRepository;
import com.resolveflow.helpdesk.repository.SlaPolicyRepository;
import com.resolveflow.helpdesk.repository.TicketAuditLogRepository;
import com.resolveflow.helpdesk.repository.TicketCommentRepository;
import com.resolveflow.helpdesk.repository.TicketRepository;
import com.resolveflow.helpdesk.repository.UserRepository;
import com.resolveflow.helpdesk.scheduler.SlaEscalationScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SlaHelpdeskIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private SlaPolicyRepository slaPolicyRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private TicketCommentRepository commentRepository;

    @Autowired
    private TicketAuditLogRepository auditLogRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SlaEscalationScheduler escalationScheduler;

    private User lead;
    private User agentOne;
    private User agentTwo;
    private User employee;
    private Category networkCategory;

    @BeforeEach
    void setUp() {
        auditLogRepository.deleteAll();
        commentRepository.deleteAll();
        ticketRepository.deleteAll();
        slaPolicyRepository.deleteAll();
        categoryRepository.deleteAll();
        userRepository.deleteAll();

        String hash = passwordEncoder.encode("Demo@123");
        lead = userRepository.save(User.builder()
                .fullName("Vikramaditya Rao")
                .email("vikram.rao@nexatech.in")
                .passwordHash(hash)
                .role(Role.LEAD)
                .department("IT Ops")
                .active(true)
                .build());
        agentOne = userRepository.save(User.builder()
                .fullName("Ananya Deshmukh")
                .email("ananya.deshmukh@nexatech.in")
                .passwordHash(hash)
                .role(Role.AGENT)
                .department("Network Support")
                .active(true)
                .build());
        agentTwo = userRepository.save(User.builder()
                .fullName("Rohan Kulkarni")
                .email("rohan.kulkarni@nexatech.in")
                .passwordHash(hash)
                .role(Role.AGENT)
                .department("App Support")
                .active(true)
                .build());
        employee = userRepository.save(User.builder()
                .fullName("Priya Sharma")
                .email("priya.sharma@nexatech.in")
                .passwordHash(hash)
                .role(Role.EMPLOYEE)
                .department("Engineering")
                .active(true)
                .build());

        networkCategory = categoryRepository.save(Category.builder().name("Network & VPN").build());
        slaPolicyRepository.save(SlaPolicy.builder().priority(Priority.CRITICAL).responseTimeMinutes(15).resolutionTimeMinutes(60).build());
        slaPolicyRepository.save(SlaPolicy.builder().priority(Priority.HIGH).responseTimeMinutes(60).resolutionTimeMinutes(240).build());
        slaPolicyRepository.save(SlaPolicy.builder().priority(Priority.MEDIUM).responseTimeMinutes(240).resolutionTimeMinutes(1440).build());
        slaPolicyRepository.save(SlaPolicy.builder().priority(Priority.LOW).responseTimeMinutes(480).resolutionTimeMinutes(4320).build());
    }

    @Test
    void leastBusyAssignmentAndSlaPauseResumeOnEmployeeReply() throws Exception {
        String empToken = login("priya.sharma@nexatech.in", "Demo@123");
        String agentOneToken = login("ananya.deshmukh@nexatech.in", "Demo@123");

        // Ticket 1 goes to agentOne (tie broken by lowest ID)
        String body1 = """
                {
                  "title": "VPN gateway failing in Bengaluru",
                  "description": "GlobalProtect gateway returns TLS handshake timeout.",
                  "priority": "CRITICAL",
                  "categoryId": %d
                }
                """.formatted(networkCategory.getId());

        MvcResult res1 = mockMvc.perform(post("/api/tickets")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body1))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assigneeId").value(agentOne.getId()))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn();

        long ticket1Id = objectMapper.readTree(res1.getResponse().getContentAsString()).get("id").asLong();

        // Ticket 2 goes to agentTwo (least-busy: 0 active vs 1 active)
        mockMvc.perform(post("/api/tickets")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body1.replace("CRITICAL", "HIGH")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assigneeId").value(agentTwo.getId()));

        // Invalid transition OPEN -> RESOLVED must fail
        mockMvc.perform(patch("/api/tickets/" + ticket1Id + "/status")
                        .header("Authorization", "Bearer " + agentOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isBadRequest());

        // OPEN -> IN_PROGRESS -> PENDING_USER
        mockMvc.perform(patch("/api/tickets/" + ticket1Id + "/status")
                        .header("Authorization", "Bearer " + agentOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        mockMvc.perform(patch("/api/tickets/" + ticket1Id + "/status")
                        .header("Authorization", "Bearer " + agentOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PENDING_USER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_USER"))
                .andExpect(jsonPath("$.pausedAt").isNotEmpty());

        // Simulate 20 minutes paused in DB, then employee posts reply -> auto-resumes SLA!
        Ticket t1 = ticketRepository.findById(ticket1Id).orElseThrow();
        LocalDateTime originalDue = t1.getSlaDueAt();
        t1.setPausedAt(LocalDateTime.now().minusMinutes(20));
        ticketRepository.saveAndFlush(t1);

        // Agent posts internal note (must be hidden from employee)
        mockMvc.perform(post("/api/tickets/" + ticket1Id + "/comments")
                        .header("Authorization", "Bearer " + agentOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Internal diagnostic: checking firewall\",\"isInternalNote\":true}"))
                .andExpect(status().isCreated());

        // Employee cannot post internal note
        mockMvc.perform(post("/api/tickets/" + ticket1Id + "/comments")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Trying internal\",\"isInternalNote\":true}"))
                .andExpect(status().isForbidden());

        // Employee posts public reply -> auto-transitions PENDING_USER -> IN_PROGRESS and shifts slaDueAt
        mockMvc.perform(post("/api/tickets/" + ticket1Id + "/comments")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Attached VPN logs as requested\",\"isInternalNote\":false}"))
                .andExpect(status().isCreated());

        Ticket resumed = ticketRepository.findById(ticket1Id).orElseThrow();
        assertThat(resumed.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(resumed.getPausedAt()).isNull();
        assertThat(resumed.getTotalPausedMinutes()).isGreaterThanOrEqualTo(19L);
        assertThat(resumed.getSlaDueAt()).isAfter(originalDue.plusMinutes(19));

        // Employee ticket detail hides internal note
        MvcResult detailRes = mockMvc.perform(get("/api/tickets/" + ticket1Id)
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode detailJson = objectMapper.readTree(detailRes.getResponse().getContentAsString());
        assertThat(detailJson.get("comments").size()).isEqualTo(1);
        assertThat(detailJson.get("comments").get(0).get("content").asText()).contains("Attached VPN logs");
    }

    @Test
    void schedulerEscalatesOnlyUnpausedBreachedTicketsAndLeadCanReassignAndEditPolicies() throws Exception {
        Ticket activeBreached = ticketRepository.save(Ticket.builder()
                .ticketCode("INC-2001")
                .title("Breached active incident")
                .description("Active incident past SLA deadline")
                .priority(Priority.CRITICAL)
                .status(TicketStatus.IN_PROGRESS)
                .category(networkCategory)
                .requester(employee)
                .assignee(agentOne)
                .slaDueAt(LocalDateTime.now().minusMinutes(5))
                .totalPausedMinutes(0L)
                .isEscalated(false)
                .build());

        Ticket pausedPastDue = ticketRepository.save(Ticket.builder()
                .ticketCode("INC-2002")
                .title("Paused ticket past nominal due")
                .description("Waiting on user so scheduler must NOT escalate")
                .priority(Priority.HIGH)
                .status(TicketStatus.PENDING_USER)
                .category(networkCategory)
                .requester(employee)
                .assignee(agentOne)
                .slaDueAt(LocalDateTime.now().minusMinutes(5))
                .pausedAt(LocalDateTime.now().minusMinutes(10))
                .totalPausedMinutes(0L)
                .isEscalated(false)
                .build());

        int escalatedCount = escalationScheduler.escalateBreachedTickets();
        assertThat(escalatedCount).isEqualTo(1);

        assertThat(ticketRepository.findById(activeBreached.getId()).orElseThrow().getIsEscalated()).isTrue();
        assertThat(ticketRepository.findById(pausedPastDue.getId()).orElseThrow().getIsEscalated()).isFalse();

        // Lead reassigns ticket and updates SLA policy; Agent cannot update SLA policy
        String leadToken = login("vikram.rao@nexatech.in", "Demo@123");
        String agentToken = login("ananya.deshmukh@nexatech.in", "Demo@123");

        mockMvc.perform(patch("/api/tickets/" + activeBreached.getId() + "/assign")
                        .header("Authorization", "Bearer " + leadToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assigneeId\":" + agentTwo.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigneeId").value(agentTwo.getId()));

        mockMvc.perform(put("/api/sla-policies/CRITICAL")
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"responseTimeMinutes\":10,\"resolutionTimeMinutes\":45}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/sla-policies/CRITICAL")
                        .header("Authorization", "Bearer " + leadToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"responseTimeMinutes\":10,\"resolutionTimeMinutes\":45}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolutionTimeMinutes").value(45));
    }

    @Test
    void registrationManualEscalationEmployeeReopenCloseAndDashboardSummary() throws Exception {
        // Verify seeded data.sql BCrypt hash matches Demo@123
        assertThat(passwordEncoder.matches(
                "Demo@123",
                "$2a$10$XeMr3GgYsxNh5V56Vzm61efTgDhcXfKLE7E1C1u8M7T8voqRuZnYC"
        )).isTrue();

        // Register a new employee and check /api/auth/me
        MvcResult regRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Meera Nair",
                                  "email": "meera.nair@nexatech.in",
                                  "password": "Password@123",
                                  "department": "Data Platform"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("EMPLOYEE"))
                .andReturn();
        String newEmpToken = objectMapper.readTree(regRes.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + newEmpToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("meera.nair@nexatech.in"));

        // New employee raises a ticket -> assigned to agentOne
        MvcResult ticketRes = mockMvc.perform(post("/api/tickets")
                        .header("Authorization", "Bearer " + newEmpToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Snowflake SSO token refresh failing",
                                  "description": "Receiving SAML assertion expired error on BI dashboard.",
                                  "priority": "HIGH",
                                  "categoryId": %d
                                }
                                """.formatted(networkCategory.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long ticketId = objectMapper.readTree(ticketRes.getResponse().getContentAsString()).get("id").asLong();

        String agentOneToken = login("ananya.deshmukh@nexatech.in", "Demo@123");
        String leadToken = login("vikram.rao@nexatech.in", "Demo@123");

        // Agent starts work and manually escalates to Lead
        mockMvc.perform(patch("/api/tickets/" + ticketId + "/status")
                        .header("Authorization", "Bearer " + agentOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/tickets/" + ticketId + "/escalate")
                        .header("Authorization", "Bearer " + agentOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Requires Okta IdP admin certificate rotation\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isEscalated").value(true));

        // Agent marks ticket RESOLVED
        mockMvc.perform(patch("/api/tickets/" + ticketId + "/status")
                        .header("Authorization", "Bearer " + agentOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolvedAt").isNotEmpty());

        // Employee reopens then agent re-resolves then employee closes
        mockMvc.perform(patch("/api/tickets/" + ticketId + "/status")
                        .header("Authorization", "Bearer " + newEmpToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolvedAt").isEmpty());

        mockMvc.perform(patch("/api/tickets/" + ticketId + "/status")
                        .header("Authorization", "Bearer " + agentOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/tickets/" + ticketId + "/status")
                        .header("Authorization", "Bearer " + newEmpToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        // Lead checks dashboard summary
        mockMvc.perform(get("/api/dashboard/summary")
                        .header("Authorization", "Bearer " + leadToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.closedCount").value(1))
                .andExpect(jsonPath("$.agentWorkloads.length()").value(2));
    }

    @Test
    void agentAndLeadCanCreateAccountsViaRegisterAndLeadUserManagement() throws Exception {
        // Self-registration as AGENT and LEAD on /api/auth/register
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Siddharth Nair",
                                  "email": "siddharth.nair@nexatech.in",
                                  "password": "Password@123",
                                  "department": "Cloud Support",
                                  "role": "AGENT"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("AGENT"));

        MvcResult regLead = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Kavita Krishnan",
                                  "email": "kavita.krishnan@nexatech.in",
                                  "password": "Password@123",
                                  "department": "IT Governance",
                                  "role": "LEAD"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("LEAD"))
                .andReturn();
        String newLeadToken = objectMapper.readTree(regLead.getResponse().getContentAsString()).get("token").asText();

        // Lead creates an AGENT via /api/users and toggles active status
        MvcResult createdUser = mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + newLeadToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Arjun Mehta",
                                  "email": "arjun.mehta@nexatech.in",
                                  "password": "Password@123",
                                  "department": "IAM Support",
                                  "role": "AGENT"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("AGENT"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();
        long arjunId = objectMapper.readTree(createdUser.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(patch("/api/users/" + arjunId + "/active")
                        .header("Authorization", "Bearer " + newLeadToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        // Employee cannot access Lead user management
        String empToken = login("priya.sharma@nexatech.in", "Demo@123");
        mockMvc.perform(get("/api/users")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }
}
