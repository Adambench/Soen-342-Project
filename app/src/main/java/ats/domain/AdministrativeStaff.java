package ats.domain;

public class AdministrativeStaff extends User {
    private final String name;

    public AdministrativeStaff(String staffId, String name, Role role) {
        super(staffId, role);
        this.name = name;
    }

    @Override
    public String getFullName() {
        return name;
    }

    @Override
    public String toString() {
        return String.format("%-5s %-28s %s", getUserId(), name, getRole());
    }
}
