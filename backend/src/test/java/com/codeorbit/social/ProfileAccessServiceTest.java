package com.codeorbit.social;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.codeorbit.social.ProfileAccessService.*;

class ProfileAccessServiceTest {
    @Test void allViewerAccountAndVisibilityCombinations() {
        var service = new ProfileAccessService();
        // Anonymous, stranger and pending requests all have the same access.
        for (AccountType account : AccountType.values()) for (Visibility section : Visibility.values()) {
            for (int nonFollower = 0; nonFollower < 3; nonFollower++)
                assertEquals(account == AccountType.PUBLIC && section == Visibility.EVERYONE,
                        service.canView(false, false, account, section));
            assertEquals(section != Visibility.ONLY_ME, service.canView(false, true, account, section));
            assertTrue(service.canView(true, false, account, section));
        }
    }
}
