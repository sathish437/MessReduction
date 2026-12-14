package com.hostel.MessReduction.security;

import com.hostel.MessReduction.Entity.StudentDetails;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Collections;

public class CustomUserDetails implements UserDetails {

    private final StudentDetails student;
    /** The student's GCES Hostel account (users.id), from the session; set by JwtFilter. */
    private String centralUserId;

    public CustomUserDetails(StudentDetails student) {
        this.student = student;
    }

    public String getCentralUserId() {
        return centralUserId;
    }

    public void setCentralUserId(String centralUserId) {
        this.centralUserId = centralUserId;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return Collections.singletonList(new SimpleGrantedAuthority("ROLE_STUDENT"));
    }

    @Override
    public String getPassword() {
        return student.getDob() != null ? student.getDob().toString() : "";
    }

    @Override
    public String getUsername() {
        return student.getRegisterNo();
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    public Long getStudentId() {
        return student.getStudentId();
    }

    public String getName() {
        return student.getName();
    }
}
