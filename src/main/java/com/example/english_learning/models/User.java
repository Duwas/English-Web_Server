package com.example.english_learning.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "users")
@Data
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 30)
    private String name;
    @Column(unique = true)
    private String email;
    private String password;
    private String phone;
    private LocalDate birthday;
    @Column(length = 10)
    private String gender;
    @Column(length = 50)
    private String address;
    private String avatarUrl;
    private String role = "USER";
    @Column(name = "status")
    private long status = 0;

    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();
}
