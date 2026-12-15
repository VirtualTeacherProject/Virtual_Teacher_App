package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Controller.LectureMvcController;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Lecture;
import com.MarianFinweFeanor.Virtual_Teacher.Model.LectureState;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.AssignmentService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseAccessService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.LectureProgressService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EnrollmentService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.LectureCommentService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.LectureNoteService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.LectureService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.UserService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.security.Principal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * SCRUM-10: the lecture video is rendered only for users with content access.
 * SCRUM-22: lecture pages of a draft course are hidden from non-managers.
 * SCRUM-20: the private notes card and its save endpoint.
 * SCRUM-28: the link to the attendance tracker.
 */
@ActiveProfiles("test")
@WebMvcTest(LectureMvcController.class)
@AutoConfigureMockMvc(addFilters = false)
class LectureMvcControllerTest {

    private static final String VIDEO_ID = "abc123XYZ";
    private static final String VIDEO_URL = "https://www.youtube.com/watch?v=" + VIDEO_ID;
    private static final String STUDENT = "student@test.com";
    private static final Principal STUDENT_PRINCIPAL =
            new TestingAuthenticationToken(STUDENT, "n/a", "ROLE_STUDENT");

    @Autowired
    private MockMvc mockMvc;

    @MockBean private LectureService lectureService;
    @MockBean private UserService userService;
    @MockBean private CourseService courseService;
    @MockBean private AssignmentService assignmentService;
    @MockBean private LectureCommentService lectureCommentService;
    @MockBean private EnrollmentService enrollmentService;
    @MockBean private CourseAccessService courseAccessService;
    @MockBean private LectureNoteService lectureNoteService;
    @MockBean private LectureProgressService lectureProgressService;   // SCRUM-51 part B
    @MockBean private UserRepository userRepository;

    private Course course;
    private Lecture lecture;

    @BeforeEach
    void setUp() {
        course = new Course();
        course.setCourseId(1L);
        course.setTitle("Java Basics");
        course.setStatus("PUBLISHED");

        lecture = new Lecture();
        lecture.setLectureId(5L);
        lecture.setTitle("Intro");
        lecture.setDescription("First lecture");
        lecture.setVideoUrl(VIDEO_URL);
        lecture.setCourse(course);

        given(lectureService.getLecturesById(5L)).willReturn(Optional.of(lecture));
        given(courseService.getCourseById(1L)).willReturn(Optional.of(course));
        given(lectureService.getByCourseId(1L)).willReturn(List.of(lecture));
        given(lectureCommentService.getCommentsForLecture(5L)).willReturn(List.of());
        given(userService.getEnrolledCourses(STUDENT)).willReturn(Set.of());
    }

