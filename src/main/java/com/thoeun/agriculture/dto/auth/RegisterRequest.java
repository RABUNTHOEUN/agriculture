package com.thoeun.agriculture.dto.auth;

import com.thoeun.agriculture.validation.ValidPassword;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RegisterRequest {

    @NotBlank(message = "Username is required")
    @Pattern(regexp = "^[A-Za-z][A-Za-z0-9._-]{2,49}$",
            message = "Username must be 3-50 characters, start with a letter, and use only letters, digits, '.', '_' or '-'")
    private String username;

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be valid")
    @Size(max = 100)
    private String email;

    @ValidPassword
    private String password;

    @Size(max = 50)
    private String firstName;

    @Size(max = 50)
    private String lastName;

    // Name of the new organization created for this account (defaults to "<username>'s farm")
    @Size(max = 100)
    private String organizationName;
}
