package com.MarianFinweFeanor.Virtual_Teacher.Model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** SCRUM-53: the only fields a client may send when registering through the API. */
public record RegisterUserRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 50) String password,
        @NotBlank @Size(max = 50) String firstName,
        @NotBlank @Size(max = 50) String lastName,
        @Size(max = 255) String profilePicture,
        UserRole role)
{

    public User toNewUser() {
        User u = new User();
        u.setEmail(email);
        u.setPassword(password);
        u.setFirstName(firstName);
        u.setLastName(lastName);
        u.setProfilePicture(profilePicture);
        u.setRole(role);
        return u;
    }

}
