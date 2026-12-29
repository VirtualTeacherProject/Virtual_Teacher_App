package com.MarianFinweFeanor.Virtual_Teacher.Controller;

import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.TutoringService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** SCRUM-32: an approved teacher's profile page, for every logged-in user. */
@Controller
public class TeacherProfileMvcController {

    private final TutoringService tutoringService;

    public TeacherProfileMvcController(TutoringService tutoringService) {
        this.tutoringService = tutoringService;
    }

    /** GET /teachers/{teacherId} */
    @GetMapping("/teachers/{teacherId}")
    public String showTeacher(@PathVariable Long teacherId, Model model) {
        User teacher = tutoringService.getTeacherProfile(teacherId);
        model.addAttribute("teacher", teacher);
        model.addAttribute("slots", tutoringService.getPublicSlots(teacher));
        return "teacher-profile";
    }
}
