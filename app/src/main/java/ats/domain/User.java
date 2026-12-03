package ats.domain;

/** Someone who logs in: a HealthcareProfessional or an AdministrativeStaff member. */
public abstract class User {
    private final String userId;
    private Role role;

    protected User(String userId, Role role) {
        this.userId = userId;
        this.role = role;
    }

    public abstract String getFullName();

    public boolean can(Permission p) {
        return role.allows(p);
    }

    public String getUserId() { return userId; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
}
