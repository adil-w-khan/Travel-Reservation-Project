package com.group18.travel;

public final class Session {
    public enum Role { CUSTOMER, CUSTOMER_REP, ADMIN }

    private final String userId;       // customer_id or employee_id
    private final String displayName;
    private final Role role;

    public Session(String userId, String displayName, Role role) {
        this.userId = userId;
        this.displayName = displayName;
        this.role = role;
    }

    public String getUserId()      { return userId; }
    public String getDisplayName() { return displayName; }
    public Role   getRole()        { return role; }
}