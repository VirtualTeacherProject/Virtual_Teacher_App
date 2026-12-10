package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.CourseRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.LectureRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ContentCleanupService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.Optional;

@Service
public class CourseServiceImpl implements CourseService {

    private final CourseRepository courseRepository;
    private final UserRepository userRepository;
    private final LectureRepository lectureRepository;
    private final ContentCleanupService contentCleanupService;

    // Constructor Injection
    public CourseServiceImpl(CourseRepository courseRepository,
                             UserRepository userRepository,
                             LectureRepository lectureRepository,
                             ContentCleanupService contentCleanupService) {
        this.courseRepository = courseRepository;
        this.userRepository = userRepository;
        this.lectureRepository = lectureRepository;
        this.contentCleanupService = contentCleanupService;
    }

    //  1. Create a New Course
    @Override
    public Course createCourse(Course course) {
        course.setCourseId(null);  // SCRUM-53: create never overwrites an existing course
        Long teacherId = course.getTeacher().getUserId();

        User teacher = userRepository.findById(teacherId)
                .orElseThrow(() -> new EntityNotFoundException("User", teacherId));

        course.setTeacher(teacher);
        course.setStatus("DRAFT");

        return courseRepository.save(course);
    }




    @Override
    public Course createCourseAs(Course course, String creatorEmail) {
        course.setCourseId(null);  // SCRUM-53: create never overwrites an existing course
        User creator = userRepository.findByEmail(creatorEmail)
                .orElseThrow(() -> new EntityNotFoundException("User", "email", creatorEmail));

        User owner = creator;
        boolean namesTeacher = course.getTeacher() != null && course.getTeacher().getUserId() != null;
        if (creator.getRole() == UserRole.ADMIN && namesTeacher) {
            Long teacherId = course.getTeacher().getUserId();
            owner = userRepository.findById(teacherId)
                    .orElseThrow(() -> new EntityNotFoundException("User", teacherId));
            ensureMayTeach(owner);
        }

        course.setTeacher(owner);
        course.setStatus("DRAFT");
        return courseRepository.save(course);
    }

    // 2. Get a Course by ID

    @Override
    public Optional<Course> getCourseById(Long id) {
        return Optional.of(courseRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Course", id)));
    }

    @Override
    public Course getCourse(Long id) {
        return courseRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Course", id));
    }

    @Override
    public Course publishCourse(Long id) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Course", id));

        if (course.getTitle() == null || course.getTitle().isBlank()) {
            throw new IllegalStateException("Course title is required before publishing.");
        }

        if (course.getTopic() == null || course.getTopic().isBlank()) {
            throw new IllegalStateException("Course topic is required before publishing.");
        }

        if (course.getDescription() == null || course.getDescription().isBlank()) {
            throw new IllegalStateException("Course description is required before publishing.");
        }

        course.setStatus("PUBLISHED");
        return courseRepository.save(course);
    }

    @Override
    public Course moveCourseToDraft(Long id) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Course", id));

        course.setStatus("DRAFT");
        return courseRepository.save(course);
    }

    @Override
    public List<Course> getVisibleCourses(String userEmail, boolean canManageCourses) {
        if (canManageCourses && userEmail != null) {
            return courseRepository.findByStatusOrTeacher_Email("PUBLISHED", userEmail);
        }

        return courseRepository.findByStatus("PUBLISHED");
    }

    @Override
    public List<Course> searchVisibleCoursesByTitle(String title,
                                                    String userEmail,
                                                    boolean canManageCourses) {
        if (title == null || title.trim().isEmpty()) {
            return getVisibleCourses(userEmail, canManageCourses);
        }

        String trimmedTitle = title.trim();

        if (canManageCourses && userEmail != null) {
            return courseRepository
                    .findByStatusAndTitleContainingIgnoreCaseOrTeacher_EmailAndTitleContainingIgnoreCase(
                            "PUBLISHED",
                            trimmedTitle,
                            userEmail,
                            trimmedTitle
                    );
        }

        return courseRepository.findByStatusAndTitleContainingIgnoreCase("PUBLISHED", trimmedTitle);
    }


    @Override
    public long countCourses() {
        return courseRepository.count();
    }






    // 3. Get All Courses
