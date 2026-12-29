package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Lecture;
import com.MarianFinweFeanor.Virtual_Teacher.Model.LectureComment;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.LectureCommentRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.LectureRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseAccessService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.LectureCommentService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.LectureService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.UserService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.springframework.data.annotation.Id;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class LectureCommentServiceImpl implements LectureCommentService {

    static final String NOT_ENROLLED = "You must be enrolled in this course to comment.";

    private final LectureCommentRepository lectureCommentRepository;
    private final LectureService lectureService;
    private final UserService userService;
    private final CourseAccessService courseAccessService;   // audit issue 23

    public LectureCommentServiceImpl(LectureCommentRepository lectureCommentRepository,
                                     LectureService lectureService,
                                     UserService userService,
                                     CourseAccessService courseAccessService) {
        this.lectureCommentRepository = lectureCommentRepository;
        this.lectureService = lectureService;
        this.userService = userService;
        this.courseAccessService = courseAccessService;
    }

    @Override
    public List<LectureComment> getCommentsForLecture(Long lectureId) {
        return lectureCommentRepository.findByLecture_LectureIdOrderByCreatedAtAsc(lectureId);
    }

    @Override
    public void addComment(Long lectureId, String userEmail, String comment){
        if (comment == null || comment.trim().isBlank()) {
            throw new IllegalArgumentException("Comments cannot be empty");
        }

        Lecture lecture = lectureService.getLecturesById(lectureId)
        .orElseThrow(() -> new EntityNotFoundException("Lecture", lectureId));

        // Audit issue 23: enrolled users, approved teachers and admins; the lecture's own course counts
        if (!courseAccessService.canAccessCourseContent(lecture.getCourse(), userEmail)) {
            throw new IllegalStateException(NOT_ENROLLED);
        }

        User author = userService.findByEmail(userEmail);
        // User Service is not returning optional, so for now i did minimal change.
        //later, we can use both service will return the model itself.
                //.orElseThrow(() -> new EntityNotFoundException("User", userEmail));


        LectureComment lectureComment = new LectureComment();
        lectureComment.setLecture(lecture);
        lectureComment.setAuthor(author);
        lectureComment.setComment(comment.trim());
        lectureComment.setCreatedAt(LocalDateTime.now());

        lectureCommentRepository.save(lectureComment);
    }


}
