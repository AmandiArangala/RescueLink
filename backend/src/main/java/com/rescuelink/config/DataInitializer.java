package com.rescuelink.config;

import com.rescuelink.entity.Ambulance;
import com.rescuelink.repository.AmbulanceRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class DataInitializer implements ApplicationRunner {
    private final AmbulanceRepository ambulances;

    public DataInitializer(AmbulanceRepository ambulances) {
        this.ambulances = ambulances;
    }

    @Override
    public void run(ApplicationArguments args) {
        saveIfMissing("AMB-01", "Ambulance unit 1");
        saveIfMissing("AMB-02", "Ambulance unit 2");
        saveIfMissing("AMB-03", "Ambulance unit 3");
    }

    private void saveIfMissing(String id, String displayName) {
        if (!ambulances.existsById(id)) {
            ambulances.save(new Ambulance(id, displayName));
        }
    }
}
