package com.MarianFinweFeanor.Virtual_Teacher.Repositories;

import com.MarianFinweFeanor.Virtual_Teacher.Model.TutoringSlot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** SCRUM-32 */
public interface TutoringSlotRepository extends JpaRepository<TutoringSlot, Long> {

    /** In no useful order: the day is stored by name, so the service sorts. */
    List<TutoringSlot> findByTeacher_UserId(Long teacherId);

    /** A slot only through its own teacher, so another teacher's id is not found. */
    Optional<TutoringSlot> findBySlotIdAndTeacher_UserId(Long slotId, Long teacherId);
}
