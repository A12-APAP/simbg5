package id.ac.ui.cs.apap.simbg5;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point of the SIMBG5 - Anggaran dan Tagihan service.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class Simbg5Application {

    public static void main(String[] args) {
        SpringApplication.run(Simbg5Application.class, args);
    }
}
