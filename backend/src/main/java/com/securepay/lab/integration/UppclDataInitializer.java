package com.securepay.lab.integration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * Seeds exactly 125 synthetic UPPCL electricity consumers across all 5 DISCOMs
 * (DVVNL, MVVNL, PVVNL, PUVVNL, KESCO): 25 per DISCOM -> 10 POSTPAID + 15 PREPAID.
 */
@Component
@Order(20)
public class UppclDataInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(UppclDataInitializer.class);

    private final ElectricityConsumerRepository consumerRepository;

    public UppclDataInitializer(ElectricityConsumerRepository consumerRepository) {
        this.consumerRepository = consumerRepository;
    }

    private record DiscomSpec(String code, String fullName, int prefix, List<String> divisions) {}

    private static final List<DiscomSpec> DISCOMS = List.of(
            new DiscomSpec("DVVNL", "Dakshinanchal Vidyut Vitran Nigam Ltd", 11,
                    List.of("EUDD-I Agra", "EDD Mathura", "EDD Aligarh", "EDD Jhansi", "EDD Firozabad")),
            new DiscomSpec("MVVNL", "Madhyanchal Vidyut Vitran Nigam Ltd", 22,
                    List.of("EUDD-I Lucknow", "EUDD-II Gomti Nagar", "EDD Bareilly", "EDD Ayodhya", "EDD Sitapur")),
            new DiscomSpec("PVVNL", "Paschimanchal Vidyut Vitran Nigam Ltd", 33,
                    List.of("EUDD-I Noida", "EUDD Ghaziabad", "EUDD Meerut", "EDD Saharanpur", "EDD Moradabad")),
            new DiscomSpec("PUVVNL", "Purvanchal Vidyut Vitran Nigam Ltd", 44,
                    List.of("EDD-I Prayagraj", "EUDD Varanasi", "EUDD Gorakhpur", "EDD Azamgarh", "EDD Mirzapur")),
            new DiscomSpec("KESCO", "Kanpur Electricity Supply Company Ltd", 55,
                    List.of("KESCO Civil Lines", "KESCO Swaroop Nagar", "KESCO Kidwai Nagar", "KESCO Govind Nagar", "KESCO Kalyanpur"))
    );

    private static final List<String> FIRST_NAMES = List.of(
            "Rajesh", "Sunita", "Anil", "Kavita", "Vikas", "Meera", "Sandeep", "Pooja", "Manoj", "Rekha",
            "Deepak", "Neha", "Ashok", "Priyanka", "Ramesh", "Shalini", "Vivek", "Anita", "Pankaj", "Swati",
            "Nitin", "Ritu", "Alok", "Geeta", "Harish"
    );

    private static final List<String> LAST_NAMES = List.of(
            "Verma", "Tiwari", "Mishra", "Yadav", "Gupta", "Singh", "Sharma", "Tripathi", "Pandey", "Chauhan",
            "Srivastava", "Dubey", "Agrawal", "Jaiswal", "Rastogi", "Saxena", "Chaturvedi", "Dixit", "Maurya", "Awasthi",
            "Pathak", "Shukla", "Nigam", "Bajpai", "Gautam"
    );

    private static final List<String> TARIFFS = List.of("LMV-1 Domestic", "LMV-2 Commercial", "LMV-1 Domestic", "LMV-5 Rural", "LMV-1 Domestic");
    private static final List<BigDecimal> LOADS = List.of(
            new BigDecimal("2.00"), new BigDecimal("3.00"), new BigDecimal("5.00"), new BigDecimal("4.00"), new BigDecimal("1.00")
    );

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (consumerRepository.count() >= 125) {
            return;
        }

        int seeded = 0;
        for (int d = 0; d < DISCOMS.size(); d++) {
            DiscomSpec discom = DISCOMS.get(d);
            for (int i = 1; i <= 25; i++) {
                String accountNumber = String.format("%02d%08d", discom.prefix(), i);
                if (consumerRepository.findByAccountNumber(accountNumber).isPresent()) {
                    continue;
                }

                boolean isPostpaid = i <= 10; // Exactly 10 POSTPAID + 15 PREPAID per DISCOM
                String division = discom.divisions().get((i - 1) % discom.divisions().size());
                String subdivision = division + " - SubDiv " + (((i - 1) % 3) + 1);
                String name = FIRST_NAMES.get((i + d * 3) % FIRST_NAMES.size()) + " " +
                        LAST_NAMES.get((i * 2 + d) % LAST_NAMES.size());

                ElectricityConsumer c = new ElectricityConsumer();
                c.setAccountNumber(accountNumber);
                c.setDiscomCode(discom.code());
                c.setDiscomName(discom.fullName());
                c.setDivisionName(division);
                c.setSubdivisionName(subdivision);
                c.setConsumerName(name);
                c.setMobile(String.format("+91-90%02d%06d", discom.prefix(), 100000 + i));
                c.setEmail(discom.code().toLowerCase() + ".consumer" + i + "@uppcl.demo");
                c.setTariffCategory(TARIFFS.get((i + d) % TARIFFS.size()));
                c.setSanctionedLoadKw(LOADS.get((i + d) % LOADS.size()));
                c.setMeterType(isPostpaid ? "POSTPAID" : "PREPAID");
                c.setMeterNumber(String.format("%s-%s-%04d", isPostpaid ? "MTR" : "SMPR", discom.code(), i));

                if (isPostpaid) {
                    int units = 110 + ((i * 47 + d * 31) % 520);
                    BigDecimal billAmt = BigDecimal.valueOf(units)
                            .multiply(new BigDecimal("6.75"))
                            .add(new BigDecimal("110.00"))
                            .setScale(2, RoundingMode.HALF_UP);
                    BigDecimal lps = (i % 3 == 0) ? new BigDecimal("45.00") : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                    c.setBillNumber(String.format("BILL-202611-%s-%03d", discom.code(), i));
                    c.setBillingCycle("2026-11");
                    c.setUnitsConsumedKwh(units);
                    c.setBillAmount(billAmt);
                    c.setLatePaymentSurcharge(lps);
                    c.setDueDate(LocalDate.of(2026, 12, 10 + (i % 10)));
                    c.setBillStatus("UNPAID");
                } else {
                    // Mix of negative/low and positive prepaid balances
                    BigDecimal bal = BigDecimal.valueOf(((i - 13) * 85) + (d * 17.50))
                            .setScale(2, RoundingMode.HALF_UP);
                    c.setCurrentBalance(bal);
                    c.setMinRechargeAmount(new BigDecimal("100.00"));
                    c.setMaxRechargeAmount(new BigDecimal("50000.00"));
                    c.setLatePaymentSurcharge(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                }

                consumerRepository.save(c);
                seeded++;
            }
        }
        log.info("Seeded {} synthetic UPPCL electricity consumers across 5 DISCOMs (total={})", seeded, consumerRepository.count());
    }
}
