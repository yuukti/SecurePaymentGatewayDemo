package com.securepay.lab.auth;

import com.securepay.lab.config.SecurePayProperties;
import com.securepay.lab.dpdp.ConsentRecord;
import com.securepay.lab.dpdp.ConsentRecordRepository;
import com.securepay.lab.user.Role;
import com.securepay.lab.user.RoleRepository;
import com.securepay.lab.user.User;
import com.securepay.lab.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/**
 * Controlled local-demo account initializer.
 * Hashes all demo passwords using BCrypt (never plaintext) and skips automatically in prod profile.
 */
@Component
public class DemoUserInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoUserInitializer.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final ConsentRecordRepository consentRecordRepository;
    private final PasswordEncoder passwordEncoder;
    private final SecurePayProperties properties;

    public DemoUserInitializer(UserRepository userRepository,
                               RoleRepository roleRepository,
                               ConsentRecordRepository consentRecordRepository,
                               PasswordEncoder passwordEncoder,
                               SecurePayProperties properties) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.consentRecordRepository = consentRecordRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.seed().demoAccountsEnabled()) {
            log.info("Demo account seeding disabled in current profile.");
            return;
        }

        Role adminRole = roleRepository.findByName("ADMIN")
                .orElseThrow(() -> new IllegalStateException("ADMIN role missing from Flyway seed"));
        Role customerRole = roleRepository.findByName("CUSTOMER")
                .orElseThrow(() -> new IllegalStateException("CUSTOMER role missing from Flyway seed"));

        seedUser("ADMIN-1001", "admin@securepay.demo", "Admin@12345",
                "Platform Security Administrator", "+91-9800000001", "Bengaluru Security HQ, India",
                Set.of(adminRole), true);

        User cust1 = seedUser("CUST-1001", "customer@securepay.demo", "Customer@12345",
                "Aarav Sharma (Demo Customer)", "+91-9800001001", "Mumbai, Maharashtra, India",
                Set.of(customerRole), false);

        seedUser("CUST-1002", "customer2@securepay.demo", "Customer@12345",
                "Priya Nair (IDOR Test Customer)", "+91-9800001002", "Pune, Maharashtra, India",
                Set.of(customerRole), false);

        if (cust1 != null && consentRecordRepository.findByUserIdOrderByCreatedAtDesc(cust1.getId()).isEmpty()) {
            ConsentRecord c1 = new ConsentRecord();
            c1.setUserId(cust1.getId());
            c1.setPurposeCode("PAYMENT_PROCESSING");
            c1.setPurposeDescription("Processing order, GST invoicing, and payment gateway settlement.");
            c1.setConsentVersion("v1.0");
            c1.setStatus("GRANTED");
            c1.setCollectionChannel("WEB_UI");
            consentRecordRepository.save(c1);

            ConsentRecord c2 = new ConsentRecord();
            c2.setUserId(cust1.getId());
            c2.setPurposeCode("SECURITY_FRAUD_MONITORING");
            c2.setPurposeDescription("Detecting payment tampering, unauthorized access, and account takeover.");
            c2.setConsentVersion("v1.0");
            c2.setStatus("GRANTED");
            c2.setCollectionChannel("WEB_UI");
            consentRecordRepository.save(c2);
        }
    }

    private User seedUser(String code, String email, String rawPassword, String fullName,
                          String phone, String address, Set<Role> roles, boolean mustChange) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            User u = new User();
            u.setUserCode(code);
            u.setEmail(email);
            u.setPasswordHash(passwordEncoder.encode(rawPassword));
            u.setFullName(fullName);
            u.setPhone(phone);
            u.setAddress(address);
            u.setActive(true);
            u.setMustChangePassword(mustChange);
            u.setRoles(roles);
            log.info("Seeded local demo account {} ({})", code, email);
            return userRepository.save(u);
        });
    }
}
