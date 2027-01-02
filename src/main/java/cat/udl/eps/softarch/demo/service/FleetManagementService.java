package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.CompanyRole.Permission;
import cat.udl.eps.softarch.demo.domain.Document;
import cat.udl.eps.softarch.demo.domain.PickupPoint;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.DocumentRepository;
import cat.udl.eps.softarch.demo.repository.PickupPointRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Fleet management for rental companies (#131): add and update vehicles and move them
 * through their lifecycle (pause, resume, retire, resubmit after a rejection).
 * <p>
 * Validation rules (#133):
 * <ul>
 *   <li>Only the owner or a fleet manager of the company, or an ADMIN, can manage its fleet.</li>
 *   <li>Only APPROVED companies can add vehicles, and a vehicle can only be resumed
 *       (made ACTIVE again) while its company is APPROVED.</li>
 *   <li>Plates are unique regardless of case; they are stored trimmed and in upper case.</li>
 *   <li>Vehicle data must satisfy the {@link Vehicle} bean validation constraints.</li>
 *   <li>The pickup point of a vehicle must belong to the vehicle's company.</li>
 *   <li>A vehicle with open bookings cannot be retired (#139).</li>
 * </ul>
 * The plate, pickup point, company status and open bookings rules are also applied to
 * {@code POST/PATCH /vehicles} by {@link cat.udl.eps.softarch.demo.handler.VehicleEventHandler}.
 * <p>
 * Errors follow the other services: AccessDeniedException when the caller cannot manage
 * the fleet, EntityNotFoundException for missing items, IllegalArgumentException for
 * invalid input, IllegalStateException for business rules, DataIntegrityViolationException
 * for a duplicate plate and ConstraintViolationException for invalid vehicle data.
 */
@Service
@RequiredArgsConstructor
public class FleetManagementService {

    private final VehicleRepository vehicleRepository;
    private final CompanyRepository companyRepository;
    private final PickupPointRepository pickupPointRepository;
    private final DocumentRepository documentRepository;
    private final BookingRepository bookingRepository;
    private final Validator validator;
    private final CompanyAccessService companyAccessService;

    /**
     * Adds a vehicle to the fleet of an APPROVED company. The vehicle starts PENDING
     * admin verification, with a FLEXIBLE cancellation policy unless another is given.
     *
     * @return the persisted vehicle
     */
    @Transactional
    public Vehicle addVehicle(Long companyId, VehicleData vehicleData) {
        Company company = (companyId == null ? null : companyRepository.findOneById(companyId).orElse(null));
        if (company == null) {
            throw new EntityNotFoundException("Company not found with id: " + companyId);
        }
        requireFleetManager(company);
        requireApprovedToAddVehicles(company);
        if (vehicleData == null) {
            throw new IllegalArgumentException("Vehicle data is required");
        }

        // A new Vehicle already defaults to a FLEXIBLE cancellation policy
        Vehicle vehicle = new Vehicle();
        copyEditableFields(vehicleData, vehicle);
        vehicle.setCompany(company);
        vehicle.setStatus(Vehicle.Status.PENDING);

        validate(vehicle);
        vehicle.setPlate(validatePlate(vehicle.getPlate(), null));
        validatePickupPoint(company.getId(), vehicle.getPickupPointId());
        return vehicleRepository.save(vehicle);
    }

    /**
     * Updates the data of a vehicle that is not RETIRED. Only the non-null fields of
     * {@code updates} are applied; company and status cannot be changed here.
     *
     * @return the updated vehicle
     */
    @Transactional
    public Vehicle updateVehicle(Long vehicleId, VehicleData updates) {
        Vehicle vehicle = getManageableVehicle(vehicleId);
        if (vehicle.getStatus() == Vehicle.Status.RETIRED) {
            throw new IllegalStateException("A RETIRED vehicle cannot be updated");
        }
        if (updates == null) {
            throw new IllegalArgumentException("Vehicle data is required");
        }

        String previousPlate = vehicle.getPlate();
        Long previousPickupPointId = vehicle.getPickupPointId();
        copyEditableFields(updates, vehicle);

        validate(vehicle);
        if (!vehicle.getPlate().equalsIgnoreCase(previousPlate)) {
            vehicle.setPlate(validatePlate(vehicle.getPlate(), vehicle.getId()));
        }
        if (!Objects.equals(previousPickupPointId, vehicle.getPickupPointId())) {
            validatePickupPoint(vehicle.getCompany().getId(), vehicle.getPickupPointId());
        }
        return vehicleRepository.save(vehicle);
    }

    /** Takes an ACTIVE vehicle temporarily out of the catalogue (ACTIVE → PAUSED). */
    @Transactional
    public Vehicle pauseVehicle(Long vehicleId) {
        Vehicle vehicle = getManageableVehicle(vehicleId);
        if (vehicle.getStatus() != Vehicle.Status.ACTIVE) {
            throw new IllegalStateException("Only ACTIVE vehicles can be paused");
        }
        vehicle.setStatus(Vehicle.Status.PAUSED);
        return vehicleRepository.save(vehicle);
    }

    /** Puts a PAUSED vehicle back in the catalogue (PAUSED → ACTIVE); its company must be APPROVED. */
    @Transactional
    public Vehicle resumeVehicle(Long vehicleId) {
        Vehicle vehicle = getManageableVehicle(vehicleId);
        if (vehicle.getStatus() != Vehicle.Status.PAUSED) {
            throw new IllegalStateException("Only PAUSED vehicles can be resumed");
        }
        if (vehicle.getCompany().getStatus() != Company.Status.APPROVED) {
            throw new IllegalStateException("A vehicle can only be resumed when its company is APPROVED");
        }
        vehicle.setStatus(Vehicle.Status.ACTIVE);
        return vehicleRepository.save(vehicle);
    }

    /** Permanently withdraws an ACTIVE or PAUSED vehicle without open bookings (→ RETIRED). */
    @Transactional
    public Vehicle retireVehicle(Long vehicleId) {
        Vehicle vehicle = getManageableVehicle(vehicleId);
        if (vehicle.getStatus() != Vehicle.Status.ACTIVE && vehicle.getStatus() != Vehicle.Status.PAUSED) {
            throw new IllegalStateException("Only ACTIVE or PAUSED vehicles can be retired");
        }
        // Same lock as BookingService#startBooking: no booking can start during this check
        vehicleRepository.findByIdForUpdate(vehicleId);
        requireNoOpenBookings(vehicleId);
        vehicle.setStatus(Vehicle.Status.RETIRED);
        return vehicleRepository.save(vehicle);
    }

    /**
     * Sends a REJECTED vehicle back to admin verification (REJECTED → PENDING) with new
     * supporting documents. The documents must already be uploaded by the caller (or the
     * caller must be an ADMIN); they are linked to the vehicle.
     *
     * @param documentIds ids of at least one uploaded {@link Document}
     * @return the vehicle, now PENDING
     */
    @Transactional
    public Vehicle resubmitRejectedVehicle(Long vehicleId, List<Long> documentIds) {
        Vehicle vehicle = getManageableVehicle(vehicleId);
        if (vehicle.getStatus() != Vehicle.Status.REJECTED) {
            throw new IllegalStateException("Only REJECTED vehicles can be resubmitted");
        }
        if (documentIds == null || documentIds.isEmpty()) {
            throw new IllegalArgumentException("At least one document is required to resubmit a vehicle");
        }

        List<Document> documents = new ArrayList<>();
        for (Long documentId : documentIds) {
            Document document = (documentId == null ? null : documentRepository.findOneById(documentId).orElse(null));
            if (document == null) {
                throw new EntityNotFoundException("Document not found with id: " + documentId);
            }
            boolean uploadedByCaller = document.getUploadedBy() != null
                    && document.getUploadedBy().getEmail().equals(currentUsername());
            if (!uploadedByCaller && !isAdmin()) {
                throw new AccessDeniedException("Only documents uploaded by the caller can be attached");
            }
            documents.add(document);
        }
        for (Document document : documents) {
            document.setEntityType("Vehicle");
            document.setEntityId(vehicle.getId());
            documentRepository.save(document);
        }

        vehicle.setStatus(Vehicle.Status.PENDING);
        return vehicleRepository.save(vehicle);
    }

    /**
     * Checks that the plate is not registered yet, ignoring case.
     *
     * @param vehicleId the vehicle being updated, excluded from the check; null for a new vehicle
     * @return the normalized (trimmed, upper case) plate
     * @throws DataIntegrityViolationException if another vehicle already has the plate
     */
    @Transactional(readOnly = true)
    public String validatePlate(String plate, Long vehicleId) {
        String normalized = normalizePlate(plate);
        if (normalized == null || normalized.isEmpty()) {
            return normalized;
        }
        boolean taken = vehicleId == null
                ? vehicleRepository.existsByPlateIgnoreCase(normalized)
                : vehicleRepository.existsByPlateIgnoreCaseAndIdNot(normalized, vehicleId);
        if (taken) {
            throw new DataIntegrityViolationException("Plate already registered: " + normalized);
        }
        return normalized;
    }

    /**
     * Checks that the pickup point, if any, exists and belongs to the company.
     *
     * @throws IllegalArgumentException if it does not exist or belongs to another company
     */
    @Transactional(readOnly = true)
    public void validatePickupPoint(Long companyId, Long pickupPointId) {
        if (pickupPointId == null) {
            return;
        }
        PickupPoint pickupPoint = pickupPointRepository.findOneById(pickupPointId).orElse(null);
        if (pickupPoint == null || pickupPoint.getCompany() == null
                || !Objects.equals(pickupPoint.getCompany().getId(), companyId)) {
            throw new IllegalArgumentException("The pickup point does not belong to the company of the vehicle");
        }
    }

    /** @throws IllegalStateException if the company is not APPROVED */
    public void requireApprovedToAddVehicles(Company company) {
        if (company.getStatus() != Company.Status.APPROVED) {
            throw new IllegalStateException("Only APPROVED companies can add vehicles");
        }
    }

    /** @throws IllegalStateException if the vehicle still has a booking to serve */
    @Transactional(readOnly = true)
    public void requireNoOpenBookings(Long vehicleId) {
        if (bookingRepository.existsOpenForVehicle(vehicleId, Instant.now())) {
            throw new IllegalStateException("A vehicle with open bookings cannot be retired");
        }
    }

    public static String normalizePlate(String plate) {
        return plate == null ? null : plate.trim().toUpperCase(Locale.ROOT);
    }

    private Vehicle getManageableVehicle(Long vehicleId) {
        Vehicle vehicle = (vehicleId == null ? null : vehicleRepository.findOneById(vehicleId).orElse(null));
        if (vehicle == null) {
            throw new EntityNotFoundException("Vehicle not found with id: " + vehicleId);
        }
        requireFleetManager(vehicle.getCompany());
        return vehicle;
    }

    private void requireFleetManager(Company company) {
        if (currentUsername() == null) {
            throw new AccessDeniedException("Authentication is required to manage a fleet");
        }
        if (!isAdmin() && !companyAccessService.isAllowed(company, Permission.MANAGE_FLEET)) {
            throw new AccessDeniedException(
                    "Only the owner or a fleet manager of the company, or an ADMIN, can manage its fleet");
        }
    }

    private void validate(Vehicle vehicle) {
        Set<ConstraintViolation<Vehicle>> violations = validator.validate(vehicle);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
    }

    private static void copyEditableFields(VehicleData from, Vehicle to) {
        if (from.getPlate() != null) to.setPlate(normalizePlate(from.getPlate()));
        if (from.getBrand() != null) to.setBrand(from.getBrand());
        if (from.getModel() != null) to.setModel(from.getModel());
        if (from.getYear() != null) to.setYear(from.getYear());
        if (from.getCategory() != null) to.setCategory(from.getCategory());
        if (from.getTransmission() != null) to.setTransmission(from.getTransmission());
        if (from.getFuelType() != null) to.setFuelType(from.getFuelType());
        if (from.getSeats() != null) to.setSeats(from.getSeats());
        if (from.getDailyPriceCents() != null) to.setDailyPriceCents(from.getDailyPriceCents());
        if (from.getDepositCents() != null) to.setDepositCents(from.getDepositCents());
        if (from.getCancellationPolicy() != null) to.setCancellationPolicy(from.getCancellationPolicy());
        if (from.getPhotos() != null) to.setPhotos(from.getPhotos());
        if (from.getExtras() != null) to.setExtras(from.getExtras());
        if (from.getPickupPointId() != null) to.setPickupPointId(from.getPickupPointId());
    }

    private static String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getPrincipal() instanceof String) {
            return null;
        }
        return authentication.getName();
    }

    private static boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return currentUsername() != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
