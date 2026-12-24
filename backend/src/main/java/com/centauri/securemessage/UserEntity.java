package com.centauri.securemessage;

import jakarta.persistence.*;

@Entity
@Table(name = "app_user")
public class UserEntity {
    @Id
    private String id;
    private String displayName;
    @Column(unique = true)
    private String address;
    private String org;
    @Enumerated(EnumType.STRING)
    private UserStatus status;
    private String passwordHash;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getOrg() { return org; }
    public void setOrg(String org) { this.org = org; }
    public UserStatus getStatus() { return status; }
    public void setStatus(UserStatus status) { this.status = status; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
}
