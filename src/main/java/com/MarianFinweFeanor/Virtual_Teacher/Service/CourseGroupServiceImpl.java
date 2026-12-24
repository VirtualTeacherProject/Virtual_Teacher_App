package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.CourseGroup;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.CourseGroupRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.CourseRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.EnrollmentRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseAccessService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseGroupService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityDuplicateException;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** SCRUM-30 */
@Service
@Transactional
public class CourseGroupServiceImpl implements CourseGroupService {

    private final CourseGroupRepository groupRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final CourseRepository courseRepository;
    private final CourseAccessService courseAccessService;

    public CourseGroupServiceImpl(CourseGroupRepository groupRepository,
                                  EnrollmentRepository enrollmentRepository,
                                  CourseRepository courseRepository,
                                  CourseAccessService courseAccessService) {
        this.groupRepository = groupRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.courseRepository = courseRepository;
        this.courseAccessService = courseAccessService;
    }

    @Override
    @Transactional(readOnly = true)
    public Course getManagedCourse(Long courseId, String managerEmail) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new EntityNotFoundException("Course", courseId));
        courseAccessService.ensureCanManageCourse(course, managerEmail);
        return course;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CourseGroup> getGroups(Long courseId, String managerEmail) {
        getManagedCourse(courseId, managerEmail);
        return groupRepository.findByCourse_CourseIdOrderByNameAsc(courseId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Enrollment> getEnrollments(Long courseId, String managerEmail) {
        getManagedCourse(courseId, managerEmail);
        return enrollmentRepository.findWithGroupByCourseId(courseId);
    }

    @Override
    public CourseGroup createGroup(Long courseId, String managerEmail, String name) {
        Course course = getManagedCourse(courseId, managerEmail);
        CourseGroup group = new CourseGroup();
        group.setCourse(course);
        group.setName(validName(courseId, null, name));
        return groupRepository.save(group);
    }

    @Override
    public CourseGroup renameGroup(Long courseId, Long groupId, String managerEmail, String name) {
        getManagedCourse(courseId, managerEmail);
        CourseGroup group = findGroup(courseId, groupId);
        group.setName(validName(courseId, groupId, name));
        return groupRepository.save(group);
    }

    @Override
    public void deleteGroup(Long courseId, Long groupId, String managerEmail) {
        getManagedCourse(courseId, managerEmail);
        CourseGroup group = findGroup(courseId, groupId);
        List<Enrollment> members = enrollmentRepository.findByCourseGroup_GroupId(groupId);
        members.forEach(e -> e.setCourseGroup(null));
        enrollmentRepository.saveAll(members);
        groupRepository.delete(group);
    }

    @Override
    public int assignGroups(Long courseId, String managerEmail, Map<Long, Long> groupIdByEnrollmentId) {
        getManagedCourse(courseId, managerEmail);
        Map<Long, CourseGroup> groups = groupRepository.findByCourse_CourseIdOrderByNameAsc(courseId).stream()
                .collect(Collectors.toMap(CourseGroup::getGroupId, Function.identity()));
        for (Long groupId : groupIdByEnrollmentId.values()) {
            if (groupId != null && !groups.containsKey(groupId)) {
                throw new EntityNotFoundException("Group", groupId);
            }
        }

        List<Enrollment> changed = enrollmentRepository.findWithGroupByCourseId(courseId).stream()
                .filter(e -> groupIdByEnrollmentId.containsKey(e.getEnrollmentId()))
                .filter(e -> !Objects.equals(groupIdOf(e), groupIdByEnrollmentId.get(e.getEnrollmentId())))
                .toList();
        changed.forEach(e -> {
            Long groupId = groupIdByEnrollmentId.get(e.getEnrollmentId());
            e.setCourseGroup(groupId == null ? null : groups.get(groupId));
        });
        enrollmentRepository.saveAll(changed);
        return changed.size();
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> getGroupMembers(Enrollment enrollment) {
        if (enrollment == null || enrollment.getCourseGroup() == null) {
            return List.of();
        }
        return enrollmentRepository.findStudentsByGroupId(enrollment.getCourseGroup().getGroupId());
    }

    private static Long groupIdOf(Enrollment enrollment) {
        return enrollment.getCourseGroup() == null ? null : enrollment.getCourseGroup().getGroupId();
    }

    private CourseGroup findGroup(Long courseId, Long groupId) {
        return groupRepository.findByGroupIdAndCourse_CourseId(groupId, courseId)
                .orElseThrow(() -> new EntityNotFoundException("Group", groupId));
    }

    /** The trimmed name; ownId is the group being renamed, which may keep its name. */
    private String validName(Long courseId, Long ownId, String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Please enter a group name.");
        }
        if (trimmed.length() > CourseGroup.MAX_NAME_LENGTH) {
            throw new IllegalArgumentException(
                    "A group name can have at most " + CourseGroup.MAX_NAME_LENGTH + " characters.");
        }
        groupRepository.findByCourse_CourseIdAndNameIgnoreCase(courseId, trimmed).stream()
                .filter(other -> !other.getGroupId().equals(ownId))
                .findFirst().ifPresent(other -> {
                    throw new EntityDuplicateException("This course already has a group named " + other.getName() + ".");
                });
        return trimmed;
    }
}
