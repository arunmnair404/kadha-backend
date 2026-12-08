package com.kadha.store.config;

import com.kadha.store.service.StoreService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/** On first run: creates default settings and policy pages, and loads the sample catalogue. */
@Component
public class DataSeeder implements CommandLineRunner {

    private final StoreService store;
    private final String seedFile;
    private final String adminPassword;

    public DataSeeder(StoreService store, @Value("${kadha.seed-file}") String seedFile,
                      @Value("${kadha.admin-password}") String adminPassword) {
        this.store = store;
        this.seedFile = seedFile;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(String... args) {
        store.seedOwner(adminPassword);
        store.seedCategories();
        if (!store.hasSettings()) store.saveDefaults();
        if (!store.hasProducts()) store.seedProducts(store.readSeed(seedFile));
    }
}
