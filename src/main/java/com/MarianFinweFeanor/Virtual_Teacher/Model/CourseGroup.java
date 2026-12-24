package com.MarianFinweFeanor.Virtual_Teacher.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** SCRUM-30: a named group of students in one course. The members are the enrolments that point to it. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "course_groups",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_course_groups_course_name",
                columnNames = {"course_id", "group_name"}))
public class CourseGroup {

    public static final int MAX_NAME_LENGTH = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "group_id")
    private Long groupId;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Column(name = "group_name", length = MAX_NAME_LENGTH, nullable = false)
    private String name;
}
