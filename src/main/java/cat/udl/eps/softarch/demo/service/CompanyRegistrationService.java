package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.util.CifValidator;
import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Set;

/**
 * Registers companies: validates the CIF (format and uniqueness), stores the company as
 * PENDING admin verification and notifies the owner by email.
 * <p>
 * The same CIF rules are applied to {@code POST /companies} by
 * {@link cat.udl.eps.softarch.demo.handler.CompanyEventHandler}.
 */
@Service
@RequiredArgsConstructor
public class CompanyRegistrationService {

    private final CompanyRepository companyRepository;
    private final UserRepository userRepository;
    private final CompanyRegistrationEmailService emailService;
    private final Validator validator;

    /**
     * Registers a new company owned by the given user, who must be the caller unless it is an ADMIN.
     *
     * @return the persisted company, with status PENDING
     * @throws IllegalArgumentException         if the CIF has an invalid format
     * @throws DataIntegrityViolationException  if the CIF is already registered
     * @throws EntityNotFoundException          if the owner does not exist
     * @throws ConstraintViolationException     if a required field is blank
     */
    @Transactional
    @PreAuthorize("hasRole('ADMIN') or @userRepository.existsByIdAndEmail(#ownerId, authentication.name)")
    public Company registerCompany(String legalName, String cif, String address,
                                   String cifDocument, String insuranceDocument, Long ownerId) {
        User owner = (ownerId == null ? null : userRepository.findOneById(ownerId).orElse(null));
        if (owner == null) {
            throw new EntityNotFoundException("User not found with id: " + ownerId);
        }

        Company company = new Company();
        company.setLegalName(legalName);
        company.setCif(validateCif(cif));
        company.setAddress(address);
        company.setCifDocument(cifDocument);
        company.setInsuranceDocument(insuranceDocument);
        company.setOwner(owner);
        company.setStatus(Company.Status.PENDING);
        company.setRejectionReason(null);

        Set<ConstraintViolation<Company>> violations = validator.validate(company);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }

        Company saved = companyRepository.save(company);
        notifyOwnerAfterCommit(saved);
        return saved;
    }

    /**
     * Checks that the CIF has a valid format and is not registered yet.
     *
     * @return the normalized (trimmed, upper case) CIF
     * @throws IllegalArgumentException        if the CIF has an invalid format
     * @throws DataIntegrityViolationException if the CIF is already registered
     */
    @Transactional(readOnly = true)
    public String validateCif(String cif) {
        if (!CifValidator.isValid(cif)) {
            throw new IllegalArgumentException("Invalid CIF format: " + cif);
        }
        String normalized = CifValidator.normalize(cif);
        if (companyRepository.findByCif(normalized).isPresent()) {
            throw new DataIntegrityViolationException("CIF already registered: " + normalized);
        }
        return normalized;
    }

    /** Sends the "pending verification" email to the company owner. */
    public void notifyOwner(Company company) {
        if (company.getOwner() != null) {
            emailService.sendPendingVerificationEmail(
                    company.getOwner().getEmail(), company.getLegalName(), company.getCif());
        }
    }

    // Do not email about a company whose transaction is finally rolled back
    private void notifyOwnerAfterCommit(Company company) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    notifyOwner(company);
                }
            });
        } else {
            notifyOwner(company);
        }
    }
}
