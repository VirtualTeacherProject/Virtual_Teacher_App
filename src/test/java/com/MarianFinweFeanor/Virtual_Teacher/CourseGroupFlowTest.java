package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Model.*;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.EnrollmentRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseGroupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** SCRUM-30: the groups pages with security, services and an in-memory database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:course-groups;DB_CLOSE_DELAY=-1")
@Transactional
class CourseGroupFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private EntityManager em;
    @Autowired private EnrollmentRepository enrollmentRepository;
    @Autowired private CourseGroupService groupService;

    private Long courseId;
    private Long anna;
    private Long boris;

    @BeforeEach
    void setUp() {
        User tina = person("Tina", UserRole.TEACHER);
        person("Eve", UserRole.TEACHER);
        Course course = new Course();
        course.setTitle("Java");
        course.setTopic("Programming");
        course.setStatus("PUBLISHED");
        course.setTeacher(tina);
        em.persist(course);
        courseId = course.getCourseId();
        anna = enroll(person("Anna", UserRole.STUDENT), course);
        boris = enroll(person("Boris", UserRole.STUDENT), course);
        enroll(person("Clara", UserRole.STUDENT), course);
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

    private Long enroll(User student, Course course) {
        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(student);
        enrollment.setCourse(course);
        em.persist(enrollment);
        return enrollment.getEnrollmentId();
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    private static RequestPostProcessor as(String name, String role) {
        return user(name + "@test.com").roles(role);
    }

    private String url() {
        return "/courses/" + courseId + "/groups";
    }

    private Long createGroup(String name) {
        Long id = groupService.createGroup(courseId, "tina@test.com", name).getGroupId();
        flushAndClear();
        return id;
    }

    private CourseGroup groupOf(Long enrollmentId) {
        flushAndClear();
        return enrollmentRepository.findById(enrollmentId).orElseThrow().getCourseGroup();
    }

    @Test
    void theTeacherCreatesAGroupAndAssignsStudents_whoSeeEachOther() throws Exception {
        mockMvc.perform(post(url()).with(as("tina", "TEACHER")).with(csrf()).param("name", "Lab 1"))
                .andExpect(redirectedUrl(url()))
                .andExpect(flash().attribute("msg", "Group Lab 1 created."));
        Long groupId = groupService.getGroups(courseId, "tina@test.com").get(0).getGroupId();

        mockMvc.perform(post(url() + "/members").with(as("tina", "TEACHER")).with(csrf())
                        .param("enrollment_" + anna, groupId.toString())
                        .param("enrollment_" + boris, groupId.toString()))
                .andExpect(flash().attribute("msg", "2 students changed group."));
        flushAndClear();

        mockMvc.perform(get(url()).with(as("tina", "TEACHER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("2 students")))
                .andExpect(content().string(containsString("clara@test.com")))
                .andExpect(content().string(containsString("selected=\"selected\"")));

        mockMvc.perform(get("/courses/" + courseId).with(as("anna", "STUDENT")))
                .andExpect(content().string(containsString("id=\"own-group\"")))
                .andExpect(content().string(containsString("Lab 1")))
                .andExpect(content().string(containsString("Boris Test")))
                .andExpect(content().string(not(containsString("boris@test.com"))))
                .andExpect(content().string(not(containsString("Clara Test"))))
                .andExpect(content().string(not(containsString("course-groups-link"))));
        mockMvc.perform(get("/courses/" + courseId).with(as("clara", "STUDENT")))
                .andExpect(content().string(not(containsString("own-group"))))
                .andExpect(content().string(not(containsString("Boris Test"))));
        mockMvc.perform(get("/courses/" + courseId))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("own-group"))));
    }

    @Test
    void aStudentIsMoved_andLeavesTheGroup() throws Exception {
        Long first = createGroup("A");
        Long second = createGroup("B");
        for (Long target : new Long[]{first, second}) {
            mockMvc.perform(post(url() + "/members").with(as("tina", "TEACHER")).with(csrf())
                    .param("enrollment_" + anna, target.toString()));
            assertThat(groupOf(anna).getGroupId()).isEqualTo(target);
        }
        mockMvc.perform(post(url() + "/members").with(as("tina", "TEACHER")).with(csrf())
                        .param("enrollment_" + anna, ""))
                .andExpect(flash().attribute("msg", "1 student changed group."));
        assertThat(groupOf(anna)).isNull();
        mockMvc.perform(post(url() + "/members").with(as("tina", "TEACHER")).with(csrf()))
                .andExpect(flash().attribute("msg", "Nothing changed."));
    }

    @Test
    void renamingAndDeletingAGroup_shouldKeepTheEnrolments() throws Exception {
        Long groupId = createGroup("A");
        mockMvc.perform(post(url() + "/members").with(as("tina", "TEACHER")).with(csrf())
                .param("enrollment_" + anna, groupId.toString()));

        mockMvc.perform(post(url() + "/" + groupId + "/rename").with(as("tina", "TEACHER")).with(csrf())
                .param("name", "Z")).andExpect(flash().attribute("msg", "Group renamed to Z."));
        assertThat(groupOf(anna).getName()).isEqualTo("Z");

        mockMvc.perform(post(url() + "/" + groupId + "/delete").with(as("tina", "TEACHER")).with(csrf()))
                .andExpect(flash().attributeExists("msg"));
        assertThat(groupOf(anna)).isNull();
        assertThat(groupService.getGroups(courseId, "tina@test.com")).isEmpty();
    }

    @Test
    void refusedChanges_shouldShowTheReason() throws Exception {
        createGroup("A");
        for (String name : new String[]{"a", " "}) {
            mockMvc.perform(post(url()).with(as("tina", "TEACHER")).with(csrf()).param("name", name))
                    .andExpect(redirectedUrl(url()))
                    .andExpect(flash().attributeExists("error"));
        }
        for (String group : new String[]{"999999", "x"}) {   // a deleted group, and not a number
            mockMvc.perform(post(url() + "/members").with(as("tina", "TEACHER")).with(csrf())
                            .param("enrollment_" + anna, group))
                    .andExpect(flash().attributeExists("error"));
        }
        assertThat(groupOf(anna)).isNull();
    }

    @Test
    void anotherTeacher_shouldNotSeeOrChangeTheGroups() throws Exception {
        mockMvc.perform(get(url()).with(as("eve", "TEACHER"))).andExpect(redirectedUrl("/courses"));
        mockMvc.perform(post(url()).with(as("eve", "TEACHER")).with(csrf()).param("name", "Mine"))
                .andExpect(redirectedUrl("/courses"));
        assertThat(groupService.getGroups(courseId, "tina@test.com")).isEmpty();
    }

    @Test
    void anAdmin_shouldManageTheGroups_andAMissingCourseIs404() throws Exception {
        person("Ada", UserRole.ADMIN);
        flushAndClear();
        mockMvc.perform(get(url()).with(as("ada", "ADMIN"))).andExpect(status().isOk());
        mockMvc.perform(get("/courses/999999/groups").with(as("ada", "ADMIN"))).andExpect(status().isNotFound());
    }
}
