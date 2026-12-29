package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.TutoringSlot;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.TutoringSlotRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** SCRUM-32 */
@ExtendWith(MockitoExtension.class)
class TutoringServiceImplTest {

    private static final String EMAIL = "tina@test.com";
    private static final LocalTime TEN = LocalTime.of(10, 0);
    private static final LocalTime TWELVE = LocalTime.of(12, 0);

    @Mock private TutoringSlotRepository slotRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private TutoringServiceImpl service;

    private User teacher;

    @BeforeEach
    void setUp() {
        teacher = new User();
        teacher.setUserId(1L);
        teacher.setEmail(EMAIL);
        teacher.setRole(UserRole.TEACHER);
        teacher.setTeacherApproved(true);
        teacher.setStatus("ACTIVE");
        lenient().when(userRepository.findById(1L)).thenReturn(Optional.of(teacher));
        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(teacher));
    }

    private static TutoringSlot slot(DayOfWeek day, LocalTime start, LocalTime end) {
        TutoringSlot slot = new TutoringSlot();
        slot.setDayOfWeek(day);
        slot.setStartTime(start);
        slot.setEndTime(end);
        return slot;
    }

    // --- profile page ---

    @Test
    void getTeacherProfile_shouldReturnAnActiveApprovedTeacher() {
        assertThat(service.getTeacherProfile(1L)).isSameAs(teacher);
    }

    @Test
    void getTeacherProfile_shouldNotFindAnyoneElse() {
        when(userRepository.findById(2L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getTeacherProfile(2L)).isInstanceOf(EntityNotFoundException.class);

        teacher.setTeacherApproved(false);
        assertThatThrownBy(() -> service.getTeacherProfile(1L)).isInstanceOf(EntityNotFoundException.class);

        teacher.setTeacherApproved(true);
        teacher.setStatus("PASSIVE");
        assertThatThrownBy(() -> service.getTeacherProfile(1L)).isInstanceOf(EntityNotFoundException.class);

        teacher.setStatus("ACTIVE");
        for (UserRole role : new UserRole[]{UserRole.STUDENT, UserRole.ADMIN}) {
            teacher.setRole(role);
            assertThatThrownBy(() -> service.getTeacherProfile(1L)).isInstanceOf(EntityNotFoundException.class);
        }
    }

    // --- listing ---

    @Test
    void slots_shouldBeSortedByWeekdayAndTime_andHiddenFromOthersWhileSwitchedOff() {
        TutoringSlot friday = slot(DayOfWeek.FRIDAY, TEN, TWELVE);
        TutoringSlot mondayLate = slot(DayOfWeek.MONDAY, TWELVE, LocalTime.of(13, 0));
        TutoringSlot mondayEarly = slot(DayOfWeek.MONDAY, TEN, TWELVE);
        when(slotRepository.findByTeacher_UserId(1L)).thenReturn(List.of(friday, mondayLate, mondayEarly));

        assertThat(service.getOwnSlots(EMAIL)).containsExactly(mondayEarly, mondayLate, friday);
        assertThat(service.getPublicSlots(teacher)).isEmpty();

        teacher.setTutoringEnabled(true);
        assertThat(service.getPublicSlots(teacher)).containsExactly(mondayEarly, mondayLate, friday);
    }

    // --- switch ---

    @Test
    void setTutoringEnabled_shouldSaveTheSwitch() {
        service.setTutoringEnabled(EMAIL, true);
        assertThat(teacher.isTutoringEnabled()).isTrue();
        service.setTutoringEnabled(EMAIL, false);
        assertThat(teacher.isTutoringEnabled()).isFalse();
        verify(userRepository, times(2)).save(teacher);
    }

    @Test
    void anUnknownEmail_shouldNotBeFound() {
        when(userRepository.findByEmail("nobody@test.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.setTutoringEnabled("nobody@test.com", true))
                .isInstanceOf(EntityNotFoundException.class);
    }

    // --- adding ---

    @Test
    void addSlot_shouldSaveItForTheTeacher() {
        when(slotRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        TutoringSlot saved = service.addSlot(EMAIL, DayOfWeek.MONDAY, TEN, TWELVE);

        assertThat(saved.getTeacher()).isSameAs(teacher);
        assertThat(saved.getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
        assertThat(saved.getStartTime()).isEqualTo(TEN);
        assertThat(saved.getEndTime()).isEqualTo(TWELVE);
    }

    @Test
    void addSlot_shouldRefuseMissingValues() {
        assertThatThrownBy(() -> service.addSlot(EMAIL, null, TEN, TWELVE)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.addSlot(EMAIL, DayOfWeek.MONDAY, null, TWELVE)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.addSlot(EMAIL, DayOfWeek.MONDAY, TEN, null)).isInstanceOf(IllegalArgumentException.class);
        verify(slotRepository, never()).save(any());
    }

    @Test
    void addSlot_shouldRefuseAnEndThatIsNotAfterTheStart() {
        assertThatThrownBy(() -> service.addSlot(EMAIL, DayOfWeek.MONDAY, TWELVE, TEN))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("after");
        assertThatThrownBy(() -> service.addSlot(EMAIL, DayOfWeek.MONDAY, TEN, TEN))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("after");
        verify(slotRepository, never()).save(any());
    }

    /** Against an existing Monday 10:00-12:00. */
    @ParameterizedTest
    @CsvSource({
            "MONDAY, 10:00, 12:00, true",    // the same
            "MONDAY, 09:00, 10:01, true",    // over the start
            "MONDAY, 11:59, 13:00, true",    // over the end
            "MONDAY, 10:30, 11:00, true",    // inside
            "MONDAY, 09:00, 13:00, true",    // around
            "MONDAY, 09:00, 10:00, false",   // just before
            "MONDAY, 12:00, 13:00, false",   // just after
            "TUESDAY, 10:00, 12:00, false"   // another day
    })
    void addSlot_shouldRefuseOnlyOverlapsOnTheSameDay(DayOfWeek day, LocalTime start, LocalTime end, boolean refused) {
        when(slotRepository.findByTeacher_UserId(1L)).thenReturn(List.of(slot(DayOfWeek.MONDAY, TEN, TWELVE)));

        if (refused) {
            assertThatThrownBy(() -> service.addSlot(EMAIL, day, start, end))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("overlaps");
        } else {
            service.addSlot(EMAIL, day, start, end);
        }
        verify(slotRepository, times(refused ? 0 : 1)).save(any());
    }

    // --- removing ---

    @Test
    void deleteSlot_shouldRemoveOnlyTheTeachersOwnSlot() {
        TutoringSlot own = slot(DayOfWeek.MONDAY, TEN, TWELVE);
        when(slotRepository.findBySlotIdAndTeacher_UserId(5L, 1L)).thenReturn(Optional.of(own));
        when(slotRepository.findBySlotIdAndTeacher_UserId(6L, 1L)).thenReturn(Optional.empty());

        service.deleteSlot(EMAIL, 5L);
        assertThatThrownBy(() -> service.deleteSlot(EMAIL, 6L)).isInstanceOf(EntityNotFoundException.class);

        verify(slotRepository, times(1)).delete(any());
        verify(slotRepository).delete(own);
    }
}
