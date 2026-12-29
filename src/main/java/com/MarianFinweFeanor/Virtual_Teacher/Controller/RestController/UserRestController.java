package com.MarianFinweFeanor.Virtual_Teacher.Controller.RestController;

import com.MarianFinweFeanor.Virtual_Teacher.Model.RegisterUserRequest;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityDuplicateException;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.UserService;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.util.List;
import java.util.Optional;

import static org.springframework.http.ResponseEntity.ok;


@RestController
@RequestMapping("/api/users")
public class UserRestController {
    private final UserService userService;
    @Autowired

    public UserRestController(UserService userService) {
        this.userService = userService;
    }

    /*   Filter by:
    - first name
    -last name
    -full name
    -email

    Sort by:

     */
    @GetMapping
    public ResponseEntity<List<User>> getAllUsers(@RequestParam(required = false) String firstName,
                                                  @RequestParam(required = false) String lastName,
                                                  @RequestParam(required = false) String email,
                                                  Principal principal) {
        ensureApprovedTeacher(principal);
        try {
            List<User> users = userService.getAllUsers(firstName, lastName, email);
            return ok(users);
        } catch (EntityNotFoundException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }
    }

    // SCRUM-53: public registration; create only, never update
    @PostMapping
    public ResponseEntity<?> createUser(@Valid @RequestBody RegisterUserRequest request) {
        try{
            User savedUser = userService.registerUser(request.toNewUser());
            return ResponseEntity.status(HttpStatus.CREATED).body(savedUser);
        }
        catch (EntityDuplicateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        }
    }
//    @PutMapping
//    public ResponseEntity<User> updateUser(@RequestBody User user) {
//        try {
//            User updatedUser = userService.updateUser(user);
//            return ResponseEntity.ok(updatedUser);
//        } catch (EntityNotFoundException e) {
//            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
//        }
//    }


    // Get a user by ID
    @GetMapping("/{id}")
    public ResponseEntity<User> getUserById(@PathVariable Long id, Principal principal) {
        ensureApprovedTeacher(principal);
        try {
            return userService.getUserById(id)
                    .map(ResponseEntity::ok)
                    .orElse(ResponseEntity.notFound().build());
        } catch (EntityNotFoundException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }
    }

    @GetMapping("/email/{email}")
    public ResponseEntity<User> getByEmail(@PathVariable String email, Principal principal) {
        ensureApprovedTeacher(principal);
        // an unknown email throws EntityNotFoundException -> 404 (GlobalRestExceptionHandler)
        return ResponseEntity.ok(userService.findByEmail(email));
    }

    // Delete a user by ID
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
        try{
        userService.deleteUserById(id);
        return ResponseEntity.noContent().build();}
        catch (EntityNotFoundException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }

    }

    /** Audit issue 23: anyone can register as a teacher, so the TEACHER role alone may not read users. */
    private void ensureApprovedTeacher(Principal principal) {
        userService.ensureApprovedTeacher(principal.getName());
    }
}
