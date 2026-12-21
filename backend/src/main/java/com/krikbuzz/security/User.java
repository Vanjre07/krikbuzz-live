package com.krikbuzz.security;

import jakarta.persistence.*;

@Entity
@Table(name = "users")
public class User {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  public Long id;

  public String email;
  public String name;
  public String password;
  public String role;

  public User() {}

  public User(String email, String name, String password, String role) {
    this.email = email;
    this.name = name;
    this.password = password;
    this.role = role;
  }
}
