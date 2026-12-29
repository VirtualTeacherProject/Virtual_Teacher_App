package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Model.*;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.TutoringSlotRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.TutoringService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** SCRUM-32: teacher pages and tutoring times with security, services and an in-memory database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:tutoring;DB_CLOSE_DELAY=-1")
@Transactional
class TutoringFlowTest {

    private static final String TUTORING = "/profile/tutoring";

    @Autowired private MockMvc mockMvc;
    @Autowired private EntityManager em;
    @Autowired private TutoringSlotRepository slotRepository;
    @Autowired private TutoringService tutoringService;

    private User tina;
    private User eve;
    private User anna;
    private Long courseId;

    @BeforeEach
    void setUp() {
        tina = person("Tina", UserRole.TEACHER);
        eve = person("Eve", UserRole.TEACHER);
        anna = person("Anna", UserRole.STUDENT);
        Course course = new Course();
        course.setTitle("Java");
        course.setTopic("Programming");
        course.setStatus("PUBLISHED");
        course.setTeacher(tina);
        em.persist(course);
        courseId = course.getCourseId();
        flushAndClear();
    }

    private User person(String name, UserRole role) {
        User user = new User();
        user.setEmail(name.toLowerCase() + "@test.com");
        user.setPassword("{noop}x");
        user.setFirstName(name);
        user.setLastName("Test");
        user.setRole(role);
        user.setStatus("ACTIVE");
        user.setTeacherApproved(role == UserRole.TEACHER);
        user.setEmailVerified(true);
        em.persist(user);
        return user;
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    private static RequestPostProcessor as(String name, String role) {
        return user(name + "@test.com").roles(role);
    }

    private ResultActions addSlot(String day, String start, String end) throws Exception {
        ResultActions result = mockMvc.perform(post(TUTORING + "/slots").with(as("tina", "TEACHER")).with(csrf())
                        .param("day", day).param("start", start).param("end", end))
                .andExpect(redirectedUrl(TUTORING));
        flushAndClear();
        return result;
    }

    private ResultActions annaOpensTinasPage() throws Exception {
        return mockMvc.perform(get("/teachers/" + tina.getUserId()).with(as("anna", "STUDENT")));
    }

    @Test
    void aStudentSeesTheTimes_onlyWhileTutoringIsOn() throws Exception {
        addSlot("FRIDAY", "09:00", "10:30").andExpect(flash().attribute("msg", "Time added."));
        addSlot("MONDAY", "14:00", "16:00");

        annaOpensTinasPage()
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tina Test")))
                .andExpect(content().string(containsString("tutoring-off")))
                .andExpect(content().string(not(containsString("14:00"))));

        mockMvc.perform(post(TUTORING).with(as("tina", "TEACHER")).with(csrf()).param("enabled", "true"))
                .andExpect(redirectedUrl(TUTORING));
        flushAndClear();

        String page = annaOpensTinasPage()
                .andExpect(content().string(containsString("14:00 – 16:00")))
                .andExpect(content().string(containsString("09:00 – 10:30")))
                .andExpect(content().string(not(containsString("tina@test.com"))))
                .andExpect(content().string(not(containsString("edit-tutoring"))))
                .andReturn().getResponse().getContentAsString();
        assertThat(page.indexOf("Monday")).isPositive().isLessThan(page.indexOf("Friday"));

        mockMvc.perform(post(TUTORING).with(as("tina", "TEACHER")).with(csrf()).param("enabled", "false"));
        flushAndClear();
        annaOpensTinasPage().andExpect(content().string(not(containsString("14:00"))));
        assertThat(slotRepository.count()).isEqualTo(2);   // hidden, not deleted
    }

    @Test
    void theTeacherManagesTheirTimes() throws Exception {
        mockMvc.perform(get(TUTORING).with(as("tina", "TEACHER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("no-slots")))
                .andExpect(content().string(containsString("value=\"SUNDAY\"")))
                .andExpect(content().string(containsString("name=\"enabled\" value=\"true\"")));

        addSlot("MONDAY", "14:00", "16:00");
        Long slotId = slotRepository.findAll().get(0).getSlotId();
        mockMvc.perform(get(TUTORING).with(as("tina", "TEACHER")))
                .andExpect(content().string(containsString("14:00 – 16:00")))
                .andExpect(content().string(containsString("/slots/" + slotId + "/delete")));

        String delete = TUTORING + "/slots/" + slotId + "/delete";
        mockMvc.perform(post(delete).with(as("tina", "TEACHER")).with(csrf()))
                .andExpect(flash().attribute("msg", "Time removed."));
        flushAndClear();
        assertThat(slotRepository.count()).isZero();
        mockMvc.perform(post(delete).with(as("tina", "TEACHER")).with(csrf()))
                .andExpect(redirectedUrl(TUTORING))
                .andExpect(flash().attributeExists("error"));
    }

    @Test
    void refusedTimes_shouldShowTheReason() throws Exception {
        addSlot("MONDAY", "10:00", "12:00");

        addSlot("MONDAY", "11:00", "13:00").andExpect(flash().attribute("error", containsString("overlaps")));
        addSlot("MONDAY", "15:00", "14:00").andExpect(flash().attribute("error", containsString("after")));
        for (String[] unreadable : new String[][]{{"", "", ""}, {"SOMEDAY", "15:00", "16:00"}, {"MONDAY", "3pm", "16:00"}}) {
            addSlot(unreadable[0], unreadable[1], unreadable[2])
                    .andExpect(flash().attribute("error", containsString("choose a day")));
        }
        mockMvc.perform(post(TUTORING + "/slots").with(as("tina", "TEACHER")).with(csrf()))
                .andExpect(flash().attribute("error", containsString("choose a day")));

        assertThat(slotRepository.count()).isEqualTo(1);
    }

    @Test
    void aTeacher_shouldNotRemoveAnotherTeachersTime() throws Exception {
        Long slotId = tutoringService.addSlot("tina@test.com", DayOfWeek.MONDAY,
                LocalTime.of(10, 0), LocalTime.of(11, 0)).getSlotId();
        flushAndClear();

        mockMvc.perform(post(TUTORING + "/slots/" + slotId + "/delete").with(as("eve", "TEACHER")).with(csrf()))
                .andExpect(flash().attributeExists("error"));

        flushAndClear();
        assertThat(slotRepository.count()).isEqualTo(1);
    }

    @Test
    void anUnapprovedTeacher_shouldHaveNoPageAndManageNoTimes() throws Exception {
        em.find(User.class, eve.getUserId()).setTeacherApproved(false);
        flushAndClear();

        mockMvc.perform(get("/teachers/" + eve.getUserId()).with(as("anna", "STUDENT")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(TUTORING).with(as("eve", "TEACHER"))).andExpect(redirectedUrl("/courses"));
        mockMvc.perform(post(TUTORING).with(as("eve", "TEACHER")).with(csrf()).param("enabled", "true"))
                .andExpect(redirectedUrl("/courses"));
        mockMvc.perform(post(TUTORING + "/slots").with(as("eve", "TEACHER")).with(csrf())
                        .param("day", "MONDAY").param("start", "10:00").param("end", "11:00"))
                .andExpect(redirectedUrl("/courses"));

        flushAndClear();
        assertThat(slotRepository.count()).isZero();
        assertThat(em.find(User.class, eve.getUserId()).isTutoringEnabled()).isFalse();
    }

    @Test
    void studentsAndUnknownIds_shouldHaveNoTeacherPage() throws Exception {
        for (Long id : new Long[]{anna.getUserId(), 999999L}) {
            mockMvc.perform(get("/teachers/" + id).with(as("anna", "STUDENT"))).andExpect(status().isNotFound());
        }
    }

    @Test
    void theCoursePage_shouldLinkToTheTeacher_forLoggedInUsersOnly() throws Exception {
        String link = "href=\"/teachers/" + tina.getUserId() + "\"";
        mockMvc.perform(get("/courses/" + courseId).with(as("anna", "STUDENT")))
                .andExpect(content().string(containsString(link)));
        mockMvc.perform(get("/courses/" + courseId))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tina Test")))
                .andExpect(content().string(not(containsString("teacher-profile-link"))));

        em.find(User.class, tina.getUserId()).setStatus("PASSIVE");   // no page any more
        flushAndClear();
        mockMvc.perform(get("/courses/" + courseId).with(as("anna", "STUDENT")))
                .andExpect(content().string(containsString("Tina Test")))
                .andExpect(content().string(not(containsString("teacher-profile-link"))));
    }

    @Test
    void theOwnProfile_shouldLinkToTheTutoringTimes_forTeachersOnly() throws Exception {
        mockMvc.perform(get("/profile").with(as("tina", "TEACHER")))
                .andExpect(content().string(containsString("href=\"" + TUTORING + "\"")))
                .andExpect(content().string(containsString("/teachers/" + tina.getUserId())));
        mockMvc.perform(get("/profile").with(as("anna", "STUDENT")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("tutoring-link"))));
        mockMvc.perform(get("/teachers/" + tina.getUserId()).with(as("tina", "TEACHER")))
                .andExpect(content().string(containsString("edit-tutoring")));
    }
}
