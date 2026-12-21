package com.hostel.MessReduction.security;

import com.hostel.MessReduction.Entity.Role;
import com.hostel.MessReduction.Entity.StaffUsers;
import lombok.Data;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

@Data
public class StaffUserDetails implements UserDetails {

    /** The MessReduction position (work queue) the person is acting in. */
    private StaffUsers staffUsers;
    /** GCESHostel users.id of the signed-in person, or null for internal lookups. */
    private String actorId;
    private String actorName;

    public StaffUserDetails(StaffUsers staffUsers) {
        this(staffUsers, null, null);
    }

    public StaffUserDetails(StaffUsers staffUsers, String actorId, String actorName) {
        this.staffUsers = staffUsers;
        this.actorId = actorId;
        this.actorName = actorName;
    }

    /** "position (Person Name, staffId)" for history and audit records. */
    public String displayName() {
        return actorName != null && !actorName.isBlank() ? actorName.trim() : staffUsers.getUserName();
    }

    public String getAuditName() {
        if (actorId == null) return staffUsers.getUserName();
        String who = (actorName != null && !actorName.isBlank()) ? actorName + ", " + actorId : actorId;
        return staffUsers.getUserName() + " (" + who + ")";
    }
    
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + staffUsers.getRole().name()));
    }
    
    @Override
    public String getPassword() {
        return staffUsers.getPassword();
    }
    
    @Override
    public String getUsername() {
        return staffUsers.getUserName();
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
    
    public Role getRole() {
        return staffUsers.getRole();
    }
}
