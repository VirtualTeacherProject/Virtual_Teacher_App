package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.CourseRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ContentCleanupService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EmailVerificationService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ReferralService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EnrollmentService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.UserService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityDuplicateException;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityInUseException;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import com.MarianFinweFeanor.Virtual_Teacher.util.UserSpecification;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Referral;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final EnrollmentService enrollmentService;
    private final PasswordEncoder passwordEncoder;
    private final CourseRepository courseRepository;
    private final ContentCleanupService contentCleanupService;
    private final EmailVerificationService emailVerificationService;   // SCRUM-43
    private final ReferralService referralService;                     // SCRUM-44

    private static final Sort USER_SORT = Sort.by("lastName", "firstName", "email");

    @Autowired
    public UserServiceImpl(UserRepository userRepo,
                           EnrollmentService enrollmentService,
                           PasswordEncoder passwordEncoder,
                           CourseRepository courseRepository,
                           ContentCleanupService contentCleanupService,
                           EmailVerificationService emailVerificationService,
                           ReferralService referralService) {
        this.userRepository = userRepo;
        this.enrollmentService = enrollmentService;
        this.passwordEncoder = passwordEncoder;
        this.courseRepository = courseRepository;
        this.contentCleanupService = contentCleanupService;
        this.emailVerificationService = emailVerificationService;
        this.referralService = referralService;
    }

