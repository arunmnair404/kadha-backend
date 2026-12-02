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

    public DataSeeder(StoreService store, @Value("${kadha.seed-file}") String seedFile) {
        this.store = store;
        this.seedFile = seedFile;
    }

    @Override
    public void run(String... args) {
        if (!store.hasSettings()) store.saveDefaults();
        if (!store.hasProducts()) store.seedProducts(store.readSeed(seedFile));
    }
}
