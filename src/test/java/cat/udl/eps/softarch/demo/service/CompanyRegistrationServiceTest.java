package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class CompanyRegistrationServiceTest {

    private CompanyRepository companyRepository;
    private CompanyRegistrationEmailService emailService;
    private CompanyRegistrationService service;
    private User owner;

    @BeforeEach
    void setUp() {
        companyRepository = mock(CompanyRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        emailService = mock(CompanyRegistrationEmailService.class);
        Validator validator = Validation.byDefaultProvider().configure()
                .messageInterpolator(new ParameterMessageInterpolator())
                .buildValidatorFactory().getValidator();
        service = new CompanyRegistrationService(companyRepository, userRepository, emailService, validator);

        owner = new User();
        owner.setId(1L);
        owner.setEmail("owner@sample.app");
        when(userRepository.findOneById(1L)).thenReturn(Optional.of(owner));
        when(companyRepository.findByCif(anyString())).thenReturn(Optional.empty());
        when(companyRepository.save(any(Company.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void registersPendingCompanyAndEmailsTheOwner() {
        Company company = service.registerCompany("Lleida Rentals SL", " b12345678 ", "Carrer Major 1",
                "cif-doc", "insurance-doc", 1L);

        assertEquals("B12345678", company.getCif());
        assertEquals(Company.Status.PENDING, company.getStatus());
        assertSame(owner, company.getOwner());
        verify(emailService).sendPendingVerificationEmail("owner@sample.app", "Lleida Rentals SL", "B12345678");
    }

    @Test
    void rejectsInvalidFormatWithoutSavingOrEmailing() {
        assertThrows(IllegalArgumentException.class, () -> service.registerCompany(
                "Lleida Rentals SL", "12345678B", "Carrer Major 1", "cif-doc", "insurance-doc", 1L));
        verify(companyRepository, never()).save(any());
        verifyNoInteractions(emailService);
    }

    @Test
    void rejectsDuplicateCifWithoutSavingOrEmailing() {
        when(companyRepository.findByCif("B12345678")).thenReturn(Optional.of(new Company()));
        assertThrows(DataIntegrityViolationException.class, () -> service.registerCompany(
                "Lleida Rentals SL", "B12345678", "Carrer Major 1", "cif-doc", "insurance-doc", 1L));
        verify(companyRepository, never()).save(any());
        verifyNoInteractions(emailService);
    }
}
