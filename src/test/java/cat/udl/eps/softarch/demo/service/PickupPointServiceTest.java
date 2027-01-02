package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.PickupPoint;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.PickupPointRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PickupPointServiceTest {

    private PickupPointRepository pickupPointRepository;
    private BookingRepository bookingRepository;
    private PickupPointService service;
    private Company company;
    private PickupPoint pickupPoint;

    @BeforeEach
    void setUp() {
        pickupPointRepository = mock(PickupPointRepository.class);
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        bookingRepository = mock(BookingRepository.class);
        Validator validator = Validation.byDefaultProvider().configure()
                .messageInterpolator(new ParameterMessageInterpolator())
                .buildValidatorFactory().getValidator();
        service = new PickupPointService(pickupPointRepository, companyRepository, bookingRepository, validator,
                new CompanyAccessService(mock(UserRepository.class)));

        User owner = new User();
        owner.setEmail("owner@sample.app");
        company = new Company();
        company.setId(1L);
        company.setOwner(owner);
        pickupPoint = new PickupPoint();
        pickupPoint.setId(10L);
        pickupPoint.setCompany(company);
        pickupPoint.setActive(true);

        when(companyRepository.findOneById(1L)).thenReturn(Optional.of(company));
        when(pickupPointRepository.findOneById(10L)).thenReturn(Optional.of(pickupPoint));
        when(pickupPointRepository.save(any(PickupPoint.class))).thenAnswer(inv -> inv.getArgument(0));
        actAs("owner@sample.app", "ROLE_USER");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static void actAs(String username, String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new org.springframework.security.core.userdetails.User(username, "password",
                        List.of(new SimpleGrantedAuthority(role))),
                null, List.of(new SimpleGrantedAuthority(role))));
    }

    private static PickupPointData data(double latitude) {
        return new PickupPointData("Lleida Station", "Carrer Major 1", latitude, 0.6330);
    }

    @Test
    void addsAnActivePickupPointToTheCompany() {
        PickupPoint added = service.addPickupPoint(1L, data(41.6206));

        assertSame(company, added.getCompany());
        assertTrue(added.getActive());
        assertEquals("Lleida Station", added.getName());
        verify(pickupPointRepository).save(added);
    }

    @Test
    void rejectsInvalidDataWithoutSaving() {
        assertThrows(ConstraintViolationException.class, () -> service.addPickupPoint(1L, data(95.0)));
        verify(pickupPointRepository, never()).save(any());
    }

    @Test
    void rejectsUsersThatDoNotOwnTheCompany() {
        actAs("another@sample.app", "ROLE_USER");
        assertThrows(AccessDeniedException.class, () -> service.addPickupPoint(1L, data(41.6206)));
        verify(pickupPointRepository, never()).save(any());
    }

    @Test
    void deactivatesAPickupPointWithoutFutureBookings() {
        when(bookingRepository.existsFutureAtPickupPoint(eq(10L), any(Instant.class))).thenReturn(false);

        assertFalse(service.deactivatePickupPoint(10L).getActive());
    }

    @Test
    void doesNotDeactivateAPickupPointWithFutureBookings() {
        when(bookingRepository.existsFutureAtPickupPoint(eq(10L), any(Instant.class))).thenReturn(true);

        assertThrows(IllegalStateException.class, () -> service.deactivatePickupPoint(10L));
        assertTrue(pickupPoint.getActive());
        verify(pickupPointRepository, never()).save(any());
    }

    @Test
    void anAdminCanDeactivateAnyPickupPoint() {
        actAs("admin@sample.app", "ROLE_ADMIN");
        when(bookingRepository.existsFutureAtPickupPoint(eq(10L), any(Instant.class))).thenReturn(false);

        assertFalse(service.deactivatePickupPoint(10L).getActive());
    }
}
