package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.TutoringSlot;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.TutoringSlotRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.TutoringService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;

/** SCRUM-32 */
@Service
@Transactional
public class TutoringServiceImpl implements TutoringService {

    private static final Comparator<TutoringSlot> BY_DAY_AND_TIME =
            Comparator.comparing(TutoringSlot::getDayOfWeek).thenComparing(TutoringSlot::getStartTime);

    private final TutoringSlotRepository slotRepository;
    private final UserRepository userRepository;

    public TutoringServiceImpl(TutoringSlotRepository slotRepository, UserRepository userRepository) {
        this.slotRepository = slotRepository;
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public User getTeacherProfile(Long teacherId) {
        return userRepository.findById(teacherId)
                .filter(User::hasTeacherProfile)
                .orElseThrow(() -> new EntityNotFoundException("Teacher", teacherId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TutoringSlot> getPublicSlots(User teacher) {
        return teacher.isTutoringEnabled() ? sortedSlots(teacher) : List.of();
    }

    @Override
    @Transactional(readOnly = true)
    public List<TutoringSlot> getOwnSlots(String teacherEmail) {
        return sortedSlots(findTeacher(teacherEmail));
    }

    @Override
    public void setTutoringEnabled(String teacherEmail, boolean enabled) {
        User teacher = findTeacher(teacherEmail);
        teacher.setTutoringEnabled(enabled);
        userRepository.save(teacher);
    }

    @Override
    public TutoringSlot addSlot(String teacherEmail, DayOfWeek day, LocalTime start, LocalTime end) {
        if (day == null || start == null || end == null) {
            throw new IllegalArgumentException("Please choose a day, a start time and an end time.");
        }
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("The end time must be after the start time.");
        }
        User teacher = findTeacher(teacherEmail);
        // Back-to-back times (one ends when the next starts) do not overlap.
        boolean overlaps = slotRepository.findByTeacher_UserId(teacher.getUserId()).stream()
                .anyMatch(other -> other.getDayOfWeek() == day
                        && start.isBefore(other.getEndTime())
                        && other.getStartTime().isBefore(end));
        if (overlaps) {
            throw new IllegalArgumentException("This time overlaps another one on the same day.");
        }

        TutoringSlot slot = new TutoringSlot();
        slot.setTeacher(teacher);
        slot.setDayOfWeek(day);
        slot.setStartTime(start);
        slot.setEndTime(end);
        return slotRepository.save(slot);
    }

    @Override
    public void deleteSlot(String teacherEmail, Long slotId) {
        slotRepository.delete(slotRepository
                .findBySlotIdAndTeacher_UserId(slotId, findTeacher(teacherEmail).getUserId())
                .orElseThrow(() -> new EntityNotFoundException("Tutoring time", slotId)));
    }

    private List<TutoringSlot> sortedSlots(User teacher) {
        return slotRepository.findByTeacher_UserId(teacher.getUserId()).stream()
                .sorted(BY_DAY_AND_TIME)
                .toList();
    }

    private User findTeacher(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new EntityNotFoundException("User", "email", email));
    }
}
