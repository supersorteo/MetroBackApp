package com.example.bdMetro.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "owner_account")
public class OwnerAccount {

    @Id
    @Column(length = 20)
    private String id;

    @Column(nullable = false, length = 100)
    private String username;

    @Column(nullable = false, length = 100)
    private String password;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public String getId()           { return id; }
    public void   setId(String id)  { this.id = id; }

    public String getUsername()                 { return username; }
    public void   setUsername(String username)  { this.username = username; }

    public String getPassword()                 { return password; }
    public void   setPassword(String password)  { this.password = password; }

    public LocalDateTime getUpdatedAt()                 { return updatedAt; }
    public void          setUpdatedAt(LocalDateTime v)  { this.updatedAt = v; }
}
