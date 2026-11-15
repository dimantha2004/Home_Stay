package com.smartstay.model;

/** A staff member who manages rooms. Only a salted password hash is ever held. */
public class Administrator extends Person {

    private final int adminId;
    private final String username;
    private final String passwordHash;
    private final String salt;

    public Administrator(int adminId, String username, String passwordHash, String salt,
                                String fullName, String email) {
        super(fullName, email);
        this.adminId = adminId;
        this.username = username;
        this.passwordHash = passwordHash;
        this.salt = salt;
    }

    public int getAdminId() {
        return adminId;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getSalt() {
        return salt;
    }

    @Override
    public String getRole() {
        return "Administrator";
    }
}