    @Test
    void lectureDetail_shouldHideVideo_forAnonymousVisitor() throws Exception {
        given(courseAccessService.canAccessCourseContent(course, null)).willReturn(false);

        mockMvc.perform(get("/courses/1/lectures/5"))
                .andExpect(status().isOk())
                .andExpect(view().name("lecture-detail"))
                .andExpect(model().attribute("canAccessContent", false))
                .andExpect(content().string(containsString("lecture-video-locked")))
                .andExpect(content().string(not(containsString(VIDEO_ID))));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void lectureDetail_shouldHideVideo_forStudentWhoIsNotEnrolled() throws Exception {
        given(courseAccessService.canAccessCourseContent(course, STUDENT)).willReturn(false);

        mockMvc.perform(get("/courses/1/lectures/5").principal(STUDENT_PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canAccessContent", false))
                .andExpect(content().string(containsString("lecture-video-locked")))
                .andExpect(content().string(not(containsString(VIDEO_ID))));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void lectureDetail_shouldShowVideo_forEnrolledStudent() throws Exception {
        given(courseAccessService.canAccessCourseContent(course, STUDENT)).willReturn(true);
        given(userService.getEnrolledCourses(STUDENT)).willReturn(Set.of(course));
        given(assignmentService.getSubmissionsByLectureAndUser(5L, STUDENT)).willReturn(List.of());

        mockMvc.perform(get("/courses/1/lectures/5").principal(STUDENT_PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canAccessContent", true))
                .andExpect(content().string(containsString("https://www.youtube.com/embed/" + VIDEO_ID)))
                .andExpect(content().string(not(containsString("lecture-video-locked"))));
    }

    @Test
    void lectureDetail_shouldNotShowLockedNotice_whenLectureHasNoVideo() throws Exception {
        lecture.setVideoUrl("");
        given(courseAccessService.canAccessCourseContent(course, null)).willReturn(false);

        mockMvc.perform(get("/courses/1/lectures/5"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("lecture-video-locked"))));
    }

    @Test
    void lectureDetail_shouldReturn404_whenCourseIsDraftAndVisitorCannotViewIt() throws Exception {
        course.setStatus("DRAFT");
        doThrow(new EntityNotFoundException("Course", 1L))
                .when(courseAccessService).ensureCanViewCourse(eq(course), isNull());

        mockMvc.perform(get("/courses/1/lectures/5"))
                .andExpect(status().isNotFound())
                .andExpect(view().name("errors/404"))
                .andExpect(content().string(not(containsString(VIDEO_ID))));
    }

    @Test
    void listLectures_shouldReturn404_whenCourseIsDraftAndVisitorCannotViewIt() throws Exception {
        course.setStatus("DRAFT");
        doThrow(new EntityNotFoundException("Course", 1L))
                .when(courseAccessService).ensureCanViewCourse(eq(course), any());

        mockMvc.perform(get("/courses/1/lectures"))
                .andExpect(status().isNotFound())
                .andExpect(view().name("errors/404"));
    }

    @Test
    void listLectures_shouldRender_forPublishedCourse_withoutLeakingVideoUrls() throws Exception {
        mockMvc.perform(get("/courses/1/lectures"))
                .andExpect(status().isOk())
                .andExpect(view().name("lectures"))
                .andExpect(content().string(not(containsString(VIDEO_ID))));
    }

    // --- SCRUM-20: notes -----------------------------------------------------

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void lectureDetail_shouldShowOwnNote_forEnrolledStudent() throws Exception {
        given(courseAccessService.canAccessCourseContent(course, STUDENT)).willReturn(true);
        given(userService.getEnrolledCourses(STUDENT)).willReturn(Set.of(course));
        given(lectureNoteService.getNoteContent(5L, STUDENT)).willReturn("Remember <generics>");

        mockMvc.perform(get("/courses/1/lectures/5").principal(STUDENT_PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canTakeNotes", true))
                .andExpect(model().attribute("noteContent", "Remember <generics>"))
                .andExpect(content().string(containsString("id=\"lecture-notes\"")))
                // plain text: markup in a note is escaped, never rendered
                .andExpect(content().string(containsString("Remember &lt;generics&gt;")));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void lectureDetail_shouldHideNotes_forStudentWhoIsNotEnrolled() throws Exception {
        given(courseAccessService.canAccessCourseContent(course, STUDENT)).willReturn(false);

        mockMvc.perform(get("/courses/1/lectures/5").principal(STUDENT_PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canTakeNotes", false))
                .andExpect(content().string(not(containsString("id=\"lecture-notes\""))));

        verify(lectureNoteService, never()).getNoteContent(any(), any());
    }

    @Test
    void lectureDetail_shouldHideNotes_forAnonymousVisitor() throws Exception {
        mockMvc.perform(get("/courses/1/lectures/5"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canTakeNotes", false))
                .andExpect(content().string(not(containsString("id=\"lecture-notes\""))));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void saveNote_shouldSaveForTheLoggedInUser_andRedirectToTheLecture() throws Exception {
        mockMvc.perform(post("/courses/1/lectures/5/notes")
                        .principal(STUDENT_PRINCIPAL)
                        .param("content", "My note"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/courses/1/lectures/5"))
                .andExpect(flash().attribute("msg", "Notes saved."));

        verify(lectureNoteService).saveNote(5L, STUDENT, "My note");
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void saveNote_shouldShowError_whenStudentIsNotEnrolled() throws Exception {
        doThrow(new AccessDeniedException("Enroll in this course to take notes"))
                .when(lectureNoteService).saveNote(5L, STUDENT, "My note");

        mockMvc.perform(post("/courses/1/lectures/5/notes")
                        .principal(STUDENT_PRINCIPAL)
                        .param("content", "My note"))
                .andExpect(redirectedUrl("/courses/1/lectures/5"))
                .andExpect(flash().attribute("error", "Enroll in this course to take notes"));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void saveNote_shouldShowError_whenNoteIsTooLong() throws Exception {
        doThrow(new IllegalArgumentException("Notes cannot be longer than 5000 characters"))
                .when(lectureNoteService).saveNote(eq(5L), eq(STUDENT), any());

        mockMvc.perform(post("/courses/1/lectures/5/notes")
                        .principal(STUDENT_PRINCIPAL)
                        .param("content", "x"))
                .andExpect(redirectedUrl("/courses/1/lectures/5"))
                .andExpect(flash().attribute("error", "Notes cannot be longer than 5000 characters"));
    }

    // --- SCRUM-28: attendance link -------------------------------------------

    private static final String TEACHER = "teacher@test.com";
    private static final Principal TEACHER_PRINCIPAL =
            new TestingAuthenticationToken(TEACHER, "n/a", "ROLE_TEACHER");

    private void approvedTeacher() {
        com.MarianFinweFeanor.Virtual_Teacher.Model.User teacher =
                new com.MarianFinweFeanor.Virtual_Teacher.Model.User();
        teacher.setEmail(TEACHER);
        teacher.setFirstName("Tina");
        teacher.setLastName("Teacher");
        teacher.setRole(com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole.TEACHER);
        teacher.setTeacherApproved(true);
        given(userRepository.findByEmail(TEACHER)).willReturn(Optional.of(teacher));
        given(courseAccessService.canAccessCourseContent(course, TEACHER)).willReturn(true);
        given(courseAccessService.canManageCourse(course, TEACHER)).willReturn(true);   // SCRUM-52: owner
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void lectureDetail_shouldLinkToAttendance_forManager_whenLiveLectureOfAttendanceCourse() throws Exception {
        approvedTeacher();
        course.setAttendanceRequired(true);
        lecture.setLive(true);
        lecture.setLiveStart(java.time.LocalDateTime.of(2026, 11, 20, 10, 0));

        mockMvc.perform(get("/courses/1/lectures/5").principal(TEACHER_PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("lecture-attendance-link")))
                .andExpect(content().string(containsString("/courses/1/lectures/5/attendance")));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void lectureDetail_shouldNotLinkToAttendance_whenCourseDoesNotRequireIt() throws Exception {
        approvedTeacher();
        course.setAttendanceRequired(false);
        lecture.setLive(true);
        lecture.setLiveStart(java.time.LocalDateTime.of(2026, 11, 20, 10, 0));

        mockMvc.perform(get("/courses/1/lectures/5").principal(TEACHER_PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("lecture-attendance-link"))));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void lectureDetail_shouldNotLinkToAttendance_forStudent() throws Exception {
        course.setAttendanceRequired(true);
        lecture.setLive(true);
        lecture.setLiveStart(java.time.LocalDateTime.of(2026, 11, 20, 10, 0));
        given(courseAccessService.canAccessCourseContent(course, STUDENT)).willReturn(true);

        mockMvc.perform(get("/courses/1/lectures/5").principal(STUDENT_PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("lecture-attendance-link"))));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void lectureDetail_shouldNotLinkToAttendance_forSelfPacedLecture() throws Exception {
        approvedTeacher();
        course.setAttendanceRequired(true);

        mockMvc.perform(get("/courses/1/lectures/5").principal(TEACHER_PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("lecture-attendance-link"))))
                .andExpect(content().string(not(containsString("lecture-live-session"))));
    }

    // --- SCRUM-51 part A: live sessions ----------------------------------------

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void lectureDetail_shouldShowLiveSessionAndMeetingLink_forEnrolledStudent() throws Exception {
        lecture.setLive(true);
        lecture.setLiveStart(java.time.LocalDateTime.of(2026, 12, 1, 9, 30));
        lecture.setMeetingUrl("https://meet.example.com/abc");
        given(courseAccessService.canAccessCourseContent(course, STUDENT)).willReturn(true);

        mockMvc.perform(get("/courses/1/lectures/5").principal(STUDENT_PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("lecture-live-session")))
                .andExpect(content().string(containsString("01 Dec 2026, 09:30")))
                .andExpect(content().string(containsString("https://meet.example.com/abc")));
    }

    @Test
    void lectureDetail_shouldHideMeetingLink_fromVisitorWithoutAccess() throws Exception {
        lecture.setLive(true);
        lecture.setLiveStart(java.time.LocalDateTime.of(2026, 12, 1, 9, 30));
        lecture.setMeetingUrl("https://meet.example.com/abc");

        mockMvc.perform(get("/courses/1/lectures/5"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("lecture-live-session")))
                .andExpect(content().string(not(containsString("meet.example.com"))));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void submitAdd_shouldRejectLiveLectureWithoutStart() throws Exception {
        approvedTeacher();

        mockMvc.perform(post("/courses/1/lectures/add-lecture").principal(TEACHER_PRINCIPAL)
                        .param("title", "Live Q&A").param("description", "d")
                        .param("videoUrl", "https://youtu.be/x").param("live", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("add-lecture"))
                .andExpect(model().attributeHasFieldErrors("lecture", "liveStart"));

        verify(lectureService, never()).createLectures(any());
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void submitAdd_shouldSaveLiveLecture_withStartAndMeetingLink() throws Exception {
        approvedTeacher();

        mockMvc.perform(post("/courses/1/lectures/add-lecture").principal(TEACHER_PRINCIPAL)
                        .param("title", "Live Q&A").param("description", "d")
                        .param("videoUrl", "https://youtu.be/x").param("live", "true")
                        .param("liveStart", "2026-12-01T09:30")
                        .param("meetingUrl", "https://meet.example.com/abc"))
                .andExpect(status().is3xxRedirection());

        verify(lectureService).createLectures(org.mockito.ArgumentMatchers.argThat(l ->
                l.isLive()
                        && java.time.LocalDateTime.of(2026, 12, 1, 9, 30).equals(l.getLiveStart())
                        && "https://meet.example.com/abc".equals(l.getMeetingUrl())));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void submitEdit_shouldRejectMeetingLinkThatIsNotHttp_andKeepTheFormRenderable() throws Exception {
        approvedTeacher();

        mockMvc.perform(post("/courses/1/lectures/5/edit").principal(TEACHER_PRINCIPAL)
                        .param("title", "Intro").param("description", "d")
                        .param("videoUrl", "https://youtu.be/x").param("live", "true")
                        .param("liveStart", "2026-12-01T09:30")
                        .param("meetingUrl", "javascript:alert(1)"))
                .andExpect(status().isOk())
                .andExpect(view().name("edit-lecture"))
                .andExpect(model().attributeHasFieldErrors("lecture", "meetingUrl"));

        verify(lectureService, never()).updateLecture(any(), any());
    }

    // --- SCRUM-51 part B: progress, locking and order ----------------------------

    private void enrolledStudent() {
        given(userService.getEnrolledCourses(STUDENT)).willReturn(Set.of(course));
        given(courseAccessService.canAccessCourseContent(course, STUDENT)).willReturn(true);
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void lectureDetail_shouldHideVideoAndSubmission_whenTheLectureIsLocked() throws Exception {
        enrolledStudent();
        given(lectureProgressService.isLocked(lecture, STUDENT)).willReturn(true);

        mockMvc.perform(get("/courses/1/lectures/5").principal(STUDENT_PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(model().attribute("locked", true))
                .andExpect(content().string(containsString("lecture-locked")))
                .andExpect(content().string(not(containsString(VIDEO_URL))))
                .andExpect(content().string(not(containsString("Submit Assignment"))))
                .andExpect(content().string(not(containsString("lecture-finish-button"))));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void lectureDetail_shouldOfferMarkAsFinished_toEnrolledStudent() throws Exception {
        enrolledStudent();

        mockMvc.perform(get("/courses/1/lectures/5").principal(STUDENT_PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("lecture-finish-button")))
                .andExpect(content().string(not(containsString("lecture-locked"))));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void lectureDetail_shouldDisableMarkAsFinished_untilTheAssignmentIsSubmitted() throws Exception {
        enrolledStudent();
        lecture.setAssignmentRequired(true);

        mockMvc.perform(get("/courses/1/lectures/5").principal(STUDENT_PRINCIPAL))
                .andExpect(content().string(containsString("Submit the assignment below")))
                .andExpect(content().string(containsString("disabled")));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void lectureDetail_shouldSayAwaitingGrade_forAFinishedUngradedLecture() throws Exception {
        enrolledStudent();
        lecture.setAssignmentRequired(true);
        given(lectureProgressService.getLectureStates(1L, STUDENT))
                .willReturn(List.of(new LectureState(lecture, true, false, false)));

        mockMvc.perform(get("/courses/1/lectures/5").principal(STUDENT_PRINCIPAL))
                .andExpect(content().string(containsString("Finished, awaiting grade")))
                .andExpect(content().string(not(containsString("lecture-finish-button"))));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void listLectures_shouldShowTheStudentsProgress() throws Exception {
        enrolledStudent();
        course.setLecturesInOrder(true);
        Lecture second = new Lecture();
        second.setLectureId(6L);
        second.setTitle("Second");
        second.setCourse(course);
        given(lectureService.getByCourseId(1L)).willReturn(List.of(lecture, second));
        given(lectureProgressService.getLectureStates(1L, STUDENT)).willReturn(List.of(
                new LectureState(lecture, true, true, false),
                new LectureState(second, false, false, true)));

        mockMvc.perform(get("/courses/1/lectures").principal(STUDENT_PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(model().attribute("completedCount", 1L))
                .andExpect(content().string(containsString("1 of 2 lectures completed")))
                .andExpect(content().string(containsString("Completed")))
                .andExpect(content().string(containsString("Locked")));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void listLectures_shouldShowMoveButtons_toManagers() throws Exception {
        approvedTeacher();
        Lecture second = new Lecture();
        second.setLectureId(6L);
        second.setTitle("Second");
        second.setCourse(course);
        given(lectureService.getByCourseId(1L)).willReturn(List.of(lecture, second));

        mockMvc.perform(get("/courses/1/lectures").principal(TEACHER_PRINCIPAL))
                .andExpect(content().string(containsString("/courses/1/lectures/5/move?direction=down")))
                .andExpect(content().string(containsString("/courses/1/lectures/6/move?direction=up")))
                .andExpect(content().string(not(containsString("/courses/1/lectures/5/move?direction=up"))));
    }

    @Test
    void markFinished_shouldSaveAndRedirectToTheLecture() throws Exception {
        mockMvc.perform(post("/courses/1/lectures/5/finish").principal(STUDENT_PRINCIPAL))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/courses/1/lectures/5"))
                .andExpect(flash().attribute("msg", "Lecture marked as finished."));

        verify(lectureProgressService).markFinished(1L, 5L, STUDENT);
    }

    @Test
    void markFinished_shouldShowTheReason_whenRefused() throws Exception {
        doThrow(new IllegalStateException("Submit the assignment of this lecture before marking it as finished"))
                .when(lectureProgressService).markFinished(1L, 5L, STUDENT);

        mockMvc.perform(post("/courses/1/lectures/5/finish").principal(STUDENT_PRINCIPAL))
                .andExpect(redirectedUrl("/courses/1/lectures/5"))
                .andExpect(flash().attribute("error", containsString("Submit the assignment")));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void moveLecture_shouldMoveAndRedirectToTheList() throws Exception {
        mockMvc.perform(post("/courses/1/lectures/5/move").param("direction", "up").principal(TEACHER_PRINCIPAL))
                .andExpect(redirectedUrl("/courses/1/lectures"));

        verify(userService).ensureApprovedTeacher(TEACHER);
        verify(courseAccessService).ensureCanManageCourse(course, TEACHER);
        verify(lectureService).moveLecture(5L, true);
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void moveLecture_shouldAnswer404_forLectureOfAnotherCourse() throws Exception {
        mockMvc.perform(post("/courses/2/lectures/5/move").param("direction", "down").principal(TEACHER_PRINCIPAL))
                .andExpect(status().isNotFound());

        verify(lectureService, never()).moveLecture(any(), anyBoolean());
    }

    // --- SCRUM-52: only the course's own teacher or an admin -----------------------

    private void teacherOfAnotherCourse() {
        approvedTeacher();
        given(courseAccessService.canManageCourse(course, TEACHER)).willReturn(false);
        doThrow(new org.springframework.security.access.AccessDeniedException("not yours"))
                .when(courseAccessService).ensureCanManageCourse(course, TEACHER);
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void addLecture_shouldBeRefused_forATeacherOfAnotherCourse() throws Exception {
        teacherOfAnotherCourse();

        mockMvc.perform(get("/courses/1/lectures/add-lecture").principal(TEACHER_PRINCIPAL))
                .andExpect(redirectedUrl("/courses"));
        mockMvc.perform(post("/courses/1/lectures/add-lecture").principal(TEACHER_PRINCIPAL)
                        .param("title", "Mine now").param("description", "d").param("videoUrl", "https://youtu.be/x"))
                .andExpect(redirectedUrl("/courses"));

        verify(lectureService, never()).createLectures(any());
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void editLecture_shouldBeRefused_forATeacherOfAnotherCourse() throws Exception {
        teacherOfAnotherCourse();

        mockMvc.perform(get("/courses/1/lectures/5/edit").principal(TEACHER_PRINCIPAL))
                .andExpect(redirectedUrl("/courses"));
        mockMvc.perform(post("/courses/1/lectures/5/edit").principal(TEACHER_PRINCIPAL)
                        .param("title", "Mine now").param("description", "d").param("videoUrl", "https://youtu.be/x"))
                .andExpect(redirectedUrl("/courses"));

        verify(lectureService, never()).updateLecture(any(), any());
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void lecturePages_shouldHideManagementButtons_fromATeacherOfAnotherCourse() throws Exception {
        teacherOfAnotherCourse();
        course.setAttendanceRequired(true);
        lecture.setLive(true);
        lecture.setLiveStart(java.time.LocalDateTime.of(2026, 11, 20, 10, 0));

        mockMvc.perform(get("/courses/1/lectures/5").principal(TEACHER_PRINCIPAL))
                .andExpect(status().isOk())   // viewing stays open
                .andExpect(model().attribute("canManageCourse", false))
                .andExpect(content().string(not(containsString("/courses/1/lectures/5/edit"))))
                .andExpect(content().string(not(containsString("lecture-attendance-link"))));

        mockMvc.perform(get("/courses/1/lectures").principal(TEACHER_PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/courses/1/lectures/add-lecture"))))
                .andExpect(content().string(not(containsString("/courses/1/lectures/5/edit"))));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void moveLecture_shouldBeRefused_forATeacherOfAnotherCourse() throws Exception {
        teacherOfAnotherCourse();

        mockMvc.perform(post("/courses/1/lectures/5/move").param("direction", "up").principal(TEACHER_PRINCIPAL))
                .andExpect(redirectedUrl("/courses"));

        verify(lectureService, never()).moveLecture(any(), anyBoolean());
    }

    // --- SCRUM-54: video optional only for live lectures --------------------------

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void addLecture_shouldShowFormError_whenSelfPacedLectureHasNoVideo() throws Exception {
        approvedTeacher();

        mockMvc.perform(post("/courses/1/lectures/add-lecture").principal(TEACHER_PRINCIPAL)
                        .param("title", "Intro")
                        .param("description", "d"))
                .andExpect(status().isOk())
                .andExpect(view().name("add-lecture"))
                .andExpect(model().attributeHasFieldErrors("lecture", "videoUrl"))
                .andExpect(content().string(containsString("A self-paced lecture needs a video URL")));

        verify(lectureService, never()).createLectures(any());
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void addLecture_shouldSaveLiveLectureWithoutVideoOrAssignmentPath() throws Exception {
        approvedTeacher();

        mockMvc.perform(post("/courses/1/lectures/add-lecture").principal(TEACHER_PRINCIPAL)
                        .param("title", "Live Q&A")
                        .param("live", "true")
                        .param("liveStart", "2026-12-20T10:00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/courses/1/lectures"));

        verify(lectureService).createLectures(any());
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void addLecture_shouldShowFormErrors_forBlankTitleAndTooLongAssignmentPath() throws Exception {
        approvedTeacher();

        mockMvc.perform(post("/courses/1/lectures/add-lecture").principal(TEACHER_PRINCIPAL)
                        .param("title", " ")
                        .param("videoUrl", VIDEO_URL)
                        .param("assignmentFilePath", "x".repeat(501)))
                .andExpect(status().isOk())
                .andExpect(view().name("add-lecture"))
                .andExpect(model().attributeHasFieldErrors("lecture", "title", "assignmentFilePath"));

        verify(lectureService, never()).createLectures(any());
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void editLecture_shouldShowFormError_whenSwitchingToSelfPacedWithoutVideo() throws Exception {
        approvedTeacher();

        mockMvc.perform(post("/courses/1/lectures/5/edit").principal(TEACHER_PRINCIPAL)
                        .param("title", "Intro")
                        .param("videoUrl", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("edit-lecture"))
                .andExpect(model().attributeHasFieldErrors("lecture", "videoUrl"));

        verify(lectureService, never()).updateLecture(any(), any());
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void editLecture_shouldSaveRecordingLinkOfLiveLecture() throws Exception {
        approvedTeacher();

        mockMvc.perform(post("/courses/1/lectures/5/edit").principal(TEACHER_PRINCIPAL)
                        .param("title", "Live Q&A")
                        .param("live", "true")
                        .param("liveStart", "2026-12-20T10:00")
                        .param("videoUrl", "https://video.example.com/recording"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/courses/1/lectures/5"));

        verify(lectureService).updateLecture(org.mockito.ArgumentMatchers.eq(5L), any());
    }
}