//    @Override
//    @Transactional(readOnly = true)
//    public User findByEmail(String email) {
//        if(!userRepository.existsByEmail(email)) {
//            throw new EntityNotFoundException("User","email", email);
//        }
//        return userRepository.findByEmail(email);
//
//    }

    @Override
    public void ensureApprovedTeacher(String email) {
        User me = findByEmail(email);

        // ✅ Allow admins immediately
        if (me.getRole() == UserRole.ADMIN) {
            return;
        }

        // ❌ Block unapproved teachers or non-teachers
        if (me.getRole() != UserRole.TEACHER || !me.isTeacherApproved()) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Your teacher account is pending admin approval."
            );
        }
    }

    @Override
    public User saveUser(User user) {
        // check duplicate
        boolean isNew = user.getUserId() == null;
        if (isNew) {

            // New user → check pure email duplicate
            if (userRepository.existsByEmail(user.getEmail())) {
                throw new EntityDuplicateException("User", "email", user.getEmail());
            }

            // users that registered as teacher will stay as pending status until approval
            if (user.getRole() == UserRole.TEACHER) {
                user.setTeacherApproved(false);
            }
            else {
                user.setTeacherApproved(true);
            }

            // SCRUM-43: new accounts must confirm their address first
            user.setEmailVerified(false);

        }

        else {
            // Existing user → email must be unique for other users
            if (userRepository.existsByEmailAndUserIdNot(user.getEmail(), user.getUserId())) {
                throw new EntityDuplicateException("User", "email", user.getEmail());
            }
        }

        // default role/status if null
        if (user.getRole() == null) {
            user.setRole(UserRole.STUDENT);
        }
        if (user.getStatus() == null || user.getStatus().isBlank()) {
            user.setStatus("ACTIVE");
        }

        // NEW: encode the raw password coming from the form
        user.setPassword(passwordEncoder.encode(user.getPassword()));

        User saved = userRepository.save(user);
        if (isNew) {
            emailVerificationService.sendVerification(saved);   // SCRUM-43
        }
        return saved;
    }

    /** SCRUM-53: refuses an id and any role but STUDENT/TEACHER; status, approval and verification are set here. */
    @Override
    public User registerUser(User user) {
        return registerUser(user, null);
    }

    @Override
    public User registerUser(User user, String referralToken) {
        // SCRUM-53: sign-up always creates a new account; an id would turn it into an update
        if (user.getUserId() != null) {
            throw new IllegalArgumentException("A new account cannot have an id.");
        }

        UserRole role = user.getRole() == null ? UserRole.STUDENT : user.getRole();
        if (role != UserRole.STUDENT && role != UserRole.TEACHER) {
            throw new IllegalArgumentException("You can register only as a student or a teacher.");
        }

        if (userRepository.existsByEmail(user.getEmail())) {
            throw new EntityDuplicateException("User", "email", user.getEmail());
        }

        // set by the server, never taken from the request
        user.setRole(role);
        user.setStatus("ACTIVE");
        user.setTeacherApproved(role == UserRole.STUDENT);   // teachers wait for admin approval
        // SCRUM-44: opening the invitation proved the friend reads the invited inbox
        Optional<Referral> invitation = referralService.findOpenInvite(referralToken);
        boolean invitedAddress = invitation
                .map(r -> user.getEmail() != null && r.getInvitedEmail().equalsIgnoreCase(user.getEmail().trim()))
                .orElse(false);
        user.setEmailVerified(invitedAddress);               // SCRUM-43
        user.setPassword(passwordEncoder.encode(user.getPassword()));

        User saved = userRepository.save(user);
        invitation.ifPresent(r -> referralService.markJoined(r, saved));
        if (!invitedAddress) {
            emailVerificationService.sendVerification(saved);   // SCRUM-43
        }
        return saved;
    }

    @Override
    @Transactional
    public User updateUser(User user) {

        return userRepository.save(user);
    }

    @Override
    public void changePassword(String email, String currentPassword, String newPassword) {
        User user = findByEmail(email);
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new IllegalArgumentException("The current password is not correct.");
        }
        if (newPassword.isBlank() || newPassword.length() < PASSWORD_MIN_LENGTH
                || newPassword.length() > PASSWORD_MAX_LENGTH) {
            throw new IllegalArgumentException("The new password must have " + PASSWORD_MIN_LENGTH
                    + " to " + PASSWORD_MAX_LENGTH + " characters.");
        }
        if (newPassword.equals(currentPassword)) {
            throw new IllegalArgumentException("The new password must be different from the current one.");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    @Override
    public List<User> findPendingTeachers() {

        return userRepository.findByRoleAndTeacherApprovedFalse(UserRole.TEACHER);
    }

    @Override
    public void approveTeacher(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User", userId));


        user.setTeacherApproved(true);
        user.setRole(UserRole.TEACHER);
        userRepository.save(user);
    }

    @Override
    public User findByEmail(String email) {
        // if repo returns Optional<User>
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new EntityNotFoundException("User", email));
    }

    // Get all users

    @Override
    public List<User> getAllUsers(String firstName, String lastName, String email) {
        // Each filter is optional; the ones provided must all match.
        Specification<User> spec = Specification
                .where(UserSpecification.hasFirstName(firstName))
                .and(UserSpecification.hasLastName(lastName))
                .and(UserSpecification.hasEmail(email));

        return userRepository.findAll(spec, USER_SORT);
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> searchUsers(String query, UserRole role) {
        Specification<User> spec = Specification
                .where(UserSpecification.matchesAnyField(query))
                .and(UserSpecification.hasRole(role));

        return userRepository.findAll(spec, USER_SORT);
    }

    // Get a user by ID
    @Override
    public Optional<User> getUserById(Long userId) {

        return userRepository.findById(userId);
    }

    public List<User> findAllStudents() {
        return userRepository.findByRole(UserRole.STUDENT);
    }

    public List<User> findAllTeachers() {
        return userRepository.findByRole(UserRole.TEACHER);
    }


    @Override
    public long countUsers() {
        return userRepository.count();
    }

    @Override
    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    @Override
    public User getUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("User", id));   // issue 7
    }

    // Delete a user by ID
    @Override
    public void deleteUserById(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new EntityNotFoundException("User", userId);
        }

        // SCRUM-15: a user who still teaches courses cannot be deleted; the
        // courses must be handed to another teacher first (or the user is
        // deactivated instead, which keeps everything in place).
        List<Course> taught = courseRepository.findByTeacher_UserId(userId);
        if (!taught.isEmpty()) {
            String titles = taught.stream()
                    .map(Course::getTitle)
                    .collect(Collectors.joining(", "));

            throw new EntityInUseException(
                    "This user still teaches " + taught.size()
                            + (taught.size() == 1 ? " course (" : " courses (") + titles
                            + "). Reassign them to another teacher first, or deactivate the user instead.");
        }

        // Only what belongs to the user goes with them: their submissions and
        // comments here, their enrollments through the cascade on User.enrollments.
        // No course or lecture is deleted.
        contentCleanupService.deleteUserContent(userId);

        userRepository.deleteById(userId);
    }

    @Override
    public User deactivateUser(Long userId) {
        return changeStatus(userId, STATUS_PASSIVE);
    }

    @Override
    public User activateUser(Long userId) {
        return changeStatus(userId, STATUS_ACTIVE);
    }

    private User changeStatus(Long userId, String status) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User", userId));
        user.setStatus(status);
        return userRepository.save(user);
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> findAssignableTeachers() {
        return userRepository.findAll(USER_SORT).stream()
                .filter(u -> STATUS_ACTIVE.equalsIgnoreCase(u.getStatus()))
                .filter(u -> u.getRole() == UserRole.ADMIN
                        || (u.getRole() == UserRole.TEACHER && u.isTeacherApproved()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long countByRole(UserRole role) {
        return userRepository.countByRole(role);
    }








    //Enrollment test
//    @Transactional
//////    public void enrollInCourse(String userEmail, Long courseId) {
//////        User user = findByEmail(userEmail);
//////        Course course = courseRepository.findById(courseId)
//////                .orElseThrow(() -> new EntityNotFoundException("Course", courseId));
//////
//////        if (user.getCourses().contains(course))
//////        {
//////            return;
//////        }
//////
//////        user.getCourses().add(course);           // uses your existing Set<Course> courses
//////        userRepository.save(user);          // updates the join table
//////    }

    @Override
    public void enrollInCourse(String userEmail, Long courseId) {
        enrollmentService.enroll(userEmail, courseId);
    }

//    @Override
//    public void unenrollFromCourse(String userEmail, Long courseId) {
//        User u = findByEmail(userEmail);
//        Course c = courseRepository.findById(courseId)
//                .orElseThrow(() -> new EntityNotFoundException("Course", courseId));
//
//        if (u.getCourses().remove(c)) {
//            userRepository.save(u);
//        }
//        // else: nothing to do if they weren’t enrolled
//    }

    @Override
    public void unenrollFromCourse(String userEmail, Long courseId) {
        enrollmentService.unenroll(userEmail, courseId);
    }

    @Override
    public Set<Course> getEnrolledCourses(String userEmail) {
        return enrollmentService.getEnrolledCourses(userEmail);
    }

//    @Override
//    @Transactional(readOnly = true)
//    public Set<Course> getEnrolledCourses(String userEmail) {
//        User u = findByEmail(userEmail);
//        // force initialization if your mapping is LAZY
//        u.getCourses().size();
//        return u.getCourses();
//    }


}
