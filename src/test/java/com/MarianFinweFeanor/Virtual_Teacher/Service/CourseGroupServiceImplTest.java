package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.CourseGroup;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.CourseGroupRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.CourseRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.EnrollmentRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseAccessService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityDuplicateException;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** SCRUM-30 */
@ExtendWith(MockitoExtension.class)
class CourseGroupServiceImplTest {

    private static final String TEACHER = "tina@test.com";

    @Mock private CourseGroupRepository groupRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private CourseAccessService courseAccessService;
    @InjectMocks private CourseGroupServiceImpl service;

    private final Course course = new Course();
    private final CourseGroup groupA = group(1L, "Group A");
    private final CourseGroup groupB = group(2L, "Group B");

    @BeforeEach
    void setUp() {
        course.setCourseId(10L);
        lenient().when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        lenient().when(groupRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        lenient().when(groupRepository.findByGroupIdAndCourse_CourseId(1L, 10L)).thenReturn(Optional.of(groupA));
        lenient().when(groupRepository.findByCourse_CourseIdOrderByNameAsc(10L)).thenReturn(List.of(groupA, groupB));
    }

    private static CourseGroup group(Long id, String name) {
        CourseGroup group = new CourseGroup();
        group.setGroupId(id);
        group.setName(name);
        return group;
    }

    private static Enrollment enrollment(Long id, CourseGroup group) {
        Enrollment enrollment = new Enrollment();
        enrollment.setEnrollmentId(id);
        enrollment.setCourseGroup(group);
        return enrollment;
    }

    @Test
    void everyManagingMethod_shouldRefuseSomeoneWhoDoesNotManageTheCourse() {
        doThrow(new AccessDeniedException("no")).when(courseAccessService).ensureCanManageCourse(course, "eve@test.com");
        String eve = "eve@test.com";

        assertThatThrownBy(() -> service.getGroups(10L, eve)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.getEnrollments(10L, eve)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.createGroup(10L, eve, "X")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.renameGroup(10L, 1L, eve, "X")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.deleteGroup(10L, 1L, eve)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.assignGroups(10L, eve, Map.of())).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(groupRepository, enrollmentRepository);
    }

    @Test
    void missingCourse_shouldNotBeFound() {
        assertThatThrownBy(() -> service.getManagedCourse(99L, TEACHER)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void lists_shouldComeFromTheCourse() {
        List<Enrollment> enrollments = List.of(enrollment(5L, null));
        when(enrollmentRepository.findWithGroupByCourseId(10L)).thenReturn(enrollments);

        assertThat(service.getGroups(10L, TEACHER)).containsExactly(groupA, groupB);
        assertThat(service.getEnrollments(10L, TEACHER)).isEqualTo(enrollments);
    }

    @Test
    void createGroup_shouldTrimTheName() {
        CourseGroup created = service.createGroup(10L, TEACHER, "  Lab 1 ");

        assertThat(created.getName()).isEqualTo("Lab 1");
        assertThat(created.getCourse()).isSameAs(course);
        verify(groupRepository).save(created);
    }

    @Test
    void createGroup_shouldRefuseABlankOrTooLongName() {
        for (String name : new String[]{null, "  ", "x".repeat(CourseGroup.MAX_NAME_LENGTH + 1)}) {
            assertThatThrownBy(() -> service.createGroup(10L, TEACHER, name))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        verify(groupRepository, never()).save(any());
    }

    @Test
    void createGroup_shouldRefuseANameTheCourseAlreadyHas() {
        when(groupRepository.findByCourse_CourseIdAndNameIgnoreCase(10L, "group a")).thenReturn(List.of(groupA));

        assertThatThrownBy(() -> service.createGroup(10L, TEACHER, "group a"))
                .isInstanceOf(EntityDuplicateException.class).hasMessageContaining("Group A");
    }

    @Test
    void renameGroup_shouldAllowChangingOnlyTheCaseOfItsOwnName() {
        when(groupRepository.findByCourse_CourseIdAndNameIgnoreCase(10L, "GROUP A")).thenReturn(List.of(groupA));

        assertThat(service.renameGroup(10L, 1L, TEACHER, "GROUP A").getName()).isEqualTo("GROUP A");
    }

    @Test
    void renameGroup_shouldRefuseTheNameOfAnotherGroup() {
        when(groupRepository.findByCourse_CourseIdAndNameIgnoreCase(10L, "Group B")).thenReturn(List.of(groupB));

        assertThatThrownBy(() -> service.renameGroup(10L, 1L, TEACHER, "Group B"))
                .isInstanceOf(EntityDuplicateException.class);
        assertThat(groupA.getName()).isEqualTo("Group A");
    }

    @Test
    void aGroupOfAnotherCourse_shouldNotBeFound() {
        assertThatThrownBy(() -> service.renameGroup(10L, 7L, TEACHER, "X")).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> service.deleteGroup(10L, 7L, TEACHER)).isInstanceOf(EntityNotFoundException.class);
        verify(groupRepository, never()).delete(any());
    }

    @Test
    void deleteGroup_shouldKeepItsStudentsEnrolled() {
        Enrollment anna = enrollment(5L, groupA);
        when(enrollmentRepository.findByCourseGroup_GroupId(1L)).thenReturn(List.of(anna));

        service.deleteGroup(10L, 1L, TEACHER);

        assertThat(anna.getCourseGroup()).isNull();
        verify(groupRepository).delete(groupA);
        verify(enrollmentRepository, never()).delete(any());
    }

    @Test
    void assignGroups_shouldAddMoveAndRemove_andCountOnlyChanges() {
        Enrollment added = enrollment(5L, null);
        Enrollment moved = enrollment(6L, groupA);
        Enrollment removed = enrollment(7L, groupA);
        Enrollment same = enrollment(8L, groupB);
        Enrollment notSent = enrollment(9L, groupA);
        when(enrollmentRepository.findWithGroupByCourseId(10L))
                .thenReturn(List.of(added, moved, removed, same, notSent));
        Map<Long, Long> wanted = new HashMap<>(Map.of(5L, 1L, 6L, 2L, 8L, 2L, 99L, 1L));   // 99: not in the course
        wanted.put(7L, null);

        assertThat(service.assignGroups(10L, TEACHER, wanted)).isEqualTo(3);

        assertThat(added.getCourseGroup()).isSameAs(groupA);
        assertThat(moved.getCourseGroup()).isSameAs(groupB);
        assertThat(removed.getCourseGroup()).isNull();
        assertThat(same.getCourseGroup()).isSameAs(groupB);
        assertThat(notSent.getCourseGroup()).isSameAs(groupA);
    }

    @Test
    void assignGroups_shouldRefuseAGroupOfAnotherCourse_andSaveNothing() {
        assertThatThrownBy(() -> service.assignGroups(10L, TEACHER, Map.of(5L, 1L, 6L, 77L)))
                .isInstanceOf(EntityNotFoundException.class);
        verifyNoInteractions(enrollmentRepository);
    }

    @Test
    void getGroupMembers_shouldBeEmptyWithoutAGroup() {
        assertThat(service.getGroupMembers(null)).isEmpty();
        assertThat(service.getGroupMembers(enrollment(5L, null))).isEmpty();
    }

    @Test
    void getGroupMembers_shouldReturnTheStudentsOfTheGroup() {
        User anna = new User();
        when(enrollmentRepository.findStudentsByGroupId(1L)).thenReturn(List.of(anna));

        assertThat(service.getGroupMembers(enrollment(5L, groupA))).containsExactly(anna);
    }
}
