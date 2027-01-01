package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * URL rules added with SCRUM-10. Every request here is rejected by the security
 * filter chain before it reaches a controller, so no data is read or changed.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:security-rules;DB_CLOSE_DELAY=-1")
@Transactional
class SecurityRulesTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    /** Audit issue 25: a logged-in user without an account is logged out, so the mock users need one. */
    @BeforeEach
    void createAccounts() {
        for (UserRole role : UserRole.values()) {
            User user = new User();
            user.setEmail(role.name().toLowerCase() + "@test.com");
            user.setPassword("{noop}x");
            user.setFirstName("First");
            user.setLastName("Last");
            user.setRole(role);
            user.setStatus("ACTIVE");
            user.setEmailVerified(true);
            userRepository.save(user);
        }
    }

    @Test
    void submissionDownload_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        mockMvc.perform(get("/courses/1/lectures/1/assignments/1/download"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void submissionList_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        mockMvc.perform(get("/courses/1/lectures/1/assignments"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void savingLectureNotes_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        mockMvc.perform(post("/courses/1/lectures/1/notes").with(csrf()).param("content", "x"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    // SCRUM-37: students reach the lecture and resource forms (an assistant teacher is a student);
    // AssistantTeacherFlowTest checks that everyone else is refused there
    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void choosingAssistantTeachers_shouldBeForbidden_forStudent() throws Exception {
        mockMvc.perform(post("/courses/1/students/1/assistant").with(csrf()).param("assistant", "true"))
                .andExpect(status().isForbidden());
    }

    @Test
    void editingLectures_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        for (String url : new String[]{"/courses/1/lectures/add-lecture", "/courses/1/lectures/1/edit",
                "/courses/1/lectures/1/move", "/courses/1/resources/1/delete", "/courses/1/students/1/assistant"}) {
            mockMvc.perform(post(url).with(csrf()))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));
        }
    }

    @Test
    void managingCourseResources_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        mockMvc.perform(post("/courses/1/resources").with(csrf())
                        .param("title", "x").param("url", "https://example.com"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void resourceRequest_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        mockMvc.perform(post("/courses/1/resource-requests").with(csrf()).param("message", "x"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @WithMockUser(username = "teacher@test.com", roles = "TEACHER")
    void resourceRequest_shouldBeForbidden_forTeacher() throws Exception {
        mockMvc.perform(post("/courses/1/resource-requests").with(csrf()).param("message", "x"))
                .andExpect(status().isForbidden());
    }

    // SCRUM-36
    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void managingResourceRequests_shouldBeForbidden_forStudent() throws Exception {
        mockMvc.perform(post("/courses/1/resource-requests/1/status").with(csrf()).param("status", "RESOLVED"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/courses/1/resource-requests/1/assign").with(csrf()).param("assigneeId", "2"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "teacher@test.com", roles = "TEACHER")
    void answeringResourceRequest_shouldBeForbidden_forTeacher() throws Exception {
        mockMvc.perform(post("/courses/1/resource-requests/1/response").with(csrf()).param("response", "x"))
                .andExpect(status().isForbidden());
    }

    @Test
    void resourceRequestActions_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        for (String action : new String[]{"status", "assign", "response"}) {
            mockMvc.perform(post("/courses/1/resource-requests/1/" + action).with(csrf()))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));
        }
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void lectureApi_shouldBeForbidden_forStudent() throws Exception {
        mockMvc.perform(get("/api/lectures")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/lectures/1")).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/lectures/1")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void courseApiWrites_shouldBeForbidden_forStudent() throws Exception {
        mockMvc.perform(post("/api/courses").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/courses/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/courses/1")).andExpect(status().isForbidden());
    }

    // Audit issue 18
    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void courseStudentsApi_shouldBeForbidden_forStudent() throws Exception {
        mockMvc.perform(get("/api/courses/1/students")).andExpect(status().isForbidden());
    }

    @Test
    void courseStudentsApi_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        mockMvc.perform(get("/api/courses/1/students"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void userApiDelete_shouldBeForbidden_forStudent() throws Exception {
        mockMvc.perform(delete("/api/users/1")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void studentSearch_shouldBeForbidden_forStudent() throws Exception {
        mockMvc.perform(get("/students").param("q", "a")).andExpect(status().isForbidden());
    }

    @Test
    void studentSearch_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        mockMvc.perform(get("/students"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void userApiSearch_shouldBeForbidden_forStudent() throws Exception {
        mockMvc.perform(get("/api/users").param("email", "a")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users/1")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "teacher@test.com", roles = "TEACHER")
    void userApiDelete_shouldBeForbidden_forTeacher() throws Exception {
        mockMvc.perform(delete("/api/users/1")).andExpect(status().isForbidden());
    }

    // --- SCRUM-48: prerequisite courses ---------------------------------------

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void managingPrerequisites_shouldBeForbidden_forStudent() throws Exception {
        mockMvc.perform(post("/courses/1/prerequisites").with(csrf()).param("prerequisiteCourseId", "2"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/courses/1/prerequisites/2/delete").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    void managingPrerequisites_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        mockMvc.perform(post("/courses/1/prerequisites").with(csrf()).param("prerequisiteCourseId", "2"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    // --- SCRUM-16: entrance exam ------------------------------------------------

    @Test
    void entranceExam_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        // GET too: the exam must not fall under the public GET /courses/** rule
        for (String url : new String[]{"/courses/1/exam", "/courses/1/exam/time-left", "/courses/1/exam/manage"}) {
            mockMvc.perform(get(url))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));
            mockMvc.perform(post(url).with(csrf()))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));
        }
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void managingTheEntranceExam_shouldBeForbidden_forStudent() throws Exception {
        // the page shows the correct answers
        mockMvc.perform(get("/courses/1/exam/manage")).andExpect(status().isForbidden());
        mockMvc.perform(post("/courses/1/exam/manage").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(post("/courses/1/exam/manage/questions").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(get("/courses/1/exam/manage/grading")).andExpect(status().isForbidden());
        mockMvc.perform(post("/courses/1/exam/manage/grading/1").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(post("/courses/1/exam/manage/questions/1/delete").with(csrf()))
                .andExpect(status().isForbidden());
    }

    // --- SCRUM-30: student groups --------------------------------------------------

    private static final String[] GROUP_WRITES = {"/courses/1/groups", "/courses/1/groups/members",
            "/courses/1/groups/1/rename", "/courses/1/groups/1/delete"};

    @Test
    void studentGroups_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        // GET too: the page lists the students and must not fall under the public GET /courses/** rule
        mockMvc.perform(get("/courses/1/groups"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
        for (String url : GROUP_WRITES) {
            mockMvc.perform(post(url).with(csrf()))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));
        }
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void studentGroups_shouldBeForbidden_forStudent() throws Exception {
        mockMvc.perform(get("/courses/1/groups")).andExpect(status().isForbidden());
        for (String url : GROUP_WRITES) {
            mockMvc.perform(post(url).with(csrf())).andExpect(status().isForbidden());
        }
    }

    // --- SCRUM-32: tutoring times ---------------------------------------------------

    private static final String[] TUTORING_WRITES = {"/profile/tutoring", "/profile/tutoring/slots",
            "/profile/tutoring/slots/1/delete"};

    @Test
    void teacherPagesAndTutoringTimes_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        for (String url : new String[]{"/teachers/1", "/profile/tutoring"}) {
            mockMvc.perform(get(url))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));
        }
        for (String url : TUTORING_WRITES) {
            mockMvc.perform(post(url).with(csrf()))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));
        }
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void managingTutoringTimes_shouldBeForbidden_forStudent() throws Exception {
        assertTutoringTimesAreForbidden();
    }

    @Test
    @WithMockUser(username = "admin@test.com", roles = "ADMIN")
    void managingTutoringTimes_shouldBeForbidden_forAdmin() throws Exception {
        assertTutoringTimesAreForbidden();
    }

    private void assertTutoringTimesAreForbidden() throws Exception {
        mockMvc.perform(get("/profile/tutoring")).andExpect(status().isForbidden());
        for (String url : TUTORING_WRITES) {
            mockMvc.perform(post(url).with(csrf())).andExpect(status().isForbidden());
        }
    }

    // --- SCRUM-28: attendance tracker ----------------------------------------

    @Test
    void attendance_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        // GET too: the tracker must not fall under the public GET /courses/** rule
        mockMvc.perform(get("/courses/1/lectures/1/attendance"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
        mockMvc.perform(post("/courses/1/lectures/1/attendance").with(csrf()).param("absent", "2"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void attendance_shouldBeForbidden_forStudent() throws Exception {
        mockMvc.perform(get("/courses/1/lectures/1/attendance")).andExpect(status().isForbidden());
        mockMvc.perform(post("/courses/1/lectures/1/attendance").with(csrf()).param("absent", "2"))
                .andExpect(status().isForbidden());
    }

    // --- SCRUM-51 part B -------------------------------------------------------

    @Test
    void courseProgress_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        // GET: must not fall under the public GET /courses/** rule
        mockMvc.perform(get("/courses/1/progress"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void courseProgress_shouldBeForbidden_forStudent() throws Exception {
        mockMvc.perform(get("/courses/1/progress")).andExpect(status().isForbidden());
    }

    @Test
    void markingALectureFinished_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        mockMvc.perform(post("/courses/1/lectures/1/finish").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    // --- SCRUM-44: refer a friend ---------------------------------------------------

    @Test
    void referrals_shouldRedirectAnonymousVisitorToLogin() throws Exception {
        mockMvc.perform(get("/referrals"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
        mockMvc.perform(post("/referrals").with(csrf()).param("friendEmail", "fred@test.com"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void invitationLink_shouldBeOpenToAnonymousVisitors_evenWhenItIsUnknown() throws Exception {
        mockMvc.perform(get("/register").param("ref", "no-such-invitation"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.model()
                        .attributeExists("inviteError"));
    }
}
