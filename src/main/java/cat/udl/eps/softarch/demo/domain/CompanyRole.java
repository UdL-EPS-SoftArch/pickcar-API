package cat.udl.eps.softarch.demo.domain;

import java.util.Set;

/**
 * What a user can do inside a rental company (#171). All the roles can see the company, its
 * fleet and the incidents of its bookings. OWNER is the role of {@link Company#getOwner()}
 * and is never assigned to the staff; the others are stored in {@link User#getCompanyRole()}.
 */
public enum CompanyRole {
    OWNER(Permission.values()),
    FLEET_MANAGER(Permission.MANAGE_FLEET, Permission.REPORT_INCIDENTS),
    AGENT(Permission.CANCEL_BOOKINGS, Permission.REPORT_INCIDENTS),
    ACCOUNTANT;

    public enum Permission {
        /** Edit or delete the company and manage its staff. */
        MANAGE_COMPANY,
        /** Manage vehicles, with their photos and extras, and pickup points. */
        MANAGE_FLEET,
        CANCEL_BOOKINGS,
        /** Report incidents for the company and set their estimated cost. */
        REPORT_INCIDENTS
    }

    private final Set<Permission> permissions;

    CompanyRole(Permission... permissions) {
        this.permissions = Set.of(permissions);
    }

    public boolean allows(Permission permission) {
        return permissions.contains(permission);
    }
}
