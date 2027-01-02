package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.hibernate.validator.constraints.Length;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.Collection;

@Entity
@Table(name = "PickCarUser") //Avoid collision with system table User
@EntityListeners(AuditingEntityListener.class)
@Data
@EqualsAndHashCode(callSuper = true)
public class User extends UriEntity<Long> implements UserDetails {

	public enum Role {
		DRIVER, COMPANY_STAFF, ADMIN
	}

	public enum Status {
		PENDING_EMAIL, ACTIVE
	}

	public static PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@NotBlank
	@Email
	@Column(unique = true)
	private String email;

	@JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
	@NotBlank
	@Length(min = 8, max = 256)
	@ToString.Exclude
	private String password;

	private String fullName;

	private String phone;

	@Enumerated(EnumType.STRING)
	@JsonProperty(access = JsonProperty.Access.READ_ONLY)
	private Role role = Role.DRIVER;

	@Enumerated(EnumType.STRING)
	@JsonProperty(access = JsonProperty.Access.READ_ONLY)
	private Status status = Status.PENDING_EMAIL;

	@Column(length = 256)
	private String verificationToken;

	@JsonProperty(access = JsonProperty.Access.READ_ONLY)
	private ZonedDateTime emailVerifiedAt;

	/** Company the user works for, if they are COMPANY_STAFF. Set by CompanyStaffService only. */
	@ManyToOne
	@JsonIdentityReference(alwaysAsId = true)
	@JsonProperty(access = JsonProperty.Access.READ_ONLY)
	@ToString.Exclude
	@EqualsAndHashCode.Exclude // Company#owner refers back to User
	private Company company;

	@Enumerated(EnumType.STRING)
	@JsonProperty(access = JsonProperty.Access.READ_ONLY)
	private CompanyRole companyRole;

	@CreatedDate
	@DateTimeFormat
	@JsonProperty(access = JsonProperty.Access.READ_ONLY)
	private Instant created;

	/** Password submitted by the client is stored only as a BCrypt hash. */
	public void encodePassword() {
		this.password = passwordEncoder.encode(this.password);
	}

	@Override
	@JsonIgnore
	public String getUsername() { return email; }

	@Override
	@JsonValue(value = false)
	@JsonProperty(access = JsonProperty.Access.READ_ONLY)
	public Collection<? extends GrantedAuthority> getAuthorities() {
		return AuthorityUtils.createAuthorityList("ROLE_" + role.name());
	}

	@Override
	public boolean isAccountNonExpired() {
		return true;
	}

	@Override
	public boolean isAccountNonLocked() {
		return true;
	}

	@Override
	public boolean isCredentialsNonExpired() {
		return true;
	}

	@Override
	public boolean isEnabled() {
		return true;
	}
}