//    @Override
//    public List<Course> getAllCourses() {
//        if(courseRepository.count() == 0) {
//            throw new EntityNotFoundException("Courses", "database");
//        }
//        return courseRepository.findAll();
//    }


    

    @Override
    public List<Course> getAllCourses() {
        List<Course> courses = courseRepository.findAll();
        if (courses.isEmpty()) {
            System.out.println("⚠️ No courses found in database.");
        }
        return courses;
    }

    // 4. Update a Course
    @Override
    public Course updateCourse(Long id, Course updatedCourse) {
        return courseRepository.findById(id)
                .map(course -> {
                    course.setTitle(updatedCourse.getTitle());
                    course.setTopic(updatedCourse.getTopic());
                    course.setDescription(updatedCourse.getDescription());
                    course.setStartDate(updatedCourse.getStartDate());
                    course.setPassingGrade(updatedCourse.getPassingGrade());
                    course.setAttendanceRequired(updatedCourse.isAttendanceRequired());
                    course.setLecturesInOrder(updatedCourse.isLecturesInOrder());   // SCRUM-51 part B

                    // Status is intentionally not changed here.
                    // Publishing is handled only through publishCourse().
                    return courseRepository.save(course);
                })
                .orElseThrow(() -> new EntityNotFoundException("Course", id));
    }

    @Override
    @Transactional
    public Course assignTeacher(Long courseId, Long teacherId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new EntityNotFoundException("Course", courseId));

        User teacher = userRepository.findById(teacherId)
                .orElseThrow(() -> new EntityNotFoundException("User", teacherId));

        ensureMayTeach(teacher);

        course.setTeacher(teacher);
        return courseRepository.save(course);
    }

    /** An active admin or an active, approved teacher; otherwise IllegalArgumentException. */
    private static void ensureMayTeach(User teacher) {
        boolean mayTeach = teacher.getRole() == UserRole.ADMIN
                || (teacher.getRole() == UserRole.TEACHER && teacher.isTeacherApproved());

        if (!mayTeach) {
            throw new IllegalArgumentException(
                    "Only an admin or an approved teacher can be assigned to a course.");
        }

        if (!"ACTIVE".equalsIgnoreCase(teacher.getStatus())) {
            throw new IllegalArgumentException(
                    "A deactivated user cannot be assigned to a course.");
        }
    }

    // 5. Delete a Course
    @Override
    @Transactional
    public void deleteCourse(Long id) {
        if (!courseRepository.existsById(id)) {
            throw new EntityNotFoundException("Course", id);
        }

        // SCRUM-15: the lectures are part of the course and go with it, together
        // with their submissions and comments. Enrollments are removed by the
        // cascade on Course.enrollments. No user is deleted.
        contentCleanupService.deleteCourseContent(id);
        lectureRepository.deleteAll(lectureRepository.findAllByCourse_CourseId(id));
        courseRepository.deleteById(id);
    }

    //  6. Get Courses by Status (e.g., Published, Draft)
    @Override
    public List<Course> getCoursesByStatus(String status) {
        //todo look up filtering and exception handling
        return courseRepository.findByStatus(status);
    }

    @Override
    public List<String> getTopicSuggestions() {
        Map<String, String> byKey = new TreeMap<>();
        for (String raw : courseRepository.findDistinctTopics()) {
            String topic = Course.normalizeTopic(raw);
            if (topic != null && !topic.isEmpty()) {
                byKey.putIfAbsent(topic.toLowerCase(Locale.ROOT), topic);
            }
        }
        return new ArrayList<>(byKey.values());
    }
}
