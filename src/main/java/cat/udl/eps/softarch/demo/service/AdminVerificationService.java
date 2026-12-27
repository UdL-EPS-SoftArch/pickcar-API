package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.audit.Audited;
import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.Document;
import cat.udl.eps.softarch.demo.domain.DriverProfile;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.DocumentRepository;
import cat.udl.eps.softarch.demo.repository.DriverProfileRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin review of drivers, companies and vehicles: only PENDING items can be
 * approved or rejected, and every rejection requires a reason. Approved companies
 * can also be suspended and later reinstated. The driver or the company is notified of the
 * result (#158), except for the types without a notification (company rejected, vehicle approved).
 * All methods are transactional and restricted to ADMIN users.
 */
@Service
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminVerificationService {

    private static final String DRIVER_PROFILE_ENTITY_TYPE = "DriverProfile";

    private final DriverProfileRepository driverProfileRepository;
    private final CompanyRepository companyRepository;
    private final VehicleRepository vehicleRepository;
    private final DocumentRepository documentRepository;
    private final EventNotificationService eventNotificationService;

    /**
     * Approves a PENDING driver profile.
     *
     * @throws IllegalStateException if the profile is not PENDING or both licence sides are not uploaded
     */
    @Transactional
    @Audited(action = "APPROVE", entityType = "DriverProfile")
    public DriverProfile approveDriver(Long driverId) {
        DriverProfile profile = getDriver(driverId);
        requirePending(profile.getVerificationStatus() == DriverProfile.VerificationStatus.PENDING, "driver profiles");
        if (!isLicenceSideUploaded(profile, profile.getLicenceFrontDoc())
                || !isLicenceSideUploaded(profile, profile.getLicenceBackDoc())) {
            throw new IllegalStateException("Cannot approve a driver without both licence sides uploaded");
        }
        profile.setVerificationStatus(DriverProfile.VerificationStatus.APPROVED);
        profile.setRejectionReason(null);
        DriverProfile approved = driverProfileRepository.save(profile);
        eventNotificationService.driverApproved(approved);
        return approved;
    }

    /** Rejects a PENDING driver profile with the given reason. */
    @Transactional
    @Audited(action = "REJECT", entityType = "DriverProfile")
    public DriverProfile rejectDriver(Long driverId, String reason) {
        DriverProfile profile = getDriver(driverId);
        requirePending(profile.getVerificationStatus() == DriverProfile.VerificationStatus.PENDING, "driver profiles");
        requireReason(reason);
        profile.setVerificationStatus(DriverProfile.VerificationStatus.REJECTED);
        profile.setRejectionReason(reason);
        DriverProfile rejected = driverProfileRepository.save(profile);
        eventNotificationService.driverRejected(rejected);
        return rejected;
    }

    /** Approves a PENDING company. */
    @Transactional
    @Audited(action = "APPROVE", entityType = "Company")
    public Company approveCompany(Long companyId) {
        Company company = getCompany(companyId);
        requirePending(company.getStatus() == Company.Status.PENDING, "companies");
        company.setStatus(Company.Status.APPROVED);
        company.setRejectionReason(null);
        Company approved = companyRepository.save(company);
        eventNotificationService.companyApproved(approved);
        return approved;
    }

    /** Rejects a PENDING company with the given reason. */
    @Transactional
    @Audited(action = "REJECT", entityType = "Company")
    public Company rejectCompany(Long companyId, String reason) {
        Company company = getCompany(companyId);
        requirePending(company.getStatus() == Company.Status.PENDING, "companies");
        requireReason(reason);
        company.setStatus(Company.Status.REJECTED);
        company.setRejectionReason(reason);
        return companyRepository.save(company);
    }

    /**
     * Suspends an APPROVED company. Its vehicles leave the public catalogue (the search
     * only lists vehicles of APPROVED companies) while its existing bookings are kept.
     */
    @Transactional
    @Audited(action = "SUSPEND", entityType = "Company")
    public Company suspendCompany(Long companyId) {
        Company company = getCompany(companyId);
        if (company.getStatus() != Company.Status.APPROVED) {
            throw new IllegalStateException("Only APPROVED companies can be suspended");
        }
        company.setStatus(Company.Status.SUSPENDED);
        return companyRepository.save(company);
    }

    /** Reinstates a SUSPENDED company, so its active vehicles are listed again. */
    @Transactional
    @Audited(action = "REINSTATE", entityType = "Company")
    public Company reinstateCompany(Long companyId) {
        Company company = getCompany(companyId);
        if (company.getStatus() != Company.Status.SUSPENDED) {
            throw new IllegalStateException("Only SUSPENDED companies can be reinstated");
        }
        company.setStatus(Company.Status.APPROVED);
        return companyRepository.save(company);
    }

    /**
     * Approves (activates) a PENDING vehicle.
     *
     * @throws IllegalStateException if the vehicle is not PENDING or its company is not APPROVED
     */
    @Transactional
    @Audited(action = "APPROVE", entityType = "Vehicle")
    public Vehicle approveVehicle(Long vehicleId) {
        Vehicle vehicle = getVehicle(vehicleId);
        requirePending(vehicle.getStatus() == Vehicle.Status.PENDING, "vehicles");
        if (vehicle.getCompany() == null || vehicle.getCompany().getStatus() != Company.Status.APPROVED) {
            throw new IllegalStateException("Cannot approve a vehicle from a non-approved company");
        }
        vehicle.setStatus(Vehicle.Status.ACTIVE);
        return vehicleRepository.save(vehicle);
    }

    /**
     * Rejects a PENDING vehicle. The reason is required but, as Vehicle has no
     * rejection reason field, it is only kept in the notification to the company.
     */
    @Transactional
    @Audited(action = "REJECT", entityType = "Vehicle")
    public Vehicle rejectVehicle(Long vehicleId, String reason) {
        Vehicle vehicle = getVehicle(vehicleId);
        requirePending(vehicle.getStatus() == Vehicle.Status.PENDING, "vehicles");
        requireReason(reason);
        vehicle.setStatus(Vehicle.Status.REJECTED);
        Vehicle rejected = vehicleRepository.save(vehicle);
        eventNotificationService.vehicleRejected(rejected, reason);
        return rejected;
    }

    /** A licence side is uploaded when it references a Document linked to the profile. */
    private boolean isLicenceSideUploaded(DriverProfile profile, String documentRef) {
        Long documentId;
        try {
            documentId = Long.valueOf(documentRef);
        } catch (NumberFormatException e) {
            return false;
        }
        return documentRepository.findById(documentId)
                .filter(d -> DRIVER_PROFILE_ENTITY_TYPE.equals(d.getEntityType()))
                .filter(d -> profile.getId().equals(d.getEntityId()))
                .filter(d -> d.getStatus() != Document.Status.REJECTED)
                .isPresent();
    }

    private static void requirePending(boolean pending, String what) {
        if (!pending) {
            throw new IllegalStateException("Only PENDING " + what + " can be reviewed");
        }
    }

    private static void requireReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Rejection reason is required");
        }
    }

    private DriverProfile getDriver(Long driverId) {
        return driverProfileRepository.findOneById(driverId)
                .orElseThrow(() -> new EntityNotFoundException("DriverProfile not found with id: " + driverId));
    }

    private Company getCompany(Long companyId) {
        return companyRepository.findById(companyId)
                .orElseThrow(() -> new EntityNotFoundException("Company not found with id: " + companyId));
    }

    private Vehicle getVehicle(Long vehicleId) {
        return vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new EntityNotFoundException("Vehicle not found with id: " + vehicleId));
    }
}
