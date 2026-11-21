package com.payflow.service;

import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.UUID;

/**
 * Creates the unique reference id printed on every transaction, e.g.
 * "PF7C1A9E04B2D35F18". 16 random hex characters = 2^64 possibilities, so a
 * clash is practically impossible, and the UNIQUE constraint on
 * transactions.reference_id would reject one anyway.
 */
@Component
public class ReferenceIdGenerator {

    public String next() {
        String random = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        return "PF" + random.toUpperCase(Locale.ROOT);
    }
}
