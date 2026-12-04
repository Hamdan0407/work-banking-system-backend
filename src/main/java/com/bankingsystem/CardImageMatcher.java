package com.bankingsystem;

import java.util.UUID;

public interface CardImageMatcher {
    ImageMatch match(String issuerIdentifier,String network,String cardType);
    record ImageMatch(UUID imageId,String imageKey,String matchType) {}
}
